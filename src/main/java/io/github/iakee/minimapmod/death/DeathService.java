package io.github.iakee.minimapmod.death;

import io.github.iakee.minimapmod.MinimapMod;
import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.api.ModComponents;
import io.github.iakee.minimapmod.api.ModComponents.DeathMarker;
import io.github.iakee.minimapmod.api.ModComponents.DeathMarkers;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.history.HistoryService;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/** Server side of the death location (E10): writes the point on death, tracks its items, syncs drawing maps. */
public final class DeathService {
	/** Death being recorded while the player's items drop, or {@code null}. Server thread only. */
	private static DeathPoint capturing;
	private static ServerPlayer capturingPlayer;

	private DeathService() {
	}

	private static boolean enabled() {
		return ModConfig.get().death().enabled();
	}

	/** E10.1: called right before a dying player drops the inventory. */
	public static void beforeDeathDrops(ServerPlayer player, ServerLevel level) {
		capturing = null;
		capturingPlayer = null;
		// D49: with keepInventory nothing drops, so nothing is written.
		if (!enabled() || level.getGameRules().get(GameRules.KEEP_INVENTORY)) {
			return;
		}
		String dimension = level.dimension().identifier().toString();
		int x = player.getBlockX();
		int y = player.getBlockY();
		int z = player.getBlockZ();
		List<ItemStack> maps = new ArrayList<>();
		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (!stack.is(Items.FILLED_MAP) || !MapStateQuery.isDrawing(stack) || MapStateQuery.isHistorical(stack)
				|| MapStateQuery.isNight(stack)) {
				continue;
			}
			MapItemSavedData data = MapItem.getSavedData(stack, level);
			if (data == null || data.locked || !data.dimension.equals(level.dimension())) {
				continue;
			}
			if (DeathPointIndex.MapArea.of(dimension, data.centerX, data.centerZ, data.scale)
				.contains(new DeathMarker(UUID.randomUUID(), player.getUUID(), "", dimension, x, y, z, 0))) {
				maps.add(stack);
			}
		}
		if (maps.isEmpty()) {
			return;
		}
		long day = HistoryService.currentDay(level.getServer());
		DeathMarker marker = new DeathMarker(UUID.randomUUID(), player.getUUID(),
			player.getPlainTextName(), dimension, x, y, z, day);
		for (ItemStack map : maps) {
			addMarker(map, marker);
		}
		capturing = new DeathPoint(marker, List.of(), -1L);
		capturingPlayer = player;
	}

	/** E10.2: an item entity created while {@code dropper}'s death items drop. */
	public static void onDeathItemCreated(Entity dropper, ItemEntity item) {
		if (capturing != null && dropper == capturingPlayer && item != null) {
			capturing.tracked().add(item.getUUID());
		}
	}

	/** Right after the drops: the point exists only if something actually fell (D36, D49). */
	public static void afterDeathDrops(ServerPlayer player, ServerLevel level) {
		DeathPoint point = capturing;
		capturing = null;
		capturingPlayer = null;
		if (point == null) {
			return;
		}
		if (point.tracked().isEmpty()) {
			return;
		}
		DeathPointsSavedData saved = DeathPointsSavedData.get(level.getServer());
		saved.index().add(point);
		saved.setDirty();
		MinimapMod.LOGGER.debug("Death point {} of {} with {} items", point.id(), player.getPlainTextName(),
			point.tracked().size());
	}

	/** Two item entities merged: the receiving one inherits the tracking of the other (E10.2). */
	public static void onItemsMerging(MinecraftServer server, ItemEntity into, ItemEntity from) {
		if (server == null) {
			return;
		}
		DeathPointsSavedData saved = DeathPointsSavedData.get(server);
		if (saved.index().transfer(from.getUUID(), into.getUUID())) {
			saved.setDirty();
		}
	}

	/** E10.3: an item entity left a level. Only real destruction counts, not chunk unloads or portals. */
	public static void onItemRemoved(ItemEntity item, ServerLevel level) {
		Entity.RemovalReason reason = item.getRemovalReason();
		if (reason == null || !reason.shouldDestroy()) {
			return;
		}
		DeathPointsSavedData saved = DeathPointsSavedData.get(level.getServer());
		if (!saved.index().isTracked(item.getUUID())) {
			return;
		}
		DeathPoint ended = saved.index().itemGone(item.getUUID(), HistoryService.currentDay(level.getServer()));
		saved.setDirty();
		if (ended != null) {
			MinimapMod.LOGGER.debug("Death point {} ended", ended.id());
		}
	}

	/** E10.5/E10.6 + D48: a drawing map in a player's inventory gets markers of active points and loses ended ones. */
	public static void syncDrawingMap(ItemStack stack, ServerLevel level, MapItemSavedData data) {
		if (!enabled() || !MapStateQuery.isDrawing(stack)) {
			return;
		}
		DeathPointIndex index = DeathPointsSavedData.get(level.getServer()).index();
		List<DeathMarker> current = MapStateQuery.deathMarkers(stack);
		if (current.isEmpty() && index.all().isEmpty()) {
			return;
		}
		DeathPointIndex.MapArea area = DeathPointIndex.MapArea.of(data.dimension.identifier().toString(),
			data.centerX, data.centerZ, data.scale);
		List<DeathMarker> synced = index.syncDrawingMap(current, area);
		if (!synced.equals(current)) {
			if (synced.isEmpty()) {
				stack.remove(ModComponents.DEATH_MARKERS);
			} else {
				stack.set(ModComponents.DEATH_MARKERS, new DeathMarkers(synced));
			}
		}
	}

	/** Once per game day: forget ended points after the configured days (E10.4). */
	public static void forgetOldPoints(MinecraftServer server) {
		DeathPointsSavedData saved = DeathPointsSavedData.get(server);
		if (saved.index().forgetEnded(HistoryService.currentDay(server),
			ModConfig.get().death().forgetEndedAfterDays()) > 0) {
			saved.setDirty();
		}
	}

	private static void addMarker(ItemStack map, DeathMarker marker) {
		List<DeathMarker> markers = new ArrayList<>(MapStateQuery.deathMarkers(map));
		markers.add(marker);
		map.set(ModComponents.DEATH_MARKERS, new DeathMarkers(markers));
	}
}
