package io.github.iakee.minimapmod.waypoint;

import io.github.iakee.minimapmod.api.MapStateQuery;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractBannerBlock;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Sends each player the banner waypoints (exact position, colour and name) of the maps in their inventory.
 *
 * <p>The vanilla map packet only carries decorations in map-pixel coordinates (no Y, half-pixel precision,
 * and the client does not know the map centre), which is not enough to place a waypoint in the 3D world.
 */
public final class WaypointSyncService {
	/** How often (in server ticks) the per-player waypoint list is rebuilt and, if changed, re-sent. */
	public static final int SYNC_INTERVAL_TICKS = 10;

	private static final Map<UUID, WaypointSyncPayload> LAST_SENT = new HashMap<>();
	private static int tickCounter;

	private WaypointSyncService() {
	}

	public static void onServerTick(MinecraftServer server) {
		if (++tickCounter < SYNC_INTERVAL_TICKS) {
			return;
		}
		tickCounter = 0;
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncPlayer(player);
		}
	}

	public static void forget(UUID playerId) {
		LAST_SENT.remove(playerId);
	}

	public static void clear() {
		LAST_SENT.clear();
		tickCounter = 0;
	}

	public static void syncPlayer(ServerPlayer player) {
		if (!ServerPlayNetworking.canSend(player, WaypointSyncPayload.TYPE)) {
			return;
		}
		WaypointSyncPayload payload = buildPayload(player);
		WaypointSyncPayload previous = LAST_SENT.get(player.getUUID());
		if (payload.equals(previous)) {
			return;
		}
		LAST_SENT.put(player.getUUID(), payload);
		ServerPlayNetworking.send(player, payload);
	}

	static WaypointSyncPayload buildPayload(ServerPlayer player) {
		ServerLevel level = player.level();
		BannerWaypointIndexSavedData index = BannerWaypointIndexSavedData.get(level);
		Inventory inventory = player.getInventory();
		Set<Integer> seen = new LinkedHashSet<>();
		List<WaypointSyncPayload.MapEntry> entries = new ArrayList<>();

		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty() || !stack.is(Items.FILLED_MAP)) {
				continue;
			}
			if (!WaypointLogic.canDisplayWaypointsFromMap(true, MapStateQuery.isHistorical(stack))) {
				continue;
			}
			MapId mapId = stack.get(DataComponents.MAP_ID);
			if (mapId == null || !seen.add(mapId.id())) {
				continue;
			}
			MapItemSavedData data = level.getMapData(mapId);
			if (data == null) {
				continue;
			}
			if (data.dimension == level.dimension()) {
				pruneMissingBanners(level, data);
			}
			List<MapBanner> banners = new ArrayList<>(data.getBanners());
			if (banners.isEmpty()) {
				continue;
			}
			// Maps that got their markers another way (locked copy, vanilla click before the mod...) are indexed
			// here too, so breaking the banner later still finds them.
			for (MapBanner banner : banners) {
				index.add(BannerWaypointService.key(data.dimension, banner.pos()), mapId.id());
			}
			entries.add(new WaypointSyncPayload.MapEntry(
				mapId.id(),
				data.dimension.identifier().toString(),
				data.centerX,
				data.centerZ,
				data.scale,
				banners
			));
		}
		return new WaypointSyncPayload(entries);
	}

	/**
	 * Self-healing: drops markers whose banner block is gone in a loaded chunk (for instance removed while the
	 * mod was not installed). Unloaded chunks are left alone.
	 */
	private static void pruneMissingBanners(ServerLevel level, MapItemSavedData data) {
		List<BlockPos> missing = null;
		for (MapBanner banner : data.getBanners()) {
			BlockPos pos = banner.pos();
			if (level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof AbstractBannerBlock)) {
				if (missing == null) {
					missing = new ArrayList<>();
				}
				missing.add(pos);
			}
		}
		if (missing != null) {
			for (BlockPos pos : missing) {
				BannerWaypointService.onBannerRemoved(level, pos);
				BannerWaypointService.removeMarkersAt(data, pos);
			}
		}
	}
}
