package io.github.iakee.minimapmod.client.waypoint;

import io.github.iakee.minimapmod.waypoint.WaypointSyncPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

/**
 * Banner waypoints, client side: receives the waypoint list and draws beams + labels in the 3D world.
 */
public final class WaypointModule {
	private WaypointModule() {
	}

	public static void initClient() {
		ClientPlayNetworking.registerGlobalReceiver(
			WaypointSyncPayload.TYPE,
			(payload, context) -> ClientWaypointStore.accept(payload)
		);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientWaypointStore.clear());
		LevelRenderEvents.COLLECT_SUBMITS.register(WaypointWorldRenderer::render);
	}
}
