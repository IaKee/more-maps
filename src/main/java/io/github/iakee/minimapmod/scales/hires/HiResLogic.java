package io.github.iakee.minimapmod.scales.hires;

import java.util.Map;

/**
 * Pure rules of the high-resolution maps (D52, docs/design/high-res-maps.md): resolution per scale, the vanilla
 * 128x128 overview and one drawing pass over the world, inspired by the vanilla map drawing.
 */
public final class HiResLogic {
	public static final int VANILLA_SIZE = 128;
	public static final int MAX_RESOLUTION = 1024;
	/** Blocks around the player drawn per pass, as the vanilla map does at any scale. */
	public static final int DRAW_RADIUS_BLOCKS = 128;
	/** Samples per side inside one pixel; bigger pixels are sampled on a grid, not block by block. */
	public static final int MAX_SAMPLES_PER_SIDE = 4;

	private static final int BRIGHTNESS_LOW = 0;
	private static final int BRIGHTNESS_NORMAL = 1;
	private static final int BRIGHTNESS_HIGH = 2;

	private HiResLogic() {
	}

	/**
	 * Side in pixels of a map of {@code scale}: 128 for scales 0-4 or when disabled, else the entry of the scale or of
	 * the highest listed scale below it. Only 128, 256, 512 and 1024 are accepted.
	 */
	public static int resolutionFor(int scale, boolean enabled, Map<String, Integer> byScale) {
		if (!enabled || scale <= 4 || byScale == null || byScale.isEmpty()) {
			return VANILLA_SIZE;
		}
		int bestScale = Integer.MIN_VALUE;
		int resolution = VANILLA_SIZE;
		for (Map.Entry<String, Integer> entry : byScale.entrySet()) {
			int listed;
			try {
				listed = Integer.parseInt(entry.getKey());
			} catch (NumberFormatException exception) {
				continue;
			}
			if (listed <= scale && listed > bestScale && entry.getValue() != null) {
				bestScale = listed;
				resolution = entry.getValue();
			}
		}
		return isValidResolution(resolution) ? resolution : VANILLA_SIZE;
	}

	public static boolean isValidResolution(int resolution) {
		return resolution == 128 || resolution == 256 || resolution == 512 || resolution == 1024;
	}

	/**
	 * Overview pixel of the k x k block ({@code bx}, {@code bz}): the pixel at the fixed position (k/2, k/2) of the
	 * block, or the first non-zero pixel of the block if that one is blank.
	 */
	public static byte overviewPixel(byte[] hires, int resolution, int bx, int bz) {
		int k = resolution / VANILLA_SIZE;
		int baseX = bx * k;
		int baseZ = bz * k;
		byte center = hires[(baseX + k / 2) + (baseZ + k / 2) * resolution];
		if (center != 0) {
			return center;
		}
		for (int z = 0; z < k; z++) {
			for (int x = 0; x < k; x++) {
				byte value = hires[(baseX + x) + (baseZ + z) * resolution];
				if (value != 0) {
					return value;
				}
			}
		}
		return 0;
	}

	/** Whole overview of a high-resolution image. */
	public static byte[] overview(byte[] hires, int resolution) {
		byte[] result = new byte[VANILLA_SIZE * VANILLA_SIZE];
		for (int bz = 0; bz < VANILLA_SIZE; bz++) {
			for (int bx = 0; bx < VANILLA_SIZE; bx++) {
				result[bx + bz * VANILLA_SIZE] = overviewPixel(hires, resolution, bx, bz);
			}
		}
		return result;
	}

	/** One world column as seen from above. {@code colorId} 0 = nothing to draw (unloaded or void). */
	public record ColumnSample(int colorId, int height, int waterDepth, boolean water) {
	}

	@FunctionalInterface
	public interface ColumnSampler {
		/** Sample of the column at block ({@code x}, {@code z}), or {@code null} if its chunk is not loaded. */
		ColumnSample sample(int x, int z);
	}

