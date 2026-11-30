package io.github.iakee.minimapmod.client.hud;

import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.hud.HudMapCandidate;
import io.github.iakee.minimapmod.hud.HudMapSelection;
import io.github.iakee.minimapmod.hud.HudMapSelector;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

public final class HudInventoryScanner {
	private HudInventoryScanner() {
	}

	public static Optional<HudMapSelection> findBestMap(LocalPlayer player, ClientLevel level) {
		if (player == null || level == null) {
			return Optional.empty();
		}

		List<HudMapCandidate> candidates = collectCandidates(player.getInventory(), level);
		if (candidates.isEmpty()) {
			return Optional.empty();
		}

		String currentDimension = level.dimension().identifier().toString();
		return HudMapSelector.select(candidates, currentDimension, player.getX(), player.getZ());
	}

	public static List<HudMapCandidate> collectCandidates(Inventory inventory, ClientLevel level) {
		List<HudMapCandidate> candidates = new ArrayList<>();
		if (inventory == null || level == null) {
			return candidates;
		}

		for (int slot = 0; slot < Inventory.INVENTORY_SIZE; slot++) {
			 inspectSlot(inventory.getItem(slot), slot, level, candidates);
		}
		inspectSlot(inventory.getItem(Inventory.SLOT_OFFHAND), Inventory.SLOT_OFFHAND, level, candidates);

		return candidates;
	}

	private static void inspectSlot(
		ItemStack stack,
		int slotIndex,
		ClientLevel level,
		List<HudMapCandidate> out
	) {
		if (stack == null || stack.isEmpty() || !stack.is(Items.FILLED_MAP)) {
			return;
		}

		MapId mapId = stack.get(DataComponents.MAP_ID);
		if (mapId == null) {
			return;
		}

		MapItemSavedData data = MapItem.getSavedData(mapId, level);
		if (data == null || data.dimension == null) {
			return;
		}

		boolean historical = MapStateQuery.isHistorical(stack);
		ModComponents.HistoricalMap historicalComponent = stack.get(ModComponents.HISTORICAL);
		long historicalDay = historicalComponent != null ? historicalComponent.day() : 0L;
		boolean drawing = MapStateQuery.isDrawing(stack);

		out.add(new HudMapCandidate(
			slotIndex,
			mapId.id(),
			data.dimension.identifier().toString(),
			data.centerX,
			data.centerZ,
			data.scale,
			historical,
			historical ? historicalDay : -1L,
			drawing
		));
	}
}
