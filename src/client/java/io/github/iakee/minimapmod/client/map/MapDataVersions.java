package io.github.iakee.minimapmod.client.map;

import java.util.HashMap;
import java.util.Map;

/** Counts updates of each map's pixels on the client, so derived textures (night, high resolution) know to rebuild. */
public final class MapDataVersions {
	private static final Map<Integer, Integer> VERSIONS = new HashMap<>();

	private MapDataVersions() {
	}

	public static void bump(int mapId) {
		VERSIONS.merge(mapId, 1, Integer::sum);
	}

	public static int get(int mapId) {
		return VERSIONS.getOrDefault(mapId, 0);
	}

	public static void clear() {
		VERSIONS.clear();
	}
}
