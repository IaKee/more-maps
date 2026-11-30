package io.github.iakee.minimapmod.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.iakee.minimapmod.MinimapMod;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Textures derived from maps (night version, high resolution), at most {@code capacity} at a time: the least
 * recently used one is released, unlike the vanilla map textures, which live until the world is left.
 */
public final class CachedMapTextures {
	private final String prefix;
	private final Supplier<Integer> capacity;
	private final LinkedHashMap<Integer, Entry> entries = new LinkedHashMap<>(16, 0.75F, true);

	private static final class Entry {
		Identifier location;
		DynamicTexture texture;
		int resolution;
		long stamp;
	}

	public CachedMapTextures(String prefix, Supplier<Integer> capacity) {
		this.prefix = prefix;
		this.capacity = capacity;
	}

	/**
	 * Texture of {@code mapId}; {@code pixels} (ARGB, {@code resolution}² row-major) is only computed when the map
	 * is new in the cache or its {@code stamp} changed.
	 */
	public Identifier get(int mapId, long stamp, int resolution, Supplier<int[]> pixels) {
		Entry entry = entries.get(mapId);
		if (entry != null && entry.stamp == stamp && entry.resolution == resolution) {
			return entry.location;
		}
		Minecraft minecraft = Minecraft.getInstance();
		if (entry == null || entry.resolution != resolution) {
			if (entry != null) {
				minecraft.getTextureManager().release(entry.location);
			}
			entry = new Entry();
			entry.location = Identifier.fromNamespaceAndPath(MinimapMod.MOD_ID, prefix + "/" + mapId);
			Identifier location = entry.location;
			entry.texture = new DynamicTexture(location::toString, resolution, resolution, true);
			entry.resolution = resolution;
			minecraft.getTextureManager().register(entry.location, entry.texture);
			entries.put(mapId, entry);
		}
		entry.stamp = stamp;
		NativeImage image = entry.texture.getPixels();
		if (image != null) {
			int[] argb = pixels.get();
			for (int z = 0; z < resolution; z++) {
				for (int x = 0; x < resolution; x++) {
					image.setPixel(x, z, argb[x + z * resolution]);
				}
			}
			entry.texture.upload();
		}
		evict(minecraft);
		return entry.location;
	}

	public boolean contains(int mapId) {
		return entries.containsKey(mapId);
	}

	private void evict(Minecraft minecraft) {
		int max = Math.max(1, capacity.get());
		Iterator<Map.Entry<Integer, Entry>> iterator = entries.entrySet().iterator();
		while (entries.size() > max && iterator.hasNext()) {
			Entry oldest = iterator.next().getValue();
			minecraft.getTextureManager().release(oldest.location);
			iterator.remove();
		}
	}

	public void clear() {
		Minecraft minecraft = Minecraft.getInstance();
		for (Entry entry : entries.values()) {
			minecraft.getTextureManager().release(entry.location);
		}
		entries.clear();
	}
}
