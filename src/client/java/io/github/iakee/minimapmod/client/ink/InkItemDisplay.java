package io.github.iakee.minimapmod.client.ink;

import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModConfig;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class InkItemDisplay {
	private static final int BAR_WIDTH = 13;
	private static final int INK_BAR_COLOR = 0x263C5A;

	private InkItemDisplay() {
	}

	public static boolean hasInkBar(ItemStack stack) {
		return stack.is(Items.FILLED_MAP) && MapStateQuery.isDrawing(stack);
	}

	public static int barWidth(ItemStack stack) {
		return Math.round(BAR_WIDTH * MapStateQuery.inkFraction(stack));
	}

	public static int barColor() {
		return INK_BAR_COLOR;
	}

	public static void appendTooltip(ItemStack stack, List<Component> lines) {
		if (!stack.is(Items.FILLED_MAP)) {
			return;
		}
		ModComponents.NightMap night = stack.get(ModComponents.NIGHT);
		if (night != null && night.day() >= 0) {
			lines.add(Component.translatable("minimapmod.night.tooltip", night.day(), night.lights().size())
				.withStyle(ChatFormatting.BLUE));
		}
		for (ModComponents.DeathMarker marker : MapStateQuery.deathMarkers(stack)) {
			lines.add(Component.translatable("minimapmod.death.tooltip", marker.x(), marker.y(), marker.z(),
				marker.day()).withStyle(ChatFormatting.GRAY));
		}
		if (MapStateQuery.isHistorical(stack) || MapStateQuery.isNight(stack)) {
			return;
		}
		InkState state = stack.get(ModComponents.INK_STATE);
		if (MapStateQuery.isDrawing(stack) && state != null) {
			int capacity = ModConfig.get().ink().pixelsPerInkSac();
			long percent = capacity <= 0 ? 0 : Math.max(0L, (long) state.inkPixels() * 100L / capacity);
			lines.add(Component.translatable("minimapmod.ink.ink_percent", percent).withStyle(ChatFormatting.DARK_AQUA));
			lines.add(Component.translatable("minimapmod.ink.state.drawing").withStyle(ChatFormatting.GRAY));
		} else {
			lines.add(Component.translatable("minimapmod.ink.state.finalized").withStyle(ChatFormatting.GRAY));
		}
	}
}
