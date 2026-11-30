package io.github.iakee.minimapmod.history;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Builds the 128×128 colors of a map area from resolved region states.
 *
 * <p>Each output pixel uses the most detailed data available: the finest scale that has any cell inside the
 * pixel wins, and its color is the most common one among those cells (ties: lowest color byte). Only when no
 * cell of the map's scale or finer exists, the pixel takes the color of the finest coarser cell covering it.
 */
public final class SnapshotAssembler {
	private SnapshotAssembler() {
	}

	@FunctionalInterface
	public interface RegionLookup {
		/** Resolved state of a region, or {@code null} if the region has no history. */
		CellColorMap resolved(int regionX, int regionZ);
	}

	public record RegionPos(int x, int z) {
	}

	/** Regions intersecting the area of a map with the given center and scale. */
	public static List<RegionPos> regionsFor(int centerX, int centerZ, int scale) {
		int minX = HistoryGeometry.baseCell(centerX, scale) << scale;
		int minZ = HistoryGeometry.baseCell(centerZ, scale) << scale;
		int span = HistoryGeometry.MAP_SIZE << scale;
		int rx0 = HistoryGeometry.regionOfBlock(minX);
		int rx1 = HistoryGeometry.regionOfBlock(minX + span - 1);
		int rz0 = HistoryGeometry.regionOfBlock(minZ);
		int rz1 = HistoryGeometry.regionOfBlock(minZ + span - 1);
		List<RegionPos> result = new ArrayList<>((rx1 - rx0 + 1) * (rz1 - rz0 + 1));
		for (int rz = rz0; rz <= rz1; rz++) {
			for (int rx = rx0; rx <= rx1; rx++) {
				result.add(new RegionPos(rx, rz));
			}
		}
		return result;
	}

	public static byte[] assemble(int centerX, int centerZ, int scale, RegionLookup lookup) {
		if (!HistoryGeometry.isSupportedScale(scale)) {
			throw new IllegalArgumentException("Unsupported scale " + scale);
		}
		Accumulator accumulator = new Accumulator(scale, HistoryGeometry.baseCell(centerX, scale),
			HistoryGeometry.baseCell(centerZ, scale));
		for (RegionPos region : regionsFor(centerX, centerZ, scale)) {
			CellColorMap resolved = lookup.resolved(region.x(), region.z());
			if (resolved != null) {
				accumulator.regionX = region.x();
				accumulator.regionZ = region.z();
				resolved.forEach(accumulator);
			}
		}
		return accumulator.finish();
	}

	public static int countPainted(byte[] colors) {
		int count = 0;
		for (byte color : colors) {
			if (color != 0) {
				count++;
			}
		}
		return count;
	}

	private static final class Accumulator implements CellColorMap.Visitor {
		private static final int SIZE = HistoryGeometry.MAP_SIZE;

		private final int scale;
		private final int baseX;
		private final int baseZ;
		/** Per finer-or-equal scale: {@code pixel << 8 | color} votes. */
		private final LongBuffer[] votes;
		private final byte[] coarseColor = new byte[HistoryGeometry.MAP_PIXELS];
		private final byte[] coarseScale = new byte[HistoryGeometry.MAP_PIXELS];
		int regionX;
		int regionZ;

		Accumulator(int scale, int baseX, int baseZ) {
			this.scale = scale;
			this.baseX = baseX;
			this.baseZ = baseZ;
			this.votes = new LongBuffer[scale + 1];
			for (int s = 0; s <= scale; s++) {
				votes[s] = new LongBuffer();
			}
			Arrays.fill(coarseScale, Byte.MAX_VALUE);
		}

		@Override
		public void accept(int key, byte color) {
			if (color == 0) {
				return;
			}
			int cellScale = HistoryGeometry.keyScale(key);
			int cellX = HistoryGeometry.keyCellX(key, regionX);
			int cellZ = HistoryGeometry.keyCellZ(key, regionZ);
			if (cellScale <= scale) {
				int px = (cellX >> (scale - cellScale)) - baseX;
				int pz = (cellZ >> (scale - cellScale)) - baseZ;
				if (px >= 0 && px < SIZE && pz >= 0 && pz < SIZE) {
					votes[cellScale].add((long) (px + pz * SIZE) << 8 | (color & 0xFF));
				}
				return;
			}
			int factor = cellScale - scale;
			int side = 1 << factor;
			int px0 = (cellX << factor) - baseX;
			int pz0 = (cellZ << factor) - baseZ;
			int x0 = Math.max(0, px0);
			int x1 = Math.min(SIZE, px0 + side);
			int z0 = Math.max(0, pz0);
			int z1 = Math.min(SIZE, pz0 + side);
			for (int pz = z0; pz < z1; pz++) {
				for (int px = x0; px < x1; px++) {
					int pixel = px + pz * SIZE;
					if (cellScale < coarseScale[pixel]) {
						coarseScale[pixel] = (byte) cellScale;
						coarseColor[pixel] = color;
					}
				}
			}
		}

		byte[] finish() {
			byte[] colors = new byte[HistoryGeometry.MAP_PIXELS];
			boolean[] assigned = new boolean[HistoryGeometry.MAP_PIXELS];
			for (int s = 0; s <= scale; s++) {
				long[] sorted = votes[s].sorted();
				int i = 0;
				while (i < sorted.length) {
					int pixel = (int) (sorted[i] >>> 8);
					int bestColor = 0;
					int bestCount = 0;
					while (i < sorted.length && (int) (sorted[i] >>> 8) == pixel) {
						long value = sorted[i];
						int count = 0;
						while (i < sorted.length && sorted[i] == value) {
							count++;
							i++;
						}
						if (count > bestCount) {
							bestCount = count;
							bestColor = (int) (value & 0xFF);
						}
					}
					if (!assigned[pixel]) {
						assigned[pixel] = true;
						colors[pixel] = (byte) bestColor;
					}
				}
			}
			for (int pixel = 0; pixel < colors.length; pixel++) {
				if (!assigned[pixel] && coarseScale[pixel] != Byte.MAX_VALUE) {
					colors[pixel] = coarseColor[pixel];
				}
			}
			return colors;
		}
	}

	private static final class LongBuffer {
		private long[] values = new long[64];
		private int size;

		void add(long value) {
			if (size == values.length) {
				values = Arrays.copyOf(values, size << 1);
			}
			values[size++] = value;
		}

		long[] sorted() {
			long[] result = Arrays.copyOf(values, size);
			Arrays.sort(result);
			return result;
		}
	}
}
