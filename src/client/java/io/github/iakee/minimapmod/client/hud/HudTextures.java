package io.github.iakee.minimapmod.client.hud;

import com.mojang.blaze3d.platform.NativeImage;
import io.github.iakee.minimapmod.MinimapMod;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

public final class HudTextures {
	public static final Identifier FRAME_SQUARE = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/frame_square.png"
	);
	public static final Identifier FRAME_SEPIA = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/frame_sepia.png"
	);
	public static final Identifier FRAME_CIRCLE = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/frame_circle.png"
	);
	public static final Identifier FRAME_CIRCLE_SEPIA = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/frame_circle_sepia.png"
	);
	public static final Identifier PLAYER_ARROW = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/player_arrow.png"
	);
	public static final Identifier TARGET_ARROW = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/target_arrow.png"
	);
	public static final Identifier QUILL_ICON = Identifier.fromNamespaceAndPath(
		MinimapMod.MOD_ID,
		"textures/gui/hud/quill_icon.png"
	);

	private static boolean fallbackInitialized;

	private HudTextures() {
	}

	public static void ensureRegistered(Minecraft minecraft) {
		if (fallbackInitialized || minecraft == null) {
			return;
		}
		TextureManager textureManager = minecraft.getTextureManager();
		ResourceManager resourceManager = minecraft.getResourceManager();
		if (textureManager == null || resourceManager == null) {
			return;
		}

		registerFallbackIfMissing(resourceManager, textureManager, FRAME_SQUARE, createSquareFrame(false));
		registerFallbackIfMissing(resourceManager, textureManager, FRAME_SEPIA, createSquareFrame(true));
		registerFallbackIfMissing(resourceManager, textureManager, FRAME_CIRCLE, createCircleFrame(false));
		registerFallbackIfMissing(resourceManager, textureManager, FRAME_CIRCLE_SEPIA, createCircleFrame(true));
		registerFallbackIfMissing(resourceManager, textureManager, PLAYER_ARROW, createArrowIcon(0xFFFFFFFF, 0xFF1F242B));
		registerFallbackIfMissing(resourceManager, textureManager, TARGET_ARROW, createArrowIcon(0xFFFFC94A, 0xFF3B2308));
		registerFallbackIfMissing(resourceManager, textureManager, QUILL_ICON, createQuillIcon());
		fallbackInitialized = true;
	}

	private static void registerFallbackIfMissing(
		ResourceManager resourceManager,
		TextureManager textureManager,
		Identifier id,
		NativeImage image
	) {
		if (resourceManager.getResource(id).isPresent()) {
			image.close();
			return;
		}
		DynamicTexture texture = new DynamicTexture(id::toString, image);
		texture.upload();
		textureManager.register(id, texture);
	}

	private static NativeImage createSquareFrame(boolean sepia) {
		int size = 128;
		NativeImage image = new NativeImage(size, size, true);
		int outerDark = sepia ? 0xFF3E2916 : 0xFF23272E;
		int midTone = sepia ? 0xFF8C6338 : 0xFF5D6675;
		int highlight = sepia ? 0xFFC89B62 : 0xFF9AA6B8;
		int cornerGold = sepia ? 0xFFE3B878 : 0xFFD4B16A;

		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				int dist = Math.min(Math.min(x, size - 1 - x), Math.min(y, size - 1 - y));
				if (dist >= 4) {
					image.setPixel(x, y, 0x00000000);
					continue;
				}
				boolean isCorner = (x < 10 || x >= size - 10) && (y < 10 || y >= size - 10);
				int color;
				if (dist == 0 || dist == 3) {
					color = outerDark;
				} else if (dist == 1) {
					color = isCorner ? cornerGold : highlight;
				} else {
					color = isCorner ? highlight : midTone;
				}
				image.setPixel(x, y, color);
			}
		}
		return image;
	}

	private static NativeImage createCircleFrame(boolean sepia) {
		int size = 128;
		NativeImage image = new NativeImage(size, size, true);
		int outerDark = sepia ? 0xFF3E2916 : 0xFF23272E;
		int midTone = sepia ? 0xFF8C6338 : 0xFF5D6675;
		int highlight = sepia ? 0xFFC89B62 : 0xFF9AA6B8;
		double center = (size - 1) * 0.5;
		double outerRadius = size * 0.5 - 0.5;
		double innerRadius = outerRadius - 4.5;

		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				double r = Math.hypot(x - center, y - center);
				if (r < innerRadius || r > outerRadius) {
					image.setPixel(x, y, 0x00000000);
					continue;
				}
				double band = (r - innerRadius) / (outerRadius - innerRadius);
				int color;
				if (band < 0.22 || band > 0.80) {
					color = outerDark;
				} else if (band < 0.52) {
					color = midTone;
				} else {
					color = highlight;
				}
				image.setPixel(x, y, color);
			}
		}
		return image;
	}

	private static NativeImage createArrowIcon(int fillArgb, int outlineArgb) {
		int size = 16;
		NativeImage image = new NativeImage(size, size, true);
		double cx = 7.5;
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, 0x00000000);
				if (y < 2 || y > 13) {
					continue;
				}
				double halfWidth = (y - 2) * 0.45;
				double dx = Math.abs(x - cx);
				int notchY = 11 - (int) Math.round(dx * 0.7);
				if (dx <= halfWidth + 1.0 && y <= notchY + 2) {
					if (dx >= halfWidth || y == 2 || y >= notchY + 1) {
						image.setPixel(x, y, outlineArgb);
					} else {
						image.setPixel(x, y, fillArgb);
					}
				}
			}
		}
		return image;
	}

	private static NativeImage createQuillIcon() {
		int size = 16;
		NativeImage image = new NativeImage(size, size, true);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				image.setPixel(x, y, 0x00000000);
			}
		}
		for (int i = 2; i <= 13; i++) {
			int x = i;
			int y = 15 - i;
			image.setPixel(x, y, i < 5 ? 0xFF3B2A1A : 0xFFF5F2EB);
			if (i >= 5 && i <= 12) {
				if (x + 1 < size) {
					image.setPixel(x + 1, y, 0xFFD9D2C5);
				}
				if (y - 1 >= 0) {
					image.setPixel(x, y - 1, 0xFFFFFFFF);
				}
			}
		}
		image.setPixel(2, 13, 0xFF1B263B);
		image.setPixel(3, 12, 0xFF1B263B);
		return image;
	}
}
