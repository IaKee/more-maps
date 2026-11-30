package io.github.iakee.minimapmod.ink;

import io.github.iakee.minimapmod.api.MapEvents;
import io.github.iakee.minimapmod.death.DeathService;
import io.github.iakee.minimapmod.scales.hires.HiResService;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.InkState;
import io.github.iakee.minimapmod.api.ModComponents.MapMode;
import io.github.iakee.minimapmod.api.ModConfig;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class InkDrawingService {
	private static final int MAP_WIDTH = 128;

	private InkDrawingService() {
	}

	public static void tick(
		MapItem mapItem,
		ItemStack stack,
		ServerLevel level,
		ServerPlayer player,
		MapItemSavedData data
	) {
		if (!MapStateQuery.isDrawing(stack) || MapStateQuery.isHistorical(stack) || MapStateQuery.isNight(stack)) {
			return;
		}

		InkState state = stack.get(ModComponents.INK_STATE);
		if (state == null) {
			return;
		}
		int pixelsPerSac = ModConfig.get().ink().pixelsPerInkSac();
		InkLogic.SpendResult ready = InkLogic.spend(state.inkPixels(), 0, pixelsPerSac, countInkSacs(player));
		consumeInkSacs(player, ready.sacsConsumed());
		if (ready.finalized()) {
			finalizeMap(stack, player, data);
			return;
		}
		if (ready.inkPixels() != state.inkPixels()) {
			stack.set(ModComponents.INK_STATE, new InkState(true, ready.inkPixels(), MapMode.DRAWING));
		}

		DeathService.syncDrawingMap(stack, level, data);

		byte[] before = data.colors.clone();
		HiResService.Draw hiResDraw = HiResService.draw(stack, level, player, data);
		if (hiResDraw == null) {
			mapItem.update(level, player, data);
		}
		int[] newPixels = InkLogic.findNewPixels(before, data.colors);

		InkLogic.SpendResult spent = InkLogic.spend(
			ready.inkPixels(),
			newPixels.length,
			pixelsPerSac,
			countInkSacs(player)
		);
		consumeInkSacs(player, spent.sacsConsumed());

		for (int position = spent.acceptedPixels(); position < newPixels.length; position++) {
			int index = newPixels[position];
			data.setColor(index % MAP_WIDTH, index / MAP_WIDTH, before[index]);
			if (hiResDraw != null) {
				hiResDraw.refuse(index);
			}
		}
		if (hiResDraw != null) {
			hiResDraw.commit();
		}

		boolean finalizedNow = newPixels.length > 0 && spent.finalized();
		if (finalizedNow) {
			InkFinalization.markFinalized(stack, level);
		} else if (newPixels.length > 0) {
			stack.set(ModComponents.INK_STATE, new InkState(true, spent.inkPixels(), MapMode.DRAWING));
		}

		// D44 (Q-F): the history also records repaints of pixels that already had a color.
		int[] changedPixels = InkLogic.findChangedPixels(before, data.colors);
		MapId id = stack.get(DataComponents.MAP_ID);
		if (id != null && changedPixels.length > 0) {
			MapEvents.PIXELS_DRAWN.invoker().onPixelsDrawn(level, id, data, changedPixels);
		}
		if (finalizedNow) {
			MapEvents.MAP_FINALIZED.invoker().onMapFinalized(player, stack, data);
		}
	}

	private static int countInkSacs(ServerPlayer player) {
		Inventory inventory = player.getInventory();
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(Items.INK_SAC)) {
				count += stack.getCount();
			}
		}
		return count;
	}

	private static void consumeInkSacs(ServerPlayer player, int amount) {
		Inventory inventory = player.getInventory();
		int remaining = amount;
		for (int slot = 0; slot < inventory.getContainerSize() && remaining > 0; slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.is(Items.INK_SAC)) {
				continue;
			}
			int consumed = Math.min(remaining, stack.getCount());
			stack.shrink(consumed);
			remaining -= consumed;
		}
		if (amount > 0) {
			inventory.setChanged();
		}
	}

	private static void finalizeMap(ItemStack stack, ServerPlayer player, MapItemSavedData data) {
		InkFinalization.markFinalized(stack, player.level());
		MapEvents.MAP_FINALIZED.invoker().onMapFinalized(player, stack, data);
	}
}
