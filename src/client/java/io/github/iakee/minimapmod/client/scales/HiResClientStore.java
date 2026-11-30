package io.github.iakee.minimapmod.client.scales;

import io.github.iakee.minimapmod.api.ModConfig;
import io.github.iakee.minimapmod.client.map.CachedMapTextures;
import io.github.iakee.minimapmod.client.night.NightMapTextures;
import io.github.iakee.minimapmod.scales.hires.HiResLogic;
import io.github.iakee.minimapmod.scales.hires.HiResPatchPayload;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.maps.MapId;

/** H5: high-resolution pixels received from the server, by map id, and their textures (LRU). */
public final class HiResClientStore {
	private static final Map<Integer, Entry> MAPS = new HashMap<>();
	private static final CachedMapTextures TEXTURES = new CachedMapTextures("hires_map",
		() -> ModConfig.get().scales().clientTextureCacheSize());

	public static final class Entry {
		final int resolution;
		final byte[] colors;
		int version;

		Entry(int resolution) {
			this.resolution = resolution;
			this.colors = new byte[resolution * resolution];
		}

		public int resolution() {
			return resolution;
		}

		public byte[] colors() {
			return colors;
		}

		public int version() {
			return version;
		}
	}

	private HiResClientStore() {
	}

	public static void init() {
		ClientPlayNetworking.registerGlobalReceiver(HiResPatchPayload.TYPE,
			(payload, context) -> context.client().execute(() -> accept(payload)));
	}

	static void accept(HiResPatchPayload payload) {
		if (!HiResLogic.isValidResolution(payload.resolution())) {
			return;
		}
		Entry entry = MAPS.get(payload.mapId());
		if (entry == null || entry.resolution != payload.resolution()) {
			entry = new Entry(payload.resolution());
			MAPS.put(payload.mapId(), entry);
		}
		HiResPatchPayload.apply(entry.colors, entry.resolution, payload.blockX(), payload.blockZ(), payload.pixels());
		entry.version++;
	}

	public static Entry get(MapId id) {
		return MAPS.get(id.id());
	}

	public static Identifier texture(MapId id, Entry entry) {
		return TEXTURES.get(id.id(), entry.version, entry.resolution,
			() -> NightMapTextures.toArgb(entry.colors, entry.resolution));
	}

	public static void clear() {
		MAPS.clear();
		TEXTURES.clear();
	}
}
