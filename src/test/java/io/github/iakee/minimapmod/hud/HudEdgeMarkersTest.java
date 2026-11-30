package io.github.iakee.minimapmod.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class HudEdgeMarkersTest {
	@Test
	void visibleMarkersAreNotPinned() {
		assertNull(HudEdgeMarkers.edge(10, -20, 64, false, 2, 5));
		assertNull(HudEdgeMarkers.edge(30, 30, 64, true, 3, 6));
	}

	@Test
	void squareMinimapPinsToTheNearestBorder() {
		HudEdgeMarkers.Edge edge = HudEdgeMarkers.edge(200, 50, 64, false, 2, 5);
		assertNotNull(edge);
		assertEquals(59.0F, edge.x(), 1e-4);
		assertEquals(14.75F, edge.y(), 1e-4);
		assertEquals(Math.atan2(50, 200), edge.angle(), 1e-4);
	}

	@Test
	void circularMinimapPinsOnTheCircle() {
		HudEdgeMarkers.Edge edge = HudEdgeMarkers.edge(0, -300, 64, true, 3, 6);
		assertNotNull(edge);
		assertEquals(0.0F, edge.x(), 1e-4);
		assertEquals(-58.0F, edge.y(), 1e-4);
		assertEquals(-Math.PI / 2, edge.angle(), 1e-4);
	}
}
