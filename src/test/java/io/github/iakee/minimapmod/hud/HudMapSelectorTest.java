package io.github.iakee.minimapmod.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HudMapSelectorTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";

	@Test
	void emptyInventoryReturnsNoMap() {
		Optional<HudMapSelection> selection = HudMapSelector.select(List.of(), OVERWORLD, 0.0, 0.0);
		assertTrue(selection.isEmpty());
	}

	@Test
	void mapsFromDifferentDimensionAreIgnored() {
		HudMapCandidate netherMap = new HudMapCandidate(0, 1, NETHER, 0, 0, 0, false);

		Optional<HudMapSelection> selection = HudMapSelector.select(List.of(netherMap), OVERWORLD, 0.0, 0.0);

		assertTrue(selection.isEmpty());
	}

	@Test
	void prefersCoveringMapWithHighestDetailSmallestScale() {
		HudMapCandidate coarseFirstSlot = new HudMapCandidate(0, 10, OVERWORLD, 0, 0, 2, false);
		HudMapCandidate detailedLaterSlot = new HudMapCandidate(15, 20, OVERWORLD, 0, 0, 0, false);
		HudMapCandidate mediumOffhand = new HudMapCandidate(36, 30, OVERWORLD, 0, 0, 1, false);

		HudMapSelection selection = HudMapSelector.select(
			List.of(coarseFirstSlot, detailedLaterSlot, mediumOffhand),
			OVERWORLD,
			10.0,
			-10.0
		).orElseThrow();

		assertTrue(selection.coversPlayer());
		assertEquals(20, selection.candidate().mapId());
		assertEquals(0, selection.distanceBlocks());
	}

	@Test
	void breaksScaleTiesByFirstInventorySlotAcrossHotbarMainAndOffhand() {
		HudMapCandidate mainInventorySlot = new HudMapCandidate(12, 100, OVERWORLD, 0, 0, 1, false);
		HudMapCandidate hotbarSlot = new HudMapCandidate(3, 200, OVERWORLD, 0, 0, 1, false);
		HudMapCandidate offhandSlot = new HudMapCandidate(36, 300, OVERWORLD, 0, 0, 1, false);

		HudMapSelection selection = HudMapSelector.select(
			List.of(mainInventorySlot, hotbarSlot, offhandSlot),
			OVERWORLD,
			0.0,
			0.0
		).orElseThrow();

		assertTrue(selection.coversPlayer());
		assertEquals(200, selection.candidate().mapId());
		assertEquals(3, selection.candidate().slotIndex());
	}

	@Test
	void historicalMapIsOnlySelectedWhenNoNormalMapCoversPosition() {
		HudMapCandidate detailedHistorical = new HudMapCandidate(0, 1, OVERWORLD, 0, 0, 0, true, 5L, false);
		HudMapCandidate coarseNormal = new HudMapCandidate(8, 2, OVERWORLD, 0, 0, 3, false, -1L, false);

		HudMapSelection withNormalCovering = HudMapSelector.select(
			List.of(detailedHistorical, coarseNormal),
			OVERWORLD,
			0.0,
			0.0
		).orElseThrow();

		assertTrue(withNormalCovering.coversPlayer());
		assertEquals(2, withNormalCovering.candidate().mapId());
		assertFalse(withNormalCovering.candidate().historical());

		HudMapCandidate farNormal = new HudMapCandidate(8, 3, OVERWORLD, 5000, 5000, 0, false, -1L, false);
		HudMapSelection onlyHistoricalCovering = HudMapSelector.select(
			List.of(detailedHistorical, farNormal),
			OVERWORLD,
			0.0,
			0.0
		).orElseThrow();

		assertTrue(onlyHistoricalCovering.coversPlayer());
		assertEquals(1, onlyHistoricalCovering.candidate().mapId());
		assertTrue(onlyHistoricalCovering.candidate().historical());
		assertEquals(5L, onlyHistoricalCovering.candidate().historicalDay());
	}

	@Test
	void selectsNearestMapOfSameDimensionWithDirectionAndDistanceWhenOutOfBounds() {
		HudMapCandidate farEast = new HudMapCandidate(0, 11, OVERWORLD, 500, 0, 0, false);
		HudMapCandidate nearNorth = new HudMapCandidate(4, 22, OVERWORLD, 0, -200, 0, false);
		HudMapCandidate netherHere = new HudMapCandidate(1, 33, NETHER, 0, 0, 0, false);

		HudMapSelection selection = HudMapSelector.select(
			List.of(farEast, nearNorth, netherHere),
			OVERWORLD,
			0.0,
			0.0
		).orElseThrow();

		assertFalse(selection.coversPlayer());
		assertEquals(22, selection.candidate().mapId());
		// Scale 0 map centered at (0, -200) covers Z in [-264, -136); from Z=0 the border is 136 blocks North.
		assertEquals(136, selection.distanceBlocks());
		assertEquals(0.0, selection.angleFromNorthDegrees(), 1e-4);
		assertEquals(0.0F, selection.borderArrowAngleDegrees(-180.0F, false), 1e-4F);
		// Facing East (-90 deg) with rotating minimap: North is 90 deg to the left (-90 deg).
		assertEquals(-90.0F, selection.borderArrowAngleDegrees(-90.0F, true), 1e-4F);
	}

	@Test
	void zoomAndRotationHelpersFollowMinimapConventions() {
		assertEquals(1.5F, HudMapSelector.zoomIn(1.0F));
		assertEquals(4.0F, HudMapSelector.zoomIn(4.0F));
		assertEquals(1.0F, HudMapSelector.zoomOut(1.0F));

		assertEquals(0.0F, HudMapSelector.playerArrowAngleDegrees(-180.0F, false));
		assertEquals(90.0F, HudMapSelector.playerArrowAngleDegrees(-90.0F, false));
		assertEquals(0.0F, HudMapSelector.playerArrowAngleDegrees(-90.0F, true));
		assertEquals(-90.0F, HudMapSelector.mapRotationDegrees(-90.0F, true));
	}

	@Test
	void cornerPlacementHandlesAllFourCornersAndFallback() {
		assertEquals(HudCorner.TOP_RIGHT, HudCorner.fromConfig("invalid"));
		assertEquals(HudCorner.BOTTOM_LEFT, HudCorner.fromConfig("bottom_left"));
		assertEquals(8, HudCorner.TOP_LEFT.computeX(320, 128, 8));
		assertEquals(184, HudCorner.TOP_RIGHT.computeX(320, 128, 8));
		assertEquals(104, HudCorner.BOTTOM_RIGHT.computeY(240, 128, 8));
	}
}
