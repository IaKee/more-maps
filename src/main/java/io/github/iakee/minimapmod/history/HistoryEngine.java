package io.github.iakee.minimapmod.history;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * History engine without Minecraft types. All region data lives on one IO thread ("minimapmod-history-io"):
 * callers only enqueue work, so the server tick never touches the disk. Presence is kept in a concurrent
 * structure readable from any thread.
 */
public final class HistoryEngine implements AutoCloseable {
	private static final Logger LOGGER = LoggerFactory.getLogger("minimapmod/history");
	private static final long AUTOSAVE_SECONDS = 60;
	private static final long SNAPSHOT_TIMEOUT_SECONDS = 15;
	private static final long CLOSE_TIMEOUT_SECONDS = 60;
	private static final int MAX_CACHED_REGIONS = 128;
	private static final int MAX_COMPACTION_PASSES = 16;

	private final HistoryFiles files;
	private final LongSupplier maxBytes;
	private final ScheduledThreadPoolExecutor executor;
	private final PresenceLog presence;
	private final AtomicBoolean presenceDirty = new AtomicBoolean();
	private final AtomicLong latestDay = new AtomicLong(Long.MIN_VALUE);
	private final AtomicBoolean closed = new AtomicBoolean();
	private volatile Thread ioThread;

	// IO-thread state
	private final LinkedHashMap<RegionKey, RegionHistory> cache = new LinkedHashMap<>(64, 0.75F, true);
	private final Set<RegionKey> dirty = new HashSet<>();
	private Map<Path, Long> sizes = new HashMap<>();
	private CompactionState compaction = CompactionState.NONE;
	private long firstDay = Long.MAX_VALUE;
	private boolean metaDirty;
	private boolean limitWarned;
	private boolean scaleWarned;

	private HistoryEngine(Path root, LongSupplier maxBytes, PresenceLog presence) {
		this.files = new HistoryFiles(root);
		this.maxBytes = maxBytes;
		this.presence = presence;
		this.executor = new ScheduledThreadPoolExecutor(1, runnable -> {
			Thread thread = new Thread(runnable, "minimapmod-history-io");
			thread.setDaemon(true);
			ioThread = thread;
			return thread;
		});
		executor.setContinueExistingPeriodicTasksAfterShutdownPolicy(false);
		executor.setExecuteExistingDelayedTasksAfterShutdownPolicy(true);
	}

	/**
	 * Opens (or creates) the history stored under {@code root}. {@code maxBytes} is read on every save; a value
	 * {@code <= 0} disables the disk limit.
	 */
	public static HistoryEngine open(Path root, LongSupplier maxBytes) {
		HistoryFiles files = new HistoryFiles(root);
		PresenceLog presence = loadPresence(files);
		HistoryEngine engine = new HistoryEngine(root, maxBytes, presence);
		engine.submit(engine::initialize);
		engine.executor.scheduleWithFixedDelay(() -> engine.guarded("autosave", engine::flushNow),
			AUTOSAVE_SECONDS, AUTOSAVE_SECONDS, TimeUnit.SECONDS);
		return engine;
	}

	// ---------------------------------------------------------------- public API (any thread)

	/** Registers that the player was online during {@code day}. */
	public void markPresence(UUID player, long day) {
		latestDay.accumulateAndGet(day, Math::max);
		if (presence.mark(player, day)) {
			presenceDirty.set(true);
		}
	}

	public List<Long> daysOnline(UUID player) {
		return presence.days(player);
	}

	/**
	 * Queues painted pixels of a map. {@code colors[i]} is the new color of pixel index {@code indices[i]}
	 * ({@code x + z * 128}). The arrays must not be modified afterwards.
	 */
	public void recordPixels(String dimension, int centerX, int centerZ, int scale, long day, int[] indices,
		byte[] colors) {
		if (indices.length != colors.length) {
			throw new IllegalArgumentException("indices and colors differ in length");
		}
		if (indices.length == 0) {
			return;
		}
		latestDay.accumulateAndGet(day, Math::max);
		submit(() -> applyPixels(dimension, centerX, centerZ, scale, day, indices, colors));
	}

