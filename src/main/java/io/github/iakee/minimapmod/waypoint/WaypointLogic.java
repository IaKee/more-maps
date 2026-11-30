package io.github.iakee.minimapmod.waypoint;

public final class WaypointLogic {
	public static final int MAP_PIXEL_SIZE = 128;
	public static final int MAP_HALF_PIXEL_SIZE = MAP_PIXEL_SIZE / 2;
	public static final double VANILLA_BANNER_HALF_RANGE = 63.0;

	private WaypointLogic() {
	}

	public static boolean canReceiveBannerWaypoint(
		boolean isFilledMap,
		boolean isHistorical,
		boolean isLocked,
		boolean isNight
	) {
		return isFilledMap && !isHistorical && !isLocked && !isNight;
	}

	public static boolean canDisplayWaypointsFromMap(boolean isFilledMap, boolean isHistorical) {
		return isFilledMap && !isHistorical;
	}

	public static int blocksPerPixel(int scale) {
		int clampedScale = Math.clamp(scale, 0, 16);
		return 1 << clampedScale;
	}

	public static int halfSizeBlocks(int scale) {
		return MAP_HALF_PIXEL_SIZE * blocksPerPixel(scale);
	}

	public static boolean coversBlock(
		String mapDimension,
		int centerX,
		int centerZ,
		int scale,
		String targetDimension,
		int blockX,
		int blockZ
	) {
		if (mapDimension == null || !mapDimension.equals(targetDimension)) {
			return false;
		}
		int half = halfSizeBlocks(scale);
		return blockX >= centerX - half
			&& blockX < centerX + half
			&& blockZ >= centerZ - half
			&& blockZ < centerZ + half;
	}

	public static boolean isWithinVanillaBannerBounds(
		int centerX,
		int centerZ,
		int scale,
		int blockX,
		int blockZ
	) {
		int step = blocksPerPixel(scale);
		double relX = ((blockX + 0.5) - centerX) / (double) step;
		double relZ = ((blockZ + 0.5) - centerZ) / (double) step;
		return relX >= -VANILLA_BANNER_HALF_RANGE
			&& relZ >= -VANILLA_BANNER_HALF_RANGE
			&& relX <= VANILLA_BANNER_HALF_RANGE
			&& relZ <= VANILLA_BANNER_HALF_RANGE;
	}

	public static double distanceToWaypoint(
		double playerX,
		double playerY,
		double playerZ,
		int bannerX,
		int bannerY,
		int bannerZ
	) {
		double dx = (bannerX + 0.5) - playerX;
		double dy = (bannerY + 0.5) - playerY;
		double dz = (bannerZ + 0.5) - playerZ;
		return Math.sqrt(dx * dx + dy * dy + dz * dz);
	}

	public static int displayDistanceBlocks(
		double playerX,
		double playerY,
		double playerZ,
		int bannerX,
		int bannerY,
		int bannerZ
	) {
		return Math.max(0, (int) Math.round(distanceToWaypoint(playerX, playerY, playerZ, bannerX, bannerY, bannerZ)));
	}

	public static boolean shouldRenderInWorld(double distanceBlocks, int maxRenderDistance, int hideWithin) {
		if (maxRenderDistance <= 0 || Double.isNaN(distanceBlocks) || Double.isInfinite(distanceBlocks)) {
			return false;
		}
		int effectiveHideWithin = Math.max(0, hideWithin);
		return distanceBlocks >= effectiveHideWithin && distanceBlocks <= maxRenderDistance;
	}

	/**
	 * Label colour for a banner colour: the banner colour itself, or white when it is too dark to read over
	 * the translucent black name tag background.
	 */
	public static int readableTextColor(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		double luminance = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0;
		return luminance < 0.35 ? 0xFFFFFF : rgb & 0xFFFFFF;
	}

	/** Packs an RGB colour with an alpha (0-255) into ARGB. */
	public static int withAlpha(int rgb, int alpha) {
		return (Math.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
	}

	public static int decorationByteToWorldCoord(int centerCoord, int scale, byte decorationCoord) {
		int step = blocksPerPixel(scale);
		double pixelOffset = decorationCoord / 2.0;
		return (int) Math.floor(centerCoord + pixelOffset * step);
	}
}
