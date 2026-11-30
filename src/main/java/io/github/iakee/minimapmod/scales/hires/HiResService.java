package io.github.iakee.minimapmod.scales.hires;

import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModConfig;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Server side of the high-resolution maps: drawing (H3) and life cycle of the data (H6). */
public final class HiResService {
	private HiResService() {
	}

	public static int resolutionForScale(int scale) {
		ModConfig.Scales config = ModConfig.get().scales();
		return HiResLogic.resolutionFor(scale, config.hiResEnabled(), config.resolutionByScale());
	}

	/** High-resolution data of the map item, or {@code null} for a vanilla 128x128 map. */
	public static HiResMapData dataOf(ItemStack stack, ServerLevel level) {
		ModComponents.HiResMap hiRes = stack.get(ModComponents.HIRES);
		MapId id = stack.get(DataComponents.MAP_ID);
		if (hiRes == null || id == null) {
			return null;
		}
		HiResMapData data = HiResMapData.get(level.getServer(), id);
		return data != null && data.resolution() == hiRes.resolution() ? data : null;
	}

	/** A new map of {@code scale} was created for {@code stack} (zoom out): give it blank high-resolution data. */
	public static void onMapCreated(ItemStack stack, ServerLevel level, int scale) {
		stack.remove(ModComponents.HIRES);
		int resolution = resolutionForScale(scale);
		MapId id = stack.get(DataComponents.MAP_ID);
		if (resolution <= HiResLogic.VANILLA_SIZE || id == null) {
			return;
		}
		HiResMapData.put(level.getServer(), id, new HiResMapData(resolution));
		stack.set(ModComponents.HIRES, new ModComponents.HiResMap(resolution));
	}

	/** The map was locked into a new {@code MapId}: copy its high-resolution pixels (H6). */
	public static void onMapLocked(ItemStack stack, ServerLevel level, MapId originalId) {
		ModComponents.HiResMap hiRes = stack.get(ModComponents.HIRES);
		MapId id = stack.get(DataComponents.MAP_ID);
		if (hiRes == null || id == null || originalId == null || id.equals(originalId)) {
			return;
		}
		HiResMapData original = HiResMapData.get(level.getServer(), originalId);
		if (original == null) {
			stack.remove(ModComponents.HIRES);
			return;
		}
		HiResMapData.put(level.getServer(), id, original.copy());
	}

	/**
	 * Draws a high-resolution map around the player instead of {@code MapItem.update}. Returns {@code null} if the
	 * map is not high resolution (the caller then uses the vanilla drawing).
	 */
	public static Draw draw(ItemStack stack, ServerLevel level, ServerPlayer player, MapItemSavedData data) {
		HiResMapData hiRes = dataOf(stack, level);
		if (hiRes == null) {
			return null;
		}
		Draw draw = new Draw(hiRes, data);
		if (level.dimension() != data.dimension) {
			return draw;
		}
		HiResLogic.drawPass(hiRes.colors(), hiRes.resolution(), data.scale, data.centerX, data.centerZ, player.getX(),
			player.getZ(), (int) level.getGameTime(), sampler(level), draw::record);
		draw.updateOverview();
		return draw;
	}

	private static HiResLogic.ColumnSampler sampler(ServerLevel level) {
		boolean ceiling = level.dimensionType().hasCeiling();
		int minY = level.getMinY();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		BlockPos.MutableBlockPos below = new BlockPos.MutableBlockPos();
		return (x, z) -> {
			LevelChunk chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
			if (chunk == null || chunk.isEmpty()) {
				return null;
			}
			if (ceiling) {
				int noise = x + z * 231871;
				noise = noise * noise * 31287121 + noise * 11;
				MapColor color = ((noise >> 20) & 1) == 0 ? MapColor.DIRT : MapColor.STONE;
				return new HiResLogic.ColumnSample(color.id, 100, 0, false);
			}
			int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) + 1;
			BlockState state;
			int waterDepth = 0;
			pos.set(x, y, z);
			if (y <= minY) {
				state = Blocks.BEDROCK.defaultBlockState();
			} else {
				do {
					pos.setY(--y);
					state = chunk.getBlockState(pos);
				} while (state.getMapColor(level, pos) == MapColor.NONE && y > minY);
				if (y > minY && !state.getFluidState().isEmpty()) {
					int solidY = y - 1;
					below.set(pos);
					BlockState belowState;
					do {
						below.setY(solidY--);
						belowState = chunk.getBlockState(below);
						waterDepth++;
					} while (solidY > minY && !belowState.getFluidState().isEmpty());
				}
			}
			MapColor color = state.getMapColor(level, pos);
			return new HiResLogic.ColumnSample(color.id, y, waterDepth, color == MapColor.WATER);
		};
	}

	/** Pixels changed by one drawing pass, so the ink rules can still refuse part of them. */
	public static final class Draw {
		private final HiResMapData hiRes;
		private final MapItemSavedData overview;
		private final List<int[]> changes = new ArrayList<>();

		private Draw(HiResMapData hiRes, MapItemSavedData overview) {
			this.hiRes = hiRes;
			this.overview = overview;
		}

		private void record(int index, byte oldColor) {
			changes.add(new int[] {index, oldColor});
		}

		private int overviewIndexOf(int hiResIndex) {
			int k = hiRes.resolution() / HiResLogic.VANILLA_SIZE;
			int x = hiResIndex % hiRes.resolution() / k;
			int z = hiResIndex / hiRes.resolution() / k;
			return x + z * HiResLogic.VANILLA_SIZE;
		}

		private void updateOverview() {
			Set<Integer> blocks = new HashSet<>();
			for (int[] change : changes) {
				blocks.add(overviewIndexOf(change[0]));
			}
			for (int block : blocks) {
				int bx = block % HiResLogic.VANILLA_SIZE;
				int bz = block / HiResLogic.VANILLA_SIZE;
				overview.updateColor(bx, bz, HiResLogic.overviewPixel(hiRes.colors(), hiRes.resolution(), bx, bz));
			}
		}

		/** The ink did not pay for overview pixel {@code overviewIndex}: undo the pixels drawn inside it. */
		public void refuse(int overviewIndex) {
			for (int i = changes.size() - 1; i >= 0; i--) {
				int[] change = changes.get(i);
				if (overviewIndexOf(change[0]) == overviewIndex) {
					hiRes.colors()[change[0]] = (byte) change[1];
					changes.remove(i);
				}
			}
		}

		/** Marks the accepted pixels for saving and network sync. */
		public void commit() {
			for (int[] change : changes) {
				hiRes.markChanged(change[0]);
			}
		}
	}
}
