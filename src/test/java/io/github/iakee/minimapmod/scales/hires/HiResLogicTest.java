package io.github.iakee.minimapmod.scales.hires;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HiResLogicTest {
	private static final Map<String, Integer> DEFAULTS = Map.of("5", 256, "6", 512, "7", 512);

	@Test
	void resolutionPerScale() {
		assertEquals(128, HiResLogic.resolutionFor(4, true, DEFAULTS));
		assertEquals(256, HiResLogic.resolutionFor(5, true, DEFAULTS));
		assertEquals(512, HiResLogic.resolutionFor(6, true, DEFAULTS));
		assertEquals(512, HiResLogic.resolutionFor(9, true, DEFAULTS));
		assertEquals(128, HiResLogic.resolutionFor(6, false, DEFAULTS));
		assertEquals(128, HiResLogic.resolutionFor(5, true, Map.of("5", 300)));
	}

	@Test
	void overviewUsesTheBlockCenterOrTheFirstColoredPixel() {
		int resolution = 256;
		byte[] hires = new byte[resolution * resolution];
		hires[1 + 1 * resolution] = 20;
		hires[0] = 9;
		hires[3 + 0 * resolution] = 11;
		assertEquals(20, HiResLogic.overviewPixel(hires, resolution, 0, 0));
		hires[1 + 1 * resolution] = 0;
		assertEquals(9, HiResLogic.overviewPixel(hires, resolution, 0, 0));
		assertEquals(11, HiResLogic.overviewPixel(hires, resolution, 1, 0));
		assertEquals(0, HiResLogic.overview(hires, resolution)[5]);
	}

	@Test
	void drawPassPaintsOnlyLoadedColumnsNearThePlayerAndReportsChanges() {
		int resolution = 256;
		byte[] hires = new byte[resolution * resolution];
		List<Integer> changed = new ArrayList<>();
		// Scale 5 map centered on 0,0: 4096 blocks, 16 blocks per pixel; the player is at the center.
		HiResLogic.drawPass(hires, resolution, 5, 0, 0, 8.0, 8.0, 128, (x, z) ->
			x < 0 ? null : new HiResLogic.ColumnSample(7, 64, 0, false), (index, old) -> changed.add(index));

		assertTrue(changed.size() > 0);
		for (int index : changed) {
			int px = index % resolution;
			int pz = index / resolution;
			assertEquals(128 & 15, px & 15);
			assertTrue(px >= 128, "only x >= 0 is loaded");
			assertTrue(Math.abs(pz - 128) < 8);
			assertEquals(7, (hires[index] & 0xFF) >> 2);
		}
		List<Integer> again = new ArrayList<>();
		HiResLogic.drawPass(hires, resolution, 5, 0, 0, 8.0, 8.0, 128,
			(x, z) -> new HiResLogic.ColumnSample(7, 64, 0, false), (index, old) -> again.add(index));
		assertTrue(again.stream().allMatch(index -> index % resolution < 128),
			"redrawing the same terrain changes nothing where it was already drawn");
	}

	@Test
	void patchBlocksRoundTrip() {
		int resolution = 512;
		byte[] colors = new byte[resolution * resolution];
		for (int i = 0; i < colors.length; i++) {
			colors[i] = (byte) (i * 31);
		}
		byte[] block = HiResPatchPayload.extract(colors, resolution, 15, 3);
		byte[] copy = new byte[colors.length];
		HiResPatchPayload.apply(copy, resolution, 15, 3, block);
		for (int z = 0; z < 32; z++) {
			for (int x = 0; x < 32; x++) {
				int index = 15 * 32 + x + (3 * 32 + z) * resolution;
				assertEquals(colors[index], copy[index]);
			}
		}
		HiResPatchPayload.apply(copy, resolution, 16, 0, block);
		assertArrayEquals(block, HiResPatchPayload.extract(copy, resolution, 15, 3));
	}
}
