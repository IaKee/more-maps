package io.github.iakee.minimapmod.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.iakee.minimapmod.MinimapMod;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import net.fabricmc.loader.api.FabricLoader;

public record ModConfig(Ink ink, Hud hud, Scales scales, Waypoint waypoint, History history, Night night,
	Death death) {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "minimapmod.json";
	private static volatile ModConfig instance = defaults();

	public static ModConfig defaults() {
		return new ModConfig(
			new Ink(4096),
			new Hud("TOP_RIGHT", 128, 1.0, false, false, true, true),
			new Scales(6),
			new Waypoint(1024, 4),
			new History(512),
			new Night(6),
			new Death(true, 7)
		);
	}

	public static ModConfig get() {
		return instance;
	}

	public static ModConfig load() {
		Path path = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
		instance = read(path);
		instance.save(path);
		return instance;
	}

	public static ModConfig read(Path path) {
		if (!Files.isRegularFile(path)) {
			return defaults();
		}
		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			JsonElement element = JsonParser.parseReader(reader);
			if (!element.isJsonObject()) {
				return defaults();
			}
			return fromJson(element.getAsJsonObject());
		} catch (Exception exception) {
			MinimapMod.LOGGER.warn("Could not read {}; using defaults", path, exception);
			return defaults();
		}
	}

	public void save(Path path) {
		try {
			Path parent = path.getParent();
			if (parent != null) {
				Files.createDirectories(parent);
			}
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(this, writer);
			}
		} catch (IOException exception) {
			MinimapMod.LOGGER.warn("Could not write {}", path, exception);
		}
	}

	private static ModConfig fromJson(JsonObject root) {
		ModConfig defaults = defaults();
		JsonObject ink = object(root, "ink");
		JsonObject hud = object(root, "hud");
		JsonObject scales = object(root, "scales");
		JsonObject waypoint = object(root, "waypoint");
		JsonObject history = object(root, "history");
		JsonObject night = object(root, "night");
		JsonObject death = object(root, "death");
		return new ModConfig(
			new Ink(integer(ink, "pixelsPerInkSac", defaults.ink.pixelsPerInkSac)),
			new Hud(
				string(hud, "corner", defaults.hud.corner),
				integer(hud, "size", defaults.hud.size),
				number(hud, "opacity", defaults.hud.opacity),
				bool(hud, "rotate", defaults.hud.rotate),
				bool(hud, "circle", defaults.hud.circle),
				bool(hud, "showCoords", defaults.hud.showCoords),
				bool(hud, "showBiome", defaults.hud.showBiome)
			),
			new Scales(
				integer(scales, "maxScale", defaults.scales.maxScale),
				bool(scales, "hiResEnabled", defaults.scales.hiResEnabled),
				resolutionMap(scales, defaults.scales.resolutionByScale),
				integer(scales, "clientTextureCacheSize", defaults.scales.clientTextureCacheSize),
				integer(scales, "maxHiResBytesPerTick", defaults.scales.maxHiResBytesPerTick)
			),
			new Waypoint(
				integer(waypoint, "maxRenderDistance", defaults.waypoint.maxRenderDistance),
				integer(waypoint, "hideWithin", defaults.waypoint.hideWithin)
			),
			new History(integer(history, "maxDiskMb", defaults.history.maxDiskMb)),
			new Night(integer(night, "minLightLevel", defaults.night.minLightLevel)),
			new Death(
				bool(death, "enabled", defaults.death.enabled),
				integer(death, "forgetEndedAfterDays", defaults.death.forgetEndedAfterDays)
			)
		);
	}

	private static Map<String, Integer> resolutionMap(JsonObject scales, Map<String, Integer> fallback) {
		JsonObject object = object(scales, "resolutionByScale");
		if (object.size() == 0) {
			return fallback;
		}
		Map<String, Integer> result = new TreeMap<>();
		for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
			try {
				Integer.parseInt(entry.getKey());
				result.put(entry.getKey(), entry.getValue().getAsInt());
			} catch (RuntimeException ignored) {
				// Skip invalid entries and keep the rest.
			}
		}
		return result.isEmpty() ? fallback : result;
	}

	private static JsonObject object(JsonObject root, String name) {
		JsonElement element = root.get(name);
		return element != null && element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
	}

	private static int integer(JsonObject object, String name, int fallback) {
		try {
			return object.has(name) ? object.get(name).getAsInt() : fallback;
		} catch (RuntimeException ignored) {
			return fallback;
		}
	}

	private static double number(JsonObject object, String name, double fallback) {
		try {
			return object.has(name) ? object.get(name).getAsDouble() : fallback;
		} catch (RuntimeException ignored) {
			return fallback;
		}
	}

	private static boolean bool(JsonObject object, String name, boolean fallback) {
		try {
			return object.has(name) ? object.get(name).getAsBoolean() : fallback;
		} catch (RuntimeException ignored) {
			return fallback;
		}
	}

	private static String string(JsonObject object, String name, String fallback) {
		try {
			return object.has(name) ? object.get(name).getAsString() : fallback;
		} catch (RuntimeException ignored) {
			return fallback;
		}
	}

	public record Ink(int pixelsPerInkSac) {
	}

	public record Hud(
		String corner,
		int size,
		double opacity,
		boolean rotate,
		boolean circle,
		boolean showCoords,
		boolean showBiome
	) {
	}

	/**
	 * {@code resolutionByScale}: side in pixels of maps of each scale above 4 (D52). A scale without an entry uses
	 * the entry of the highest listed scale below it; scales 0-4 are always vanilla 128.
	 */
	public record Scales(int maxScale, boolean hiResEnabled, Map<String, Integer> resolutionByScale,
		int clientTextureCacheSize, int maxHiResBytesPerTick) {
		public Scales(int maxScale) {
			this(maxScale, true, Map.of("5", 256, "6", 512, "7", 512), 16, 32768);
		}

		public Scales {
			resolutionByScale = resolutionByScale == null ? Map.of() : Map.copyOf(resolutionByScale);
		}
	}

	public record Waypoint(int maxRenderDistance, int hideWithin) {
	}

	public record History(int maxDiskMb) {
	}

	/** {@code minLightLevel}: blocks with at least this light emission are light sources of the night map (D53). */
	public record Night(int minLightLevel) {
	}

	/** {@code forgetEndedAfterDays}: game days an ended death point stays in the server index (E10.4). */
	public record Death(boolean enabled, int forgetEndedAfterDays) {
	}
}
