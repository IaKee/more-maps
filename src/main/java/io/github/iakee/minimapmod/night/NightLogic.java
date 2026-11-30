package io.github.iakee.minimapmod.night;

import io.github.iakee.minimapmod.api.ModComponents.LightPoint;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Pure rules of the night map: which blocks are light sources, their glow color and the "photo" of a map. */
public final class NightLogic {
	/** Upper bound of lights stored on one item, to keep the item small; the brightest win. */
	public static final int MAX_LIGHTS_PER_MAP = 2048;
	/** A light deeper than this below the surface of its column is underground and does not show on the map. */
	public static final int MAX_DEPTH_BELOW_SURFACE = 8;
	/** {@code NIGHT.day} of a map crafted with glow ink whose lights the server has not filled in yet. */
	public static final long PENDING_DAY = Long.MIN_VALUE;

	public static final int WARM = 0xFFB347;
	public static final int SOUL = 0x63D8FF;
	public static final int PALE = 0xFFF2C0;
	public static final int RED = 0xFF3B30;
	public static final int PURPLE = 0xB86BFF;
	public static final int GREEN = 0x9BFFB0;

	private NightLogic() {
	}

	/** D53: emission at least {@code minLevel}. */
	public static boolean isLightSource(int emission, int minLevel) {
		return emission > 0 && emission >= Math.max(1, minLevel);
	}

	/** Shows on the map: in dimensions with a sky, only lights near the surface of their column (not in caves). */
	public static boolean isVisibleFromAbove(boolean hasSkyLight, int y, int surfaceY) {
		return !hasSkyLight || y >= surfaceY - MAX_DEPTH_BELOW_SURFACE;
	}

	/** Glow color by block id path ({@code minecraft:soul_torch} → {@code soul_torch}). */
	public static int colorFor(String blockPath) {
		String path = blockPath.contains(":") ? blockPath.substring(blockPath.indexOf(':') + 1) : blockPath;
		if (path.contains("soul")) {
			return SOUL;
		}
		if (path.contains("redstone")) {
			return path.contains("lamp") ? PALE : RED;
		}
		if (path.contains("portal") || path.contains("crying_obsidian") || path.contains("respawn_anchor")
			|| path.contains("end_gateway")) {
			return PURPLE;
		}
		if (path.contains("glow_lichen") || path.contains("sea_pickle") || path.contains("verdant")) {
			return GREEN;
		}
		if (path.contains("glowstone") || path.contains("sea_lantern") || path.contains("froglight")
			|| path.contains("end_rod") || path.contains("beacon") || path.contains("conduit")
			|| path.contains("copper_bulb") || path.contains("shroomlight")) {
			return PALE;
		}
		return WARM;
	}

	/**
	 * The "photo" of a map (D31, D33): lights inside the map area, only over pixels the map has drawn, one per
	 * pixel (the brightest), at most {@link #MAX_LIGHTS_PER_MAP}. Coordinates in pixels of the 128x128 map.
	 */
	public static List<LightPoint> photo(Collection<LightTimeline.Light> lights, byte[] colors, int centerX,
		int centerZ, int scale) {
		int blocksPerPixel = 1 << scale;
		Map<Integer, LightPoint> byPixel = new HashMap<>();
		for (LightTimeline.Light light : lights) {
			int px = Math.floorDiv(light.x() - centerX, blocksPerPixel) + 64;
			int pz = Math.floorDiv(light.z() - centerZ, blocksPerPixel) + 64;
			if (px < 0 || px >= 128 || pz < 0 || pz >= 128) {
				continue;
			}
			int index = px + pz * 128;
			if (index >= colors.length || colors[index] == 0) {
				continue;
			}
			LightPoint existing = byPixel.get(index);
			if (existing == null || light.level() > existing.level()) {
				byPixel.put(index, new LightPoint(px, pz, light.level(), light.colorRgb()));
			}
		}
		List<LightPoint> result = new ArrayList<>(byPixel.values());
		result.sort(Comparator.comparingInt(LightPoint::level).reversed()
			.thenComparingInt(LightPoint::pz).thenComparingInt(LightPoint::px));
		return result.size() > MAX_LIGHTS_PER_MAP ? List.copyOf(result.subList(0, MAX_LIGHTS_PER_MAP)) : result;
	}
}
