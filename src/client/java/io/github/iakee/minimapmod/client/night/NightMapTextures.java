package io.github.iakee.minimapmod.client.night;

import io.github.iakee.minimapmod.api.ModComponents.NightMap;
import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.client.map.CachedMapTextures;
import io.github.iakee.minimapmod.client.map.MapDataVersions;
import io.github.iakee.minimapmod.night.NightRenderMath;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapId;

/** Night textures of night maps (E9.5): the map pixels darkened, with a glow around each light of the photo. */
public final class NightMapTextures {
	private static final CachedMapTextures CACHE = new CachedMapTextures("night_map",
		() -> ModConfig.get().scales().clientTextureCacheSize());

	private NightMapTextures() {
	}

	/** {@code colors}: packed map colors of side {@code resolution} (128, or the high-resolution pixels). */
	public static Identifier texture(MapId id, byte[] colors, int resolution, int colorsVersion, NightMap night) {
		long stamp = ((long) colorsVersion << 32) ^ night.lights().hashCode() ^ ((long) resolution << 20);
		return CACHE.get(id.id(), stamp, resolution, () -> {
			int[] day = toArgb(colors, resolution);
			return NightRenderMath.render(day, resolution, night.lights());
		});
	}

	public static int version(MapId id) {
		return MapDataVersions.get(id.id());
	}

	public static int[] toArgb(byte[] colors, int resolution) {
		int[] argb = new int[resolution * resolution];
		for (int i = 0; i < argb.length && i < colors.length; i++) {
			int packed = colors[i] & 0xFF;
			argb[i] = packed / 4 == 0 ? 0 : MapColor.getColorFromPackedId(packed);
		}
		return argb;
	}

	public static void clear() {
		CACHE.clear();
	}
}
