package io.github.iakee.minimapmod.waypoint;

import io.github.iakee.minimapmod.api.MapStateQuery;
import io.github.iakee.minimapmod.mixin.waypoint.MapItemSavedDataAccessor;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapBanner;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;

/**
 * Server-side glue between banner placement/removal and the vanilla map banner markers.
 */
public final class BannerWaypointService {
	private BannerWaypointService() {
	}

	public static BannerPosKey key(ResourceKey<Level> dimension, BlockPos pos) {
		return new BannerPosKey(dimension.identifier().toString(), pos.getX(), pos.getY(), pos.getZ());
	}

	/**
	 * A banner was placed by {@code player}: every eligible map in the inventory that covers the position gets
	 * the vanilla banner marker (same code path as clicking the banner with the map), without spending ink.
	 */
	public static void onBannerPlaced(ServerLevel level, BlockPos pos, Player player) {
		BannerPosKey key = key(level.dimension(), pos);
		BannerWaypointIndexSavedData index = BannerWaypointIndexSavedData.get(level);
		Set<Integer> handled = new LinkedHashSet<>();

		Inventory inventory = player.getInventory();
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.isEmpty() || !stack.is(Items.FILLED_MAP)) {
				continue;
			}
			MapId mapId = stack.get(DataComponents.MAP_ID);
			if (mapId == null || !handled.add(mapId.id())) {
				continue;
			}
			MapItemSavedData data = level.getMapData(mapId);
			if (data == null) {
				continue;
			}
			boolean eligible = WaypointLogic.canReceiveBannerWaypoint(
				true,
				MapStateQuery.isHistorical(stack),
				data.locked,
				MapStateQuery.isNight(stack)
			);
			if (!eligible || data.dimension != level.dimension()) {
				continue;
			}
			if (!WaypointLogic.isWithinVanillaBannerBounds(data.centerX, data.centerZ, data.scale, pos.getX(), pos.getZ())) {
				continue;
			}
			if (!hasMarkerAt(data, pos)) {
				// toggleBanner adds when the marker is absent; we never call it when present, so it never removes.
				data.toggleBanner(level, pos);
			}
			if (hasMarkerAt(data, pos)) {
				index.add(key, mapId.id());
			}
		}
	}

	/**
	 * A banner block disappeared: remove its marker from every map recorded in the persisted index, even maps
	 * nobody is carrying.
	 */
	public static void onBannerRemoved(ServerLevel level, BlockPos pos) {
		if (level.getServer() != null && !level.getServer().isSameThread()) {
			BlockPos immutable = pos.immutable();
			level.getServer().execute(() -> onBannerRemoved(level, immutable));
			return;
		}
		BannerWaypointIndexSavedData index = BannerWaypointIndexSavedData.get(level);
		BannerPosKey key = key(level.dimension(), pos);
		Set<Integer> mapIds = index.removeBanner(key);
		for (int id : mapIds) {
			MapItemSavedData data = level.getMapData(new MapId(id));
			if (data != null && data.dimension == level.dimension()) {
				removeMarkersAt(data, pos);
			}
		}
	}

	/**
	 * After the vanilla click with a map on a banner, record (or forget) the map in the index.
	 */
	public static void syncIndexForStack(ServerLevel level, BlockPos pos, ItemStack stack) {
		if (stack.isEmpty() || !stack.is(Items.FILLED_MAP)) {
			return;
		}
		MapId mapId = stack.get(DataComponents.MAP_ID);
		if (mapId == null) {
			return;
		}
		MapItemSavedData data = level.getMapData(mapId);
		if (data == null) {
			return;
		}
		BannerWaypointIndexSavedData index = BannerWaypointIndexSavedData.get(level);
		BannerPosKey key = key(level.dimension(), pos);
		if (data.dimension == level.dimension() && hasMarkerAt(data, pos)) {
			index.add(key, mapId.id());
		} else {
			index.remove(key, mapId.id());
		}
	}

	public static boolean hasMarkerAt(MapItemSavedData data, BlockPos pos) {
		for (MapBanner banner : data.getBanners()) {
			if (banner.pos().equals(pos)) {
				return true;
			}
		}
		return false;
	}

	public static boolean removeMarkersAt(MapItemSavedData data, BlockPos pos) {
		MapItemSavedDataAccessor accessor = (MapItemSavedDataAccessor) data;
		Map<String, MapBanner> markers = accessor.minimapmod$getBannerMarkers();
		List<String> toRemove = new ArrayList<>();
		Iterator<Map.Entry<String, MapBanner>> iterator = markers.entrySet().iterator();
		while (iterator.hasNext()) {
			Map.Entry<String, MapBanner> entry = iterator.next();
			if (entry.getValue().pos().equals(pos)) {
				toRemove.add(entry.getKey());
				iterator.remove();
			}
		}
		for (String id : toRemove) {
			accessor.minimapmod$removeDecoration(id);
		}
		if (!toRemove.isEmpty()) {
			data.setDirty();
			return true;
		}
		return false;
	}
}
