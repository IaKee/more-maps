package io.github.iakee.minimapmod.night;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.history.HistoryService;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;

/** Keeps the light index (E9.3) in sync with the world: block changes and chunk loads. Server thread only. */
public final class NightLightService {
	private static LightIndexStore store;
	private static MinecraftServer currentServer;

	private NightLightService() {
	}

	public static void start(MinecraftServer server) {
		stop();
		Path root = server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(MinimapMod.MOD_ID)
			.resolve("night").toAbsolutePath().normalize();
		store = new LightIndexStore(root);
		currentServer = server;
		MinimapMod.LOGGER.info("Night light index stored in {}", root);
	}

	public static void stop() {
		if (store != null) {
			store.close();
			store = null;
		}
		currentServer = null;
	}

	public static void save() {
		if (store != null) {
			store.saveAsync();
		}
	}

	public static LightIndexStore store() {
		return store;
	}

	private static int minLevel() {
		return ModConfig.get().night().minLightLevel();
	}

	/** Called after every block state change in a server chunk; cheap when neither state emits light. */
	public static void onBlockChanged(ServerLevel level, BlockPos pos, BlockState previous, BlockState current) {
		if (store == null || level.getServer() != currentServer) {
			return;
		}
		int min = minLevel();
		boolean wasLight = previous != null && NightLogic.isLightSource(previous.getLightEmission(), min);
		boolean isLight = NightLogic.isLightSource(current.getLightEmission(), min);
		if (!wasLight && !isLight) {
			return;
		}
		String dimension = level.dimension().identifier().toString();
		long day = HistoryService.currentDay(level.getServer());
		int lightLevel = 0;
		int color = 0;
		if (isLight) {
			int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
			if (NightLogic.isVisibleFromAbove(level.dimensionType().hasSkyLight(), pos.getY(), surface)) {
				lightLevel = current.getLightEmission();
				color = colorOf(current);
			}
		}
		store.record(dimension, day, pos.getX(), pos.getY(), pos.getZ(), lightLevel, color);
	}

	/** Reconciles the index with a chunk that just loaded (lights placed or removed while it was unloaded). */
	public static void onChunkLoad(ServerLevel level, LevelChunk chunk) {
		if (store == null || level.getServer() != currentServer) {
			return;
		}
		int min = minLevel();
		boolean hasSky = level.dimensionType().hasSkyLight();
		int baseX = chunk.getPos().getMinBlockX();
		int baseZ = chunk.getPos().getMinBlockZ();
		Map<Long, int[]> found = new HashMap<>();
		LevelChunkSection[] sections = chunk.getSections();
		for (int index = 0; index < sections.length; index++) {
			LevelChunkSection section = sections[index];
			if (section == null || section.hasOnlyAir()
				|| !section.maybeHas(state -> NightLogic.isLightSource(state.getLightEmission(), min))) {
				continue;
			}
			int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(index));
			for (int y = 0; y < 16; y++) {
				for (int z = 0; z < 16; z++) {
					for (int x = 0; x < 16; x++) {
						BlockState state = section.getBlockState(x, y, z);
						int emission = state.getLightEmission();
						if (!NightLogic.isLightSource(emission, min)) {
							continue;
						}
						int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
						if (NightLogic.isVisibleFromAbove(hasSky, baseY + y, surface)) {
							found.put(LightTimeline.pack(baseX + x, baseY + y, baseZ + z),
								new int[] {emission, colorOf(state)});
						}
					}
				}
			}
		}

		String dimension = level.dimension().identifier().toString();
		long day = HistoryService.currentDay(level.getServer());
		LightTimeline region = store.region(LightIndexStore.keyFor(dimension, baseX, baseZ));
		List<Long> known = region.activePositions(pos -> {
			int x = LightTimeline.unpackX(pos);
			int z = LightTimeline.unpackZ(pos);
			return x >= baseX && x < baseX + 16 && z >= baseZ && z < baseZ + 16;
		});
		for (long pos : known) {
			if (!found.containsKey(pos)) {
				store.record(dimension, day, LightTimeline.unpackX(pos), LightTimeline.unpackY(pos),
					LightTimeline.unpackZ(pos), 0, 0);
			}
		}
		for (Map.Entry<Long, int[]> entry : found.entrySet()) {
			long pos = entry.getKey();
			store.record(dimension, day, LightTimeline.unpackX(pos), LightTimeline.unpackY(pos),
				LightTimeline.unpackZ(pos), entry.getValue()[0], entry.getValue()[1]);
		}
	}

	private static int colorOf(BlockState state) {
		return NightLogic.colorFor(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
	}
}