	public CompletableFuture<HistoricalSnapshot> snapshotAsync(String dimension, int centerX, int centerZ, int scale,
		long day) {
		try {
			return CompletableFuture.supplyAsync(() -> computeSnapshot(dimension, centerX, centerZ, scale, day),
				executor);
		} catch (RejectedExecutionException exception) {
			return CompletableFuture.completedFuture(HistoricalSnapshot.empty(day));
		}
	}

	/** Blocking variant of {@link #snapshotAsync}; waits for queued writes and disk reads. */
	public HistoricalSnapshot snapshot(String dimension, int centerX, int centerZ, int scale, long day) {
		if (Thread.currentThread() == ioThread) {
			return computeSnapshot(dimension, centerX, centerZ, scale, day);
		}
		try {
			return snapshotAsync(dimension, centerX, centerZ, scale, day)
				.get(SNAPSHOT_TIMEOUT_SECONDS, TimeUnit.SECONDS);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		} catch (ExecutionException | TimeoutException exception) {
			LOGGER.warn("History snapshot of {} at day {} failed", dimension, day, exception);
		}
		return HistoricalSnapshot.empty(day);
	}

	/** Saves everything pending; the future completes on the IO thread. */
	public CompletableFuture<Void> flush() {
		try {
			return CompletableFuture.runAsync(() -> guarded("flush", this::flushNow), executor);
		} catch (RejectedExecutionException exception) {
			return CompletableFuture.completedFuture(null);
		}
	}

	/** Compaction watermarks currently in effect (blocking, for diagnostics and tests). */
	public CompactionState compactionState() {
		try {
			return CompletableFuture.supplyAsync(() -> compaction, executor).get(SNAPSHOT_TIMEOUT_SECONDS,
				TimeUnit.SECONDS);
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			return CompactionState.NONE;
		} catch (ExecutionException | TimeoutException | RejectedExecutionException exception) {
			return CompactionState.NONE;
		}
	}

