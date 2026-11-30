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
import net.fabricmc.loader.api.FabricLoader;

public record ModConfig(Ink ink, Hud hud, Scales scales, Waypoint waypoint, History history) {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final String FILE_NAME = "minimapmod.json";
	private static volatile ModConfig instance = defaults();

	public static ModConfig defaults() {
		return new ModConfig(
			new Ink(4096),
			new Hud("TOP_RIGHT", 128, 1.0, false, false, true, true),
			new Scales(6),
			new Waypoint(1024, 4),
			new History(512)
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
			new Scales(integer(scales, "maxScale", defaults.scales.maxScale)),
			new Waypoint(
				integer(waypoint, "maxRenderDistance", defaults.waypoint.maxRenderDistance),
				integer(waypoint, "hideWithin", defaults.waypoint.hideWithin)
			),
			new History(integer(history, "maxDiskMb", defaults.history.maxDiskMb))
		);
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

	public record Scales(int maxScale) {
	}

	public record Waypoint(int maxRenderDistance, int hideWithin) {
	}

	public record History(int maxDiskMb) {
	}
}
