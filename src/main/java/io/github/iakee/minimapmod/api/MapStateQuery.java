package io.github.iakee.minimapmod.api;

import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class MapStateQuery {
	private MapStateQuery() {
	}

	public static boolean isDrawing(ItemStack stack) {
		InkState state = stack.get(ModComponents.INK_STATE);
		return state != null && state.hasQuill() && state.mode() == MapMode.DRAWING;
	}

	public static float inkFraction(ItemStack stack) {
		InkState state = stack.get(ModComponents.INK_STATE);
		if (state == null) {
			return 0.0F;
		}
		int capacity = ModConfig.get().ink().pixelsPerInkSac();
		if (capacity <= 0) {
			return 0.0F;
		}
		return Math.clamp((float) state.inkPixels() / capacity, 0.0F, 1.0F);
	}

	public static boolean isHistorical(ItemStack stack) {
		return stack.has(ModComponents.HISTORICAL);
	}

	public static boolean isNight(ItemStack stack) {
		return stack.has(ModComponents.NIGHT);
	}

	public static boolean canAcceptQuill(ItemStack stack) {
		return stack.is(Items.FILLED_MAP) && !isHistorical(stack) && !isNight(stack) && !isDrawing(stack);
	}

	/** Game day the map was finalized on, or {@code -1} if unknown (finalized before D45 or never finalized). */
	public static long finalizedDay(ItemStack stack) {
		Long day = stack.get(ModComponents.FINALIZED_DAY);
		return day == null ? -1L : day;
	}

	public static List<ModComponents.DeathMarker> deathMarkers(ItemStack stack) {
		ModComponents.DeathMarkers markers = stack.get(ModComponents.DEATH_MARKERS);
		return markers == null ? List.of() : markers.markers();
	}

	/** Side of the map image in pixels: 128 for vanilla maps, the {@code HIRES} value otherwise. */
	public static int resolution(ItemStack stack) {
		ModComponents.HiResMap hiRes = stack.get(ModComponents.HIRES);
		return hiRes == null ? 128 : hiRes.resolution();
	}
}
