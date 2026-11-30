package io.github.iakee.minimapmod.waypoint;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/**
 * Banner waypoints, server side.
 *
 * <ul>
 *   <li>placing any banner adds the vanilla banner marker to every eligible map in the placer's inventory that
 *   covers it ({@code BannerPlaceBlockItemMixin});</li>
 *   <li>removing a banner removes its marker from every map recorded in the persisted index
 *   ({@code BannerRemovalLevelChunkMixin}, {@link BannerWaypointIndexSavedData});</li>
 *   <li>the vanilla map-on-banner click keeps working and updates the index ({@code BannerToggleMapItemMixin});</li>
 *   <li>players receive the exact waypoint positions of the maps they carry ({@link WaypointSyncService}).</li>
 * </ul>
 */
public final class WaypointModule {
	private WaypointModule() {
	}

	public static void init() {
		PayloadTypeRegistry.clientboundPlay().register(WaypointSyncPayload.TYPE, WaypointSyncPayload.STREAM_CODEC);
		ServerTickEvents.END_SERVER_TICK.register(WaypointSyncService::onServerTick);
		ServerPlayConnectionEvents.DISCONNECT.register(
			(handler, server) -> WaypointSyncService.forget(handler.getPlayer().getUUID())
		);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> WaypointSyncService.clear());
	}
}
