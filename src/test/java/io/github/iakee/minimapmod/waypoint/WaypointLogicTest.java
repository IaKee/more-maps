package io.github.iakee.minimapmod.waypoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WaypointLogicTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final String NETHER = "minecraft:the_nether";

	@Test
	void onlyPlainMapsReceiveBannerWaypoints() {
		assertTrue(WaypointLogic.canReceiveBannerWaypoint(true, false, false, false));
		assertFalse(WaypointLogic.canReceiveBannerWaypoint(false, false, false, false));
		assertFalse(WaypointLogic.canReceiveBannerWaypoint(true, true, false, false), "historical");
		assertFalse(WaypointLogic.canReceiveBannerWaypoint(true, false, true, false), "locked");
		assertFalse(WaypointLogic.canReceiveBannerWaypoint(true, false, false, true), "night");
	}

	@Test
	void historicalMapsNeverDisplayWaypoints() {
		assertTrue(WaypointLogic.canDisplayWaypointsFromMap(true, false));
		assertFalse(WaypointLogic.canDisplayWaypointsFromMap(true, true));
		assertFalse(WaypointLogic.canDisplayWaypointsFromMap(false, false));
	}

	@Test
	void blocksPerPixelFollowsScaleIncludingNewScales() {
		assertEquals(1, WaypointLogic.blocksPerPixel(0));
		assertEquals(16, WaypointLogic.blocksPerPixel(4));
		assertEquals(64, WaypointLogic.blocksPerPixel(6));
		assertEquals(1, WaypointLogic.blocksPerPixel(-3), "negative scale is clamped");
		assertEquals(64, WaypointLogic.halfSizeBlocks(0));
		assertEquals(1024, WaypointLogic.halfSizeBlocks(4));
	}

	@Test
	void coverageIsHalfOpenAroundCenterAndPerDimension() {
		// scale 0 map centred on (64, 64) covers x/z in [0, 128)
		assertTrue(WaypointLogic.coversBlock(OVERWORLD, 64, 64, 0, OVERWORLD, 0, 0));
		assertTrue(WaypointLogic.coversBlock(OVERWORLD, 64, 64, 0, OVERWORLD, 127, 127));
		assertFalse(WaypointLogic.coversBlock(OVERWORLD, 64, 64, 0, OVERWORLD, 128, 64));
		assertFalse(WaypointLogic.coversBlock(OVERWORLD, 64, 64, 0, OVERWORLD, -1, 64));
		assertFalse(WaypointLogic.coversBlock(OVERWORLD, 64, 64, 0, NETHER, 64, 64), "other dimension");
		assertFalse(WaypointLogic.coversBlock(null, 64, 64, 0, OVERWORLD, 64, 64));
		// scale 2 map (4 blocks/pixel) centred on 0 covers [-256, 256)
		assertTrue(WaypointLogic.coversBlock(OVERWORLD, 0, 0, 2, OVERWORLD, -256, 255));
		assertFalse(WaypointLogic.coversBlock(OVERWORLD, 0, 0, 2, OVERWORLD, 256, 0));
	}

	@Test
	void vanillaBannerBoundsMatchToggleBanner() {
		// vanilla: (pos + 0.5 - centre) / step must be within [-63, 63]
		assertTrue(WaypointLogic.isWithinVanillaBannerBounds(0, 0, 0, 62, -63));
		assertFalse(WaypointLogic.isWithinVanillaBannerBounds(0, 0, 0, 63, 0), "63.5 is outside");
		assertFalse(WaypointLogic.isWithinVanillaBannerBounds(0, 0, 0, 0, -64));
		assertTrue(WaypointLogic.isWithinVanillaBannerBounds(0, 0, 3, 503, 0));
		assertFalse(WaypointLogic.isWithinVanillaBannerBounds(0, 0, 3, 504, 0));
	}

	@Test
	void distanceIsMeasuredToBannerCenter() {
		assertEquals(0.0, WaypointLogic.distanceToWaypoint(10.5, 64.5, -3.5, 10, 64, -4), 1e-9);
		assertEquals(5.0, WaypointLogic.distanceToWaypoint(0.5, 0.5, 0.5, 3, 4, 0), 1e-9);
		assertEquals(100, WaypointLogic.displayDistanceBlocks(0.5, 0.5, 0.5, 100, 0, 0));
	}

	@Test
	void renderWindowRespectsConfig() {
		assertTrue(WaypointLogic.shouldRenderInWorld(100, 1024, 4));
		assertTrue(WaypointLogic.shouldRenderInWorld(4, 1024, 4), "hideWithin is exclusive below");
		assertFalse(WaypointLogic.shouldRenderInWorld(3.9, 1024, 4));
		assertTrue(WaypointLogic.shouldRenderInWorld(1024, 1024, 4));
		assertFalse(WaypointLogic.shouldRenderInWorld(1024.1, 1024, 4));
		assertFalse(WaypointLogic.shouldRenderInWorld(10, 0, 4), "maxRenderDistance 0 disables");
		assertTrue(WaypointLogic.shouldRenderInWorld(0, 1024, -5), "negative hideWithin treated as 0");
		assertFalse(WaypointLogic.shouldRenderInWorld(Double.NaN, 1024, 4));
	}

	@Test
	void decorationCoordinatesConvertBackToWorld() {
		// decoration byte = 2 * (pos - centre) / step
		assertEquals(63, WaypointLogic.decorationByteToWorldCoord(0, 0, (byte) 127));
		assertEquals(-64, WaypointLogic.decorationByteToWorldCoord(0, 0, (byte) -128));
		assertEquals(116, WaypointLogic.decorationByteToWorldCoord(100, 1, (byte) 16));
	}

	@Test
	void darkBannerColoursGetReadableLabel() {
		assertEquals(0xFFFFFF, WaypointLogic.readableTextColor(0x1D1D21), "black banner");
		assertEquals(0xF9FFFE, WaypointLogic.readableTextColor(0xF9FFFE), "white banner");
		assertEquals(0xFED83D, WaypointLogic.readableTextColor(0xFFFED83D), "alpha is stripped");
		assertEquals(0x80FF0000, WaypointLogic.withAlpha(0xFF0000, 0x80));
		assertEquals(0xFF00FF00, WaypointLogic.withAlpha(0x1200FF00, 999));
	}
}