	/** Receives each pixel whose color changed: index in the high-resolution array and old color. */
	@FunctionalInterface
	public interface ChangeListener {
		void changed(int index, byte oldColor);
	}

	/**
	 * Draws the pixels around the player into {@code hires}. Only the columns with {@code (px & 15) == (step & 15)}
	 * are drawn in one pass, like the vanilla interleaving.
	 */
	public static void drawPass(byte[] hires, int resolution, int scale, int centerX, int centerZ, double playerX,
		double playerZ, int step, ColumnSampler sampler, ChangeListener listener) {
		int mapBlocks = VANILLA_SIZE << scale;
		int blocksPerPixel = Math.max(1, mapBlocks / resolution);
		int minBlockX = centerX - mapBlocks / 2;
		int minBlockZ = centerZ - mapBlocks / 2;
		int playerPx = Math.floorDiv((int) Math.floor(playerX) - minBlockX, blocksPerPixel);
		int playerPz = Math.floorDiv((int) Math.floor(playerZ) - minBlockZ, blocksPerPixel);
		int radius = Math.max(2, DRAW_RADIUS_BLOCKS / blocksPerPixel);
		int samplesPerSide = Math.min(blocksPerPixel, MAX_SAMPLES_PER_SIDE);
		int sampleStride = Math.max(1, blocksPerPixel / samplesPerSide);
		int[] counts = new int[256];

		for (int px = playerPx - radius + 1; px < playerPx + radius; px++) {
			if ((px & 15) != (step & 15) || px < 0 || px >= resolution) {
				continue;
			}
			double previousHeight = Double.NaN;
			for (int pz = playerPz - radius - 1; pz < playerPz + radius; pz++) {
				if (pz < -1 || pz >= resolution) {
					continue;
				}
				int areaX = minBlockX + px * blocksPerPixel;
				int areaZ = minBlockZ + pz * blocksPerPixel;
				java.util.Arrays.fill(counts, 0);
				double height = 0.0;
				int waterDepth = 0;
				int samples = 0;
				int water = 0;
				for (int sx = 0; sx < samplesPerSide; sx++) {
					for (int sz = 0; sz < samplesPerSide; sz++) {
						ColumnSample sample = sampler.sample(areaX + sx * sampleStride, areaZ + sz * sampleStride);
						if (sample == null) {
							continue;
						}
						samples++;
						height += sample.height();
						waterDepth += sample.waterDepth();
						if (sample.water()) {
							water++;
						}
						counts[sample.colorId() & 0xFF]++;
					}
				}
				if (samples == 0) {
					previousHeight = Double.NaN;
					continue;
				}
				height /= samples;
				int colorId = 0;
				int best = 0;
				for (int id = 1; id < counts.length; id++) {
					if (counts[id] > best) {
						best = counts[id];
						colorId = id;
					}
				}
				int brightness;
				int parity = (px + pz) & 1;
				if (water * 2 > samples) {
					double diff = (double) waterDepth / samples * 0.1 + parity * 0.2;
					brightness = diff < 0.5 ? BRIGHTNESS_HIGH : diff > 0.9 ? BRIGHTNESS_LOW : BRIGHTNESS_NORMAL;
				} else {
					double reference = Double.isNaN(previousHeight) ? height : previousHeight;
					double diff = (height - reference) * 4.0 / (blocksPerPixel + 4) + (parity - 0.5) * 0.4;
					brightness = diff > 0.6 ? BRIGHTNESS_HIGH : diff < -0.6 ? BRIGHTNESS_LOW : BRIGHTNESS_NORMAL;
				}
				previousHeight = height;
				int distanceSq = (px - playerPx) * (px - playerPx) + (pz - playerPz) * (pz - playerPz);
				if (pz < 0 || colorId == 0 || distanceSq >= radius * radius) {
					continue;
				}
				byte packed = (byte) (colorId << 2 | brightness);
				int index = px + pz * resolution;
				byte old = hires[index];
				if (old != packed) {
					hires[index] = packed;
					listener.changed(index, old);
				}
			}
		}
	}
}
