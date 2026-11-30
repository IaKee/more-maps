package io.github.iakee.minimapmod.hud;

import java.util.Objects;

public record HudMapCandidate(
	int slotIndex,
	int mapId,
	String dimension,
	int centerX,
	int centerZ,
	int scale,
	boolean historical,
	long historicalDay,
	boolean drawing
) {
	public static final int MAP_PIXEL_SIZE = 128;
	public static final int MAP_HALF_PIXEL_SIZE = MAP_PIXEL_SIZE / 2;

	public HudMapCandidate {
		Objects.requireNonNull(dimension, "dimension");
	}

	public HudMapCandidate(
		int slotIndex,
		int mapId,
		String dimension,
		int centerX,
		int centerZ,
		int scale,
		boolean historical
	) {
		this(slotIndex, mapId, dimension, centerX, centerZ, scale, historical, historical ? 0L : -1L, false);
	}

	public int blocksPerPixel() {
		int clampedScale = Math.clamp(this.scale, 0, 16);
		return 1 << clampedScale;
	}

	public int halfSizeBlocks() {
		return MAP_HALF_PIXEL_SIZE * this.blocksPerPixel();
	}

	public int sizeBlocks() {
		return MAP_PIXEL_SIZE * this.blocksPerPixel();
	}

	public int minBlockX() {
		return this.centerX - this.halfSizeBlocks();
	}

	public int maxBlockX() {
		return this.centerX + this.halfSizeBlocks();
	}

	public int minBlockZ() {
		return this.centerZ - this.halfSizeBlocks();
	}

	public int maxBlockZ() {
		return this.centerZ + this.halfSizeBlocks();
	}

	public boolean covers(double playerX, double playerZ) {
		return playerX >= this.minBlockX()
			&& playerX < this.maxBlockX()
			&& playerZ >= this.minBlockZ()
			&& playerZ < this.maxBlockZ();
	}

	public double distanceToBorder(double playerX, double playerZ) {
		if (this.covers(playerX, playerZ)) {
			return 0.0;
		}
		double clampedX = Math.clamp(playerX, this.minBlockX(), this.maxBlockX());
		double clampedZ = Math.clamp(playerZ, this.minBlockZ(), this.maxBlockZ());
		return Math.hypot(clampedX - playerX, clampedZ - playerZ);
	}

	public double distanceToCenter(double playerX, double playerZ) {
		return Math.hypot(this.centerX - playerX, this.centerZ - playerZ);
	}

	public double toMapPixelX(double worldX) {
		return MAP_HALF_PIXEL_SIZE + (worldX - this.centerX) / (double) this.blocksPerPixel();
	}

	public double toMapPixelZ(double worldZ) {
		return MAP_HALF_PIXEL_SIZE + (worldZ - this.centerZ) / (double) this.blocksPerPixel();
	}
}
