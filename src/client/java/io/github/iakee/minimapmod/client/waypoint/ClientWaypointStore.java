package io.github.iakee.minimapmod.client.waypoint;

import io.github.iakee.minimapmod.waypoint.WaypointSyncPayload;
import java.util.List;

/**
 * Last banner waypoint list received from the server (maps in the local player's inventory).
 */
public final class ClientWaypointStore {
	private static volatile List<WaypointSyncPayload.MapEntry> maps = List.of();

	private ClientWaypointStore() {
	}

	public static List<WaypointSyncPayload.MapEntry> maps() {
		return maps;
	}

	public static void accept(WaypointSyncPayload payload) {
		maps = payload.maps();
	}

	public static void clear() {
		maps = List.of();
	}
}
