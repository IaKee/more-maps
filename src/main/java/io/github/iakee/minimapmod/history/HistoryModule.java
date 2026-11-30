package io.github.iakee.minimapmod.history;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapEvents;
import io.github.iakee.minimapmod.api.ModConfig;
import java.nio.file.Path;
import java.util.Arrays;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.level.storage.LevelResource;

/** Server wiring of the history: engine lifecycle, presence per game day and recording of painted pixels. */
public final class HistoryModule {
	private static final int DAY_CHECK_INTERVAL_TICKS = 20;
	private static final long BYTES_PER_MB = 1024L * 1024L;

	private static long lastPresenceDay = Long.MIN_VALUE;
	private static int ticksUntilDayCheck;

	private HistoryModule() {
	}

	public static void init() {
		ServerLifecycleEvents.SERVER_STARTED.register(HistoryModule::start);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> stop());
		ServerLifecycleEvents.AFTER_SAVE.register((server, flush, force) -> {
			HistoryEngine engine = HistoryService.engine();
			if (engine != null) {
				engine.flush();
			}
		});
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
			markPresence(handler.getPlayer(), HistoryService.currentDay(server)));
		ServerTickEvents.END_SERVER_TICK.register(HistoryModule::tick);
		MapEvents.PIXELS_DRAWN.register(HistoryModule::onPixelsDrawn);
		HistoricalMapService.init();
	}

	/** {@code <world>/data/minimapmod/history/}. */
	public static Path historyDirectory(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(MinimapMod.MOD_ID)
			.resolve("history").toAbsolutePath().normalize();
	}

	private static void start(MinecraftServer server) {
		stop();
		Path directory = historyDirectory(server);
		HistoryService.setEngine(HistoryEngine.open(directory,
			() -> ModConfig.get().history().maxDiskMb() * BYTES_PER_MB));
		lastPresenceDay = Long.MIN_VALUE;
		ticksUntilDayCheck = 0;
		MinimapMod.LOGGER.info("Map history stored in {}", directory);
	}

	private static void stop() {
		HistoryEngine engine = HistoryService.engine();
		if (engine != null) {
			HistoryService.setEngine(null);
			engine.close();
		}
	}

	private static void tick(MinecraftServer server) {
		if (HistoryService.engine() == null || --ticksUntilDayCheck > 0) {
			return;
		}
		ticksUntilDayCheck = DAY_CHECK_INTERVAL_TICKS;
		long day = HistoryService.currentDay(server);
		if (day != lastPresenceDay) {
			lastPresenceDay = day;
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				markPresence(player, day);
			}
		}
	}

	private static void markPresence(ServerPlayer player, long day) {
		HistoryEngine engine = HistoryService.engine();
		if (engine != null) {
			engine.markPresence(player.getUUID(), day);
		}
	}

	private static void onPixelsDrawn(ServerLevel level, MapId id, MapItemSavedData data, int[] changedPixelIndices) {
		HistoryEngine engine = HistoryService.engine();
		if (engine == null || changedPixelIndices.length == 0) {
			return;
		}
		// Copy now: the map keeps changing on the server thread while the IO thread records.
		byte[] source = data.colors;
		int[] indices = new int[changedPixelIndices.length];
		byte[] colors = new byte[changedPixelIndices.length];
		int count = 0;
		for (int index : changedPixelIndices) {
			if (index >= 0 && index < source.length) {
				indices[count] = index;
				colors[count] = source[index];
				count++;
			}
		}
		if (count < indices.length) {
			indices = Arrays.copyOf(indices, count);
			colors = Arrays.copyOf(colors, count);
		}
		engine.recordPixels(data.dimension.identifier().toString(), data.centerX, data.centerZ, data.scale,
			HistoryService.currentDay(level.getServer()), indices, colors);
	}
}
