package io.github.iakee.minimapmod.history;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * Server-side query API of the map history (for the cartography screen, T7). Safe to call from any thread; while
 * no server is running every query answers "no history".
 */
public final class HistoryService {
	public static final long TICKS_PER_DAY = 24000L;

	private static volatile HistoryEngine engine;

	private HistoryService() {
	}

	/** Game days (ascending) in which the player was online at least for a moment. */
	public static List<Long> daysOnline(UUID player) {
		HistoryEngine current = engine;
		return current == null ? List.of() : current.daysOnline(player);
	}

	/**
	 * Map content of the given area at the end of {@code day}: what every drawing map of every player had painted
	 * until then. Blocks until queued writes are applied and the region files are read, so prefer
	 * {@link #snapshotAsync} on the server thread.
	 *
	 * @param centerX {@code MapItemSavedData.centerX} of the template map
	 * @param centerZ {@code MapItemSavedData.centerZ} of the template map
	 * @param scale   {@code MapItemSavedData.scale} of the template map (0..9)
	 */
	public static HistoricalSnapshot snapshot(ResourceKey<Level> dimension, int centerX, int centerZ, int scale,
		long day) {
		HistoryEngine current = engine;
		return current == null
			? HistoricalSnapshot.empty(day)
			: current.snapshot(dimension.identifier().toString(), centerX, centerZ, scale, day);
	}

	/** Non-blocking {@link #snapshot}; the future completes on the history IO thread. */
	public static CompletableFuture<HistoricalSnapshot> snapshotAsync(ResourceKey<Level> dimension, int centerX,
		int centerZ, int scale, long day) {
		HistoryEngine current = engine;
		return current == null
			? CompletableFuture.completedFuture(HistoricalSnapshot.empty(day))
			: current.snapshotAsync(dimension.identifier().toString(), centerX, centerZ, scale, day);
	}

	/** Current game day of the server: Overworld clock time / 24000 (vanilla day counter). */
	public static long currentDay(MinecraftServer server) {
		return Math.floorDiv(server.overworld().getOverworldClockTime(), TICKS_PER_DAY);
	}

	public static boolean isRunning() {
		return engine != null;
	}

	static HistoryEngine engine() {
		return engine;
	}

	static void setEngine(HistoryEngine value) {
		engine = value;
	}
}
