package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SnapshotAssemblerTest {
	@Test
	void finerCellsOverrideCoarserDataAndAreReducedByMajority() {
		Map<SnapshotAssembler.RegionPos, CellColorMap> regions = new HashMap<>();
		CellColorMap region = region(regions, 0, 0);
		// A scale-1 cell covers output pixel (64,64), but scale-0 observations are preferred.
		region.put(HistoryGeometry.cellKey(1, 0, 0), (byte) 20);
		region.put(HistoryGeometry.cellKey(0, 0, 0), (byte) 7);
		region.put(HistoryGeometry.cellKey(0, 1, 0), (byte) 7);
		region.put(HistoryGeometry.cellKey(0, 0, 1), (byte) 9);

		byte[] colors = SnapshotAssembler.assemble(0, 0, 1,
			(x, z) -> regions.get(new SnapshotAssembler.RegionPos(x, z)));

		assertEquals(7, Byte.toUnsignedInt(colors[index(64, 64)]));
		assertEquals(1, SnapshotAssembler.countPainted(colors));
	}

	@Test
	void aCoarserCellFillsEveryCoveredOutputPixelWhenNoDetailedDataExists() {
		Map<SnapshotAssembler.RegionPos, CellColorMap> regions = new HashMap<>();
		region(regions, 0, 0).put(HistoryGeometry.cellKey(1, 0, 0), (byte) 13);

		byte[] colors = SnapshotAssembler.assemble(0, 0, 0,
			(x, z) -> regions.get(new SnapshotAssembler.RegionPos(x, z)));

		assertEquals(13, Byte.toUnsignedInt(colors[index(64, 64)]));
		assertEquals(13, Byte.toUnsignedInt(colors[index(65, 64)]));
		assertEquals(13, Byte.toUnsignedInt(colors[index(64, 65)]));
		assertEquals(13, Byte.toUnsignedInt(colors[index(65, 65)]));
		assertEquals(4, SnapshotAssembler.countPainted(colors));
	}

	private static CellColorMap region(Map<SnapshotAssembler.RegionPos, CellColorMap> regions, int x, int z) {
		CellColorMap value = new CellColorMap();
		regions.put(new SnapshotAssembler.RegionPos(x, z), value);
		return value;
	}

	private static int index(int x, int z) {
		return x + z * HistoryGeometry.MAP_SIZE;
	}
}
