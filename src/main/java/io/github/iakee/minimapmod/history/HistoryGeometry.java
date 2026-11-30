package io.github.iakee.minimapmod.history;

/**
 * World geometry of the history store.
 *
 * <p>A map of scale {@code s} paints "cells" of {@code 2^s × 2^s} blocks, aligned to multiples of {@code 2^s} in
 * world block coordinates (vanilla {@code MapItem.update}: pixel {@code x} covers blocks starting at
 * {@code (centerX / 2^s + x - 64) * 2^s}). The history keeps every cell at the scale it was painted, grouped in
 * regions of {@code 512 × 512} blocks per dimension. Inside a region, a cell is a non-negative {@code int} key:
 * {@code scale << 18 | localZ << (9 - scale) | localX}.
 */
public final class HistoryGeometry {
	public static final int MAP_SIZE = 128;
	public static final int MAP_PIXELS = MAP_SIZE * MAP_SIZE;
	public static final int REGION_SHIFT = 9;
	public static final int REGION_BLOCKS = 1 << REGION_SHIFT;
	/** Highest scale whose cells still fit inside a region (one 512-block cell). */
	public static final int MAX_SCALE = REGION_SHIFT;
	private static final int SCALE_SHIFT = 2 * REGION_SHIFT;
	private static final int LOCAL_MASK = (1 << SCALE_SHIFT) - 1;

	private HistoryGeometry() {
	}

	public static boolean isSupportedScale(int scale) {
		return scale >= 0 && scale <= MAX_SCALE;
	}

	/** First cell (in cells of the map's own scale) covered by a map, mirroring vanilla's integer division. */
	public static int baseCell(int center, int scale) {
		return center / (1 << scale) - MAP_SIZE / 2;
	}

	public static int regionOfCell(int cell, int scale) {
		return cell >> (REGION_SHIFT - scale);
	}

	public static int regionOfBlock(int block) {
		return block >> REGION_SHIFT;
	}

	public static int cellKey(int scale, int cellX, int cellZ) {
		int shift = REGION_SHIFT - scale;
		int mask = (1 << shift) - 1;
		return scale << SCALE_SHIFT | (cellZ & mask) << shift | (cellX & mask);
	}

	public static int keyScale(int key) {
		return key >>> SCALE_SHIFT;
	}

	/** World cell X (at the key's scale) of a key stored in region {@code regionX}. */
	public static int keyCellX(int key, int regionX) {
		int shift = REGION_SHIFT - keyScale(key);
		return (regionX << shift) | (key & ((1 << shift) - 1));
	}

	/** World cell Z (at the key's scale) of a key stored in region {@code regionZ}. */
	public static int keyCellZ(int key, int regionZ) {
		int shift = REGION_SHIFT - keyScale(key);
		return (regionZ << shift) | ((key & LOCAL_MASK) >> shift);
	}
}
