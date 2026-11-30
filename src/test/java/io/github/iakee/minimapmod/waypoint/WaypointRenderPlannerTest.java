package io.github.iakee.minimapmod.waypoint;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.iakee.minimapmod.waypoint.WaypointRenderPlanner.Candidate;
import io.github.iakee.minimapmod.waypoint.WaypointRenderPlanner.Planned;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WaypointRenderPlannerTest {
	private static final String OW = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";

	private static Candidate<String> at(String dim, int x, int z, String label) {
		return new Candidate<>(dim, x, 64, z, 0xFF0000, label);
	}

	private static List<Planned<String>> plan(List<Candidate<String>> candidates, int max, int hide) {
		// camera at the centre of block (0, 64, 0)
		return WaypointRenderPlanner.plan(candidates, OW, 0.5, 64.5, 0.5, max, hide, 64);
	}

	@Test
	void filtersOtherDimensionsAndDistanceWindow() {
		List<Planned<String>> result = plan(List.of(
			at(OW, 0, 2, "too close"),
			at(OW, 0, 10, "near"),
			at(OW, 0, 2000, "too far"),
			at(NETHER, 0, 10, "nether")
		), 1024, 4);

		assertEquals(1, result.size());
		assertEquals("near", result.get(0).label());
		assertEquals(10, result.get(0).displayDistance());
	}

	@Test
	void sameBannerFromSeveralMapsIsDrawnOnceKeepingTheName() {
		List<Planned<String>> result = plan(List.of(
			at(OW, 50, 0, null),
			at(OW, 50, 0, "Base"),
			at(OW, 50, 0, "Other copy")
		), 1024, 4);

		assertEquals(1, result.size());
		assertEquals("Base", result.get(0).label());
	}

	@Test
	void sortedFarthestFirstAndLimitedToNearest() {
		List<Candidate<String>> many = new ArrayList<>();
		for (int i = 1; i <= 100; i++) {
			many.add(at(OW, i * 10, 0, "w" + i));
		}
		List<Planned<String>> result = WaypointRenderPlanner.plan(many, OW, 0.5, 64.5, 0.5, 5000, 0, 3);

		assertEquals(List.of("w3", "w2", "w1"), result.stream().map(Planned::label).toList());
		assertTrue(result.get(0).distance() > result.get(2).distance());
	}

	@Test
	void emptyOrDisabledInputsGiveNothing() {
		assertTrue(plan(List.of(), 1024, 4).isEmpty());
		assertTrue(plan(List.of(at(OW, 0, 10, "x")), 0, 4).isEmpty());
		assertTrue(WaypointRenderPlanner.plan(List.of(at(OW, 0, 10, "x")), null, 0, 0, 0, 1024, 4, 64).isEmpty());
		assertTrue(WaypointRenderPlanner.plan(List.of(at(OW, 0, 10, "x")), OW, 0, 0, 0, 1024, 4, 0).isEmpty());
	}

	@Test
	void farWaypointsArePulledToClampDistance() {
		assertArrayEquals(new double[] {3, 0, 4, 1}, WaypointRenderPlanner.clampToCamera(3, 0, 4, 96), 1e-9);
		double[] clamped = WaypointRenderPlanner.clampToCamera(0, 0, 960, 96);
		assertArrayEquals(new double[] {0, 0, 96, 0.1}, clamped, 1e-9);
		assertArrayEquals(new double[] {0, 0, 0, 1}, WaypointRenderPlanner.clampToCamera(0, 0, 0, 96), 1e-9);
	}

	@Test
	void labelScaleKeepsConstantScreenSizeFarAway() {
		assertEquals(1.0F, WaypointRenderPlanner.labelScale(5, 10), 1e-6);
		assertEquals(1.0F, WaypointRenderPlanner.labelScale(10, 10), 1e-6);
		assertEquals(10.0F, WaypointRenderPlanner.labelScale(100, 10), 1e-6);
	}
}
