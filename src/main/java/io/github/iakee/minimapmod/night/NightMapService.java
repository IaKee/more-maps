package io.github.iakee.minimapmod.night;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.LightPoint;
import io.github.iakee.minimapmod.api.ModComponents.NightMap;
import io.github.iakee.minimapmod.history.HistoryService;
import io.github.iakee.minimapmod.mixin.night.MapItemLockInvoker;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Turns a crafted night map into its final form: lights of the right day, frozen pixels (D30-D34, D45). */
public final class NightMapService {
	private NightMapService() {
	}

	public static void fillPending(ItemStack stack, ServerLevel level) {
		NightMap night = stack.get(ModComponents.NIGHT);
		if (night == null || night.day() != NightLogic.PENDING_DAY) {
			return;
		}
		MapItemSavedData data = MapItem.getSavedData(stack, level);
		ServerLevel mapLevel = data == null ? null : level.getServer().getLevel(data.dimension);
		if (data == null || mapLevel == null) {
			stack.set(ModComponents.NIGHT, new NightMap(HistoryService.currentDay(level.getServer()), List.of()));
			return;
		}
		long day = dayFor(stack, level);
		if (!MapStateQuery.isHistorical(stack) && !data.locked) {
			// D34: the effect is permanent, so the night map gets its own frozen copy of the pixels.
			MapItemLockInvoker.minimapmod$lockMap(stack, mapLevel);
			data = MapItem.getSavedData(stack, level);
			if (data == null) {
				return;
			}
		}
		stack.set(ModComponents.NIGHT, new NightMap(day, photo(data, day)));
	}

	/** Historical maps: their day (D32). Finalized maps: the day of the finalization (D31, D45), else today. */
	static long dayFor(ItemStack stack, ServerLevel level) {
		ModComponents.HistoricalMap historical = stack.get(ModComponents.HISTORICAL);
		if (historical != null) {
			return historical.day();
		}
		long finalized = MapStateQuery.finalizedDay(stack);
		return finalized >= 0 ? finalized : HistoryService.currentDay(level.getServer());
	}

	public static List<LightPoint> photo(MapItemSavedData data, long day) {
		LightIndexStore store = NightLightService.store();
		if (store == null) {
			return List.of();
		}
		int half = 64 << data.scale;
		int minX = data.centerX - half;
		int minZ = data.centerZ - half;
		List<LightTimeline.Light> lights = store.lightsAt(data.dimension.identifier().toString(), minX, minZ,
			minX + 2 * half, minZ + 2 * half, day);
		List<LightPoint> photo = NightLogic.photo(lights, data.colors, data.centerX, data.centerZ, data.scale);
		MinimapMod.LOGGER.debug("Night map photo of day {}: {} lights in the area, {} on drawn pixels", day,
			lights.size(), photo.size());
		return photo;
	}
}
