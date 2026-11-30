package io.github.iakee.minimapmod.hud;

import java.util.Locale;

public enum HudCorner {
	TOP_LEFT,
	TOP_RIGHT,
	BOTTOM_LEFT,
	BOTTOM_RIGHT;

	public static HudCorner fromConfig(String value) {
		if (value == null || value.isBlank()) {
			return TOP_RIGHT;
		}
		try {
			return HudCorner.valueOf(value.trim().toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ignored) {
			return TOP_RIGHT;
		}
	}

	public int computeX(int screenWidth, int boxWidth, int margin) {
		return switch (this) {
			case TOP_LEFT, BOTTOM_LEFT -> margin;
			case TOP_RIGHT, BOTTOM_RIGHT -> Math.max(margin, screenWidth - boxWidth - margin);
		};
	}

	public int computeY(int screenHeight, int totalHeight, int margin) {
		return switch (this) {
			case TOP_LEFT, TOP_RIGHT -> margin;
			case BOTTOM_LEFT, BOTTOM_RIGHT -> Math.max(margin, screenHeight - totalHeight - margin);
		};
	}
}