	/** Flushes and stops the IO thread. Further calls are ignored. */
	@Override
	public void close() {
		if (!closed.compareAndSet(false, true)) {
			return;
		}
		executor.execute(() -> guarded("final save", this::flushNow));
		executor.shutdown();
		try {
			if (!executor.awaitTermination(CLOSE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
				LOGGER.error("History IO did not finish within {}s; recent history may be lost",
					CLOSE_TIMEOUT_SECONDS);
			}
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
	}

	// ---------------------------------------------------------------- IO thread

	private void submit(Runnable task) {
		try {
			executor.execute(() -> guarded("task", task));
		} catch (RejectedExecutionException exception) {
			LOGGER.debug("History engine closed; dropping task");
		}
	}

	private void guarded(String what, Runnable task) {
		try {
			task.run();
		} catch (Throwable throwable) {
			LOGGER.error("History {} failed", what, throwable);
		}
	}

	private void initialize() {
		try {
			sizes = new HashMap<>(files.scanSizes());
		} catch (IOException exception) {
			LOGGER.error("Could not scan history directory {}", files.root(), exception);
		}
		loadMeta();
	}

	private void loadMeta() {
		Path path = files.metaPath();
		try {
			byte[] bytes = files.readIfExists(path);
			if (bytes == null) {
				// A crash can happen after one or more region replacements but before the first meta write.
				// Rebuild even for a missing file so those regions still participate in future compaction.
				rebuildMeta();
				return;
			}
			DataInputStream in = HistoryFiles.decode(HistoryFiles.META_MAGIC, bytes);
			CompactionState state = new CompactionState(in.readLong(), in.readLong());
			long first = in.readLong();
			long latest = in.readLong();
			compaction = state;
			firstDay = first;
			latestDay.accumulateAndGet(latest, Math::max);
		} catch (IOException | IllegalArgumentException exception) {
			LOGGER.error("History meta file {} is damaged; rebuilding it from the region files", path, exception);
			quarantine(path);
			rebuildMeta();
		}
	}

	/** Recovers the first day and the watermarks from the periods stored in every region file. */
	private void rebuildMeta() {
		long first = Long.MAX_VALUE;
		long latest = Long.MIN_VALUE;
		long weekEnd = Long.MIN_VALUE;
		long monthEnd = Long.MIN_VALUE;
		try {
			for (RegionKey key : files.listRegions()) {
				RegionHistory region = readRegionFile(key);
				if (region != null) {
					first = Math.min(first, region.firstDay());
					latest = Math.max(latest, region.lastDay());
					weekEnd = Math.max(weekEnd, region.lastEnd(PeriodLevel.WEEK));
					monthEnd = Math.max(monthEnd, region.lastEnd(PeriodLevel.MONTH));
				}
			}
		} catch (IOException exception) {
			LOGGER.error("Could not list history regions", exception);
		}
		long monthBefore = monthEnd == Long.MIN_VALUE ? Long.MIN_VALUE : monthEnd + 1;
		long weekBefore = Math.max(monthBefore, weekEnd == Long.MIN_VALUE ? Long.MIN_VALUE : weekEnd + 1);
		compaction = new CompactionState(weekBefore, monthBefore);
		firstDay = first;
		latestDay.accumulateAndGet(latest, Math::max);
		metaDirty = true;
	}

	private void writeMeta() throws IOException {
		byte[] bytes = HistoryFiles.encode(HistoryFiles.META_MAGIC, out -> {
			out.writeLong(compaction.weekBefore());
			out.writeLong(compaction.monthBefore());
			out.writeLong(firstDay);
			out.writeLong(latestDay.get());
		});
		files.writeAtomic(files.metaPath(), bytes);
		sizes.put(files.metaPath(), (long) bytes.length);
		metaDirty = false;
	}

	private static PresenceLog loadPresence(HistoryFiles files) {
		Path path = files.presencePath();
		try {
			byte[] bytes = files.readIfExists(path);
			if (bytes != null) {
				return PresenceLog.read(HistoryFiles.decode(HistoryFiles.PRESENCE_MAGIC, bytes));
			}
		} catch (IOException exception) {
			LOGGER.error("History presence file {} is damaged; starting a new one", path, exception);
			try {
				files.quarantine(path);
			} catch (IOException moveFailure) {
				LOGGER.error("Could not move damaged file {} aside", path, moveFailure);
			}
		}
		return new PresenceLog();
	}

	private void writePresence() throws IOException {
		presenceDirty.set(false);
		try {
			byte[] bytes = HistoryFiles.encode(HistoryFiles.PRESENCE_MAGIC, presence::write);
			files.writeAtomic(files.presencePath(), bytes);
			sizes.put(files.presencePath(), (long) bytes.length);
		} catch (IOException | RuntimeException exception) {
			presenceDirty.set(true);
			throw exception;
		}
	}

	private void applyPixels(String dimension, int centerX, int centerZ, int scale, long day, int[] indices,
		byte[] colors) {
		if (!HistoryGeometry.isSupportedScale(scale)) {
			if (!scaleWarned) {
				LOGGER.warn("Map scale {} is not supported by the history (max {}); its pixels are not recorded",
					scale, HistoryGeometry.MAX_SCALE);
				scaleWarned = true;
			}
			return;
		}
		if (!RegionKey.isValidDimension(dimension)) {
			LOGGER.warn("Ignoring history for invalid dimension id {}", dimension);
			return;
		}
		int baseX = HistoryGeometry.baseCell(centerX, scale);
		int baseZ = HistoryGeometry.baseCell(centerZ, scale);
		RegionKey key = null;
		RegionHistory region = null;
		boolean recorded = false;
		for (int i = 0; i < indices.length; i++) {
			int index = indices[i];
			byte color = colors[i];
			if (index < 0 || index >= HistoryGeometry.MAP_PIXELS || color == 0) {
				continue;
			}
			int cellX = baseX + (index & (HistoryGeometry.MAP_SIZE - 1));
			int cellZ = baseZ + (index >> 7);
			int regionX = HistoryGeometry.regionOfCell(cellX, scale);
			int regionZ = HistoryGeometry.regionOfCell(cellZ, scale);
			if (key == null || key.x() != regionX || key.z() != regionZ) {
				key = new RegionKey(dimension, regionX, regionZ);
				region = region(key);
			}
			if (region.record(day, HistoryGeometry.cellKey(scale, cellX, cellZ), color, compaction)) {
				dirty.add(key);
				recorded = true;
			}
		}
		if (recorded && day < firstDay) {
			firstDay = day;
			metaDirty = true;
		}
	}

	private HistoricalSnapshot computeSnapshot(String dimension, int centerX, int centerZ, int scale, long day) {
		if (!HistoryGeometry.isSupportedScale(scale) || !RegionKey.isValidDimension(dimension)) {
			return HistoricalSnapshot.empty(day);
		}
		CompactionState.QueryDay query = compaction.query(day);
		byte[] colors = SnapshotAssembler.assemble(centerX, centerZ, scale, (regionX, regionZ) -> {
			RegionKey key = new RegionKey(dimension, regionX, regionZ);
			RegionHistory region = cache.get(key);
			if (region == null) {
				if (!files.exists(files.regionPath(key))) {
					return null;
				}
				region = region(key);
			}
			return region.isEmpty() ? null : region.resolve(query.effectiveDay());
		});
		trimCache();
		return new HistoricalSnapshot(colors, SnapshotAssembler.countPainted(colors), query.approximate(), day,
			query.effectiveDay());
	}

	/** Cached region, loading it from disk (and bringing it to the current compaction state) if needed. */
	private RegionHistory region(RegionKey key) {
		RegionHistory region = cache.get(key);
		if (region == null) {
			region = loadRegion(key);
		}
		return region;
	}

	private RegionHistory loadRegion(RegionKey key) {
		RegionHistory cached = cache.get(key);
		if (cached != null) {
			return cached;
		}
		RegionHistory region = readRegionFile(key);
		if (region == null) {
			region = new RegionHistory();
		} else if (region.compact(compaction)) {
			// Crash between a compaction's meta write and this file's rewrite: finish it now.
			dirty.add(key);
		}
		cache.put(key, region);
		return region;
	}

	/** Reads a region file without caching it; a damaged file is quarantined and reads as missing. */
	private RegionHistory readRegionFile(RegionKey key) {
		Path path = files.regionPath(key);
		try {
			byte[] bytes = files.readIfExists(path);
			if (bytes == null) {
				return null;
			}
			DataInputStream in = HistoryFiles.decode(HistoryFiles.REGION_MAGIC, bytes);
			String dimension = in.readUTF();
			int x = in.readInt();
			int z = in.readInt();
			if (!dimension.equals(key.dimension()) || x != key.x() || z != key.z()) {
				throw new IOException("Region file holds " + dimension + " " + x + "," + z);
			}
			return RegionHistory.read(in);
		} catch (IOException exception) {
			LOGGER.error("History region file {} is damaged; its history is set aside and starts over", path,
				exception);
			quarantine(path);
			return null;
		}
	}

	private void saveRegion(RegionKey key) throws IOException {
		RegionHistory region = cache.get(key);
		Path path = files.regionPath(key);
		if (region == null) {
			return;
		}
		if (region.isEmpty()) {
			files.delete(path);
			sizes.remove(path);
		} else {
			byte[] bytes = HistoryFiles.encode(HistoryFiles.REGION_MAGIC, out -> {
				out.writeUTF(key.dimension());
				out.writeInt(key.x());
				out.writeInt(key.z());
				region.write(out);
			});
			files.writeAtomic(path, bytes);
			sizes.put(path, (long) bytes.length);
		}
		dirty.remove(key);
	}

	private void flushNow() {
		for (RegionKey key : new ArrayList<>(dirty)) {
			try {
				saveRegion(key);
			} catch (IOException exception) {
				LOGGER.error("Could not save history region {}", files.regionPath(key), exception);
			}
		}
		if (presenceDirty.get()) {
			try {
				writePresence();
			} catch (IOException exception) {
				LOGGER.error("Could not save history presence", exception);
			}
		}
		if (metaDirty) {
			try {
				writeMeta();
			} catch (IOException exception) {
				LOGGER.error("Could not save history meta", exception);
			}
		}
		enforceDiskLimit();
		trimCache();
	}

	private void enforceDiskLimit() {
		long limit = maxBytes.getAsLong();
		if (limit <= 0) {
			return;
		}
		for (int pass = 0; pass < MAX_COMPACTION_PASSES && totalBytes() > limit; pass++) {
			List<CompactionPlanner.Step> batch = CompactionPlanner.planBatch(compaction, firstDay, latestDay.get());
			if (batch.isEmpty()) {
				if (!limitWarned) {
					LOGGER.warn("History uses {} over the disk limit of {}, but every old day is already "
						+ "compacted into months; nothing else can be merged", megabytes(totalBytes()),
						megabytes(limit));
					limitWarned = true;
				}
				return;
			}
			long before = totalBytes();
			CompactionState previous = compaction;
			compaction = batch.get(batch.size() - 1).result();
			try {
				// Watermarks first: if the server dies mid-way, regions are finished lazily when loaded.
				writeMeta();
			} catch (IOException exception) {
				LOGGER.error("Could not save history meta; compaction postponed", exception);
				compaction = previous;
				metaDirty = true;
				return;
			}
			compactAllRegions();
			LOGGER.warn("History over the disk limit ({} > {}): {}; now {}", megabytes(before), megabytes(limit),
				describe(batch), megabytes(totalBytes()));
		}
		if (totalBytes() <= limit) {
			limitWarned = false;
		}
	}

	private void compactAllRegions() {
		Set<RegionKey> keys = new LinkedHashSet<>(cache.keySet());
		try {
			keys.addAll(files.listRegions());
		} catch (IOException exception) {
			LOGGER.error("Could not list history regions for compaction", exception);
		}
		for (RegionKey key : keys) {
			RegionHistory cached = cache.get(key);
			if (cached != null) {
				if (cached.compact(compaction)) {
					dirty.add(key);
				}
			} else {
				loadRegion(key);
			}
			if (dirty.contains(key)) {
				try {
					saveRegion(key);
				} catch (IOException exception) {
					LOGGER.error("Could not save compacted history region {}", files.regionPath(key), exception);
				}
			}
			trimCache();
		}
	}

	private void trimCache() {
		Iterator<Map.Entry<RegionKey, RegionHistory>> iterator = cache.entrySet().iterator();
		int excess = cache.size() - MAX_CACHED_REGIONS;
		while (excess > 0 && iterator.hasNext()) {
			if (!dirty.contains(iterator.next().getKey())) {
				iterator.remove();
				excess--;
			}
		}
	}

	private void quarantine(Path path) {
		try {
			Path moved = files.quarantine(path);
			sizes.remove(path);
			LOGGER.error("Damaged history file kept as {}", moved);
		} catch (IOException exception) {
			LOGGER.error("Could not move damaged file {} aside", path, exception);
		}
	}

	private long totalBytes() {
		long total = 0;
		for (long size : sizes.values()) {
			total += size;
		}
		return total;
	}

	private static String describe(List<CompactionPlanner.Step> batch) {
		StringBuilder text = new StringBuilder();
		long weekFrom = Long.MAX_VALUE;
		long weekTo = Long.MIN_VALUE;
		long monthFrom = Long.MAX_VALUE;
		long monthTo = Long.MIN_VALUE;
		for (CompactionPlanner.Step step : batch) {
			if (step.level() == PeriodLevel.WEEK) {
				weekFrom = Math.min(weekFrom, step.fromDay());
				weekTo = Math.max(weekTo, step.toDay());
			} else {
				monthFrom = Math.min(monthFrom, step.fromDay());
				monthTo = Math.max(monthTo, step.toDay());
			}
		}
		if (weekFrom != Long.MAX_VALUE) {
			text.append("days ").append(weekFrom).append("..").append(weekTo).append(" merged into weeks");
		}
		if (monthFrom != Long.MAX_VALUE) {
			if (!text.isEmpty()) {
				text.append(", ");
			}
			text.append("weeks of days ").append(monthFrom).append("..").append(monthTo).append(" merged into months");
		}
		return text.toString();
	}

	private static String megabytes(long bytes) {
		return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
	}
}
