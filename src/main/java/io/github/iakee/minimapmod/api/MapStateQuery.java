package io.github.iakee.minimapmod.api;

import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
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
}
