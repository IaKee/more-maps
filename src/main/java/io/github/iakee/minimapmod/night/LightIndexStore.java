package io.github.iakee.minimapmod.night;

import io.github.iakee.minimapmod.MinimapMod;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Light timelines of the whole server, one file per dimension and region of 512x512 blocks, in
 * {@code <world>/data/minimapmod/night/<namespace>/<path>/r.<rx>.<rz>.lights} (gzip). Regions load on first use and
 * are written when the world saves, on a background thread; the server thread only serializes into memory.
 * Not thread-safe: used from the server thread only.
 */
public final class LightIndexStore {
	public static final int REGION_SHIFT = 9;

	private final Path root;
	private final Map<Key, LightTimeline> regions = new HashMap<>();
	private final Set<Key> dirty = new HashSet<>();
	private final ExecutorService writer = Executors.newSingleThreadExecutor(runnable -> {
		Thread thread = new Thread(runnable, "minimapmod-night-io");
		thread.setDaemon(true);
		return thread;
	});

	public record Key(String dimension, int regionX, int regionZ) {
	}

	public LightIndexStore(Path root) {
		this.root = root;
	}

	public static Key keyFor(String dimension, int blockX, int blockZ) {
		return new Key(dimension, blockX >> REGION_SHIFT, blockZ >> REGION_SHIFT);
	}

	public boolean record(String dimension, long day, int x, int y, int z, int level, int colorRgb) {
		Key key = keyFor(dimension, x, z);
		LightTimeline timeline = region(key);
		if (timeline.record(day, LightTimeline.pack(x, y, z), level, colorRgb)) {
			dirty.add(key);
			return true;
		}
		return false;
	}

	/** The timeline of a region, loaded from disk if needed (empty if there is no file). */
	public LightTimeline region(Key key) {
		LightTimeline timeline = regions.get(key);
		if (timeline == null) {
			timeline = load(key);
			regions.put(key, timeline);
		}
		return timeline;
	}

	/** Lights active at the end of {@code day} with block x in [minX, maxX) and z in [minZ, maxZ). */
	public List<LightTimeline.Light> lightsAt(String dimension, int minX, int minZ, int maxX, int maxZ, long day) {
		List<LightTimeline.Light> result = new ArrayList<>();
		for (int rx = minX >> REGION_SHIFT; rx <= (maxX - 1) >> REGION_SHIFT; rx++) {
			for (int rz = minZ >> REGION_SHIFT; rz <= (maxZ - 1) >> REGION_SHIFT; rz++) {
				Key key = new Key(dimension, rx, rz);
				if (!regions.containsKey(key) && !Files.isRegularFile(file(key))) {
					continue;
				}
				for (LightTimeline.Light light : region(key).lightsAt(day)) {
					if (light.x() >= minX && light.x() < maxX && light.z() >= minZ && light.z() < maxZ) {
						result.add(light);
					}
				}
			}
		}
		return result;
	}

	/** Serializes the changed regions now and writes them in the background. */
	public void saveAsync() {
		Map<Path, byte[]> pending = serializeDirty();
		if (!pending.isEmpty()) {
			writer.execute(() -> pending.forEach(LightIndexStore::writeFile));
		}
	}

	/** Writes everything still pending and stops the writer thread. */
	public void close() {
		Map<Path, byte[]> pending = serializeDirty();
		writer.execute(() -> pending.forEach(LightIndexStore::writeFile));
		writer.shutdown();
		try {
			if (!writer.awaitTermination(30, TimeUnit.SECONDS)) {
				MinimapMod.LOGGER.warn("Timed out writing the night light index");
			}
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
		}
		regions.clear();
	}

	private Map<Path, byte[]> serializeDirty() {
		Map<Path, byte[]> pending = new HashMap<>();
		for (Key key : dirty) {
			LightTimeline timeline = regions.get(key);
			if (timeline == null) {
				continue;
			}
			try {
				ByteArrayOutputStream bytes = new ByteArrayOutputStream();
				try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(bytes))) {
					timeline.write(out);
				}
				pending.put(file(key), bytes.toByteArray());
			} catch (IOException exception) {
				MinimapMod.LOGGER.warn("Could not serialize light region {}", key, exception);
			}
		}
		dirty.clear();
		return pending;
	}

	private LightTimeline load(Key key) {
		Path file = file(key);
		if (!Files.isRegularFile(file)) {
			return new LightTimeline();
		}
		try (InputStream raw = Files.newInputStream(file);
			DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
			return LightTimeline.read(in);
		} catch (IOException | RuntimeException exception) {
			MinimapMod.LOGGER.warn("Light region {} is unreadable; it is set aside and rebuilt", file, exception);
			try {
				Files.move(file, file.resolveSibling(file.getFileName() + ".corrupt"),
					StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
				// Keep going with an empty region.
			}
			return new LightTimeline();
		}
	}

	Path file(Key key) {
		String dimension = key.dimension();
		int colon = dimension.indexOf(':');
		String namespace = colon < 0 ? "minecraft" : dimension.substring(0, colon);
		String path = colon < 0 ? dimension : dimension.substring(colon + 1);
		return root.resolve(namespace).resolve(path).resolve("r." + key.regionX() + "." + key.regionZ() + ".lights");
	}

	private static void writeFile(Path file, byte[] bytes) {
		try {
			Files.createDirectories(file.getParent());
			Path temp = file.resolveSibling(file.getFileName() + ".tmp");
			try (BufferedOutputStream out = new BufferedOutputStream(Files.newOutputStream(temp))) {
				out.write(bytes);
			}
			try {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException exception) {
				Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException exception) {
			MinimapMod.LOGGER.warn("Could not write light region {}", file, exception);
		}
	}
}
