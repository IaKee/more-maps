package io.github.iakee.minimapmod.death;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.iakee.minimapmod.api.ModComponents.DeathMarker;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class DeathPointIndexTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final UUID ANA = UUID.randomUUID();
	private static final UUID BRUNO = UUID.randomUUID();

	private static DeathMarker marker(UUID owner, int x, int z) {
		return new DeathMarker(UUID.randomUUID(), owner, "p", OVERWORLD, x, 64, z, 3);
	}

	private static DeathPoint point(DeathMarker marker, UUID... items) {
		return new DeathPoint(marker, List.of(items), -1L);
	}

	@Test
	void pointEndsOnlyWhenTheLastItemIsGone() {
		DeathPointIndex index = new DeathPointIndex();
		UUID sword = UUID.randomUUID();
		UUID map = UUID.randomUUID();
		DeathPoint point = point(marker(ANA, 10, 10), sword, map);
		index.add(point);

		assertNull(index.itemGone(sword, 4));
		assertTrue(point.isActive());
		assertNotNull(index.itemGone(map, 5));
		assertFalse(point.isActive());
		assertEquals(5, point.endedDay());
		assertNull(index.itemGone(UUID.randomUUID(), 5));
	}

	@Test
	void mergedItemInheritsTheDeath() {
		DeathPointIndex index = new DeathPointIndex();
		UUID dirt = UUID.randomUUID();
		UUID otherDirt = UUID.randomUUID();
		DeathPoint point = point(marker(ANA, 0, 0), dirt);
		index.add(point);

		assertTrue(index.transfer(dirt, otherDirt));
		assertNull(index.itemGone(dirt, 1));
		assertTrue(point.isActive());
		assertNotNull(index.itemGone(otherDirt, 1));
		assertFalse(index.transfer(UUID.randomUUID(), UUID.randomUUID()));
	}

	@Test
	void severalDeathsEndIndependently() {
		DeathPointIndex index = new DeathPointIndex();
		UUID first = UUID.randomUUID();
		UUID second = UUID.randomUUID();
		DeathPoint one = point(marker(ANA, 0, 0), first);
		DeathPoint two = point(marker(ANA, 5, 5), second);
		index.add(one);
		index.add(two);

		index.itemGone(first, 2);
		assertFalse(one.isActive());
		assertTrue(two.isActive());
		assertEquals(1, index.active().size());
	}

	@Test
	void drawingMapGetsActivePointsOfAnyPlayerAndLosesEndedOnes() {
		DeathPointIndex index = new DeathPointIndex();
		UUID anaItem = UUID.randomUUID();
		DeathMarker anaDeath = marker(ANA, 10, 10);
		DeathMarker brunoDeath = marker(BRUNO, -20, 30);
		DeathMarker farAway = marker(BRUNO, 5000, 0);
		index.add(point(anaDeath, anaItem));
		index.add(point(brunoDeath, UUID.randomUUID()));
		index.add(point(farAway, UUID.randomUUID()));
		DeathPointIndex.MapArea area = DeathPointIndex.MapArea.of(OVERWORLD, 0, 0, 0);

		List<DeathMarker> synced = index.syncDrawingMap(List.of(), area);
		assertEquals(List.of(anaDeath, brunoDeath), synced);

		index.itemGone(anaItem, 4);
		assertEquals(List.of(brunoDeath), index.syncDrawingMap(synced, area));
	}

	@Test
	void forgottenPointsDisappearFromDrawingMaps() {
		DeathPointIndex index = new DeathPointIndex();
		UUID item = UUID.randomUUID();
		DeathMarker death = marker(ANA, 0, 0);
		index.add(point(death, item));
		index.itemGone(item, 10);

		assertEquals(0, index.forgetEnded(12, 7));
		assertEquals(1, index.forgetEnded(17, 7));
		assertTrue(index.syncDrawingMap(List.of(death), DeathPointIndex.MapArea.of(OVERWORLD, 0, 0, 0)).isEmpty());
	}

	@Test
	void mapAreaChecksDimensionAndBounds() {
		DeathPointIndex.MapArea area = DeathPointIndex.MapArea.of(OVERWORLD, 64, 64, 1);
		assertTrue(area.contains(marker(ANA, -64, -64)));
		assertFalse(area.contains(marker(ANA, 192, 0)));
		assertFalse(area.contains(new DeathMarker(UUID.randomUUID(), ANA, "p", "minecraft:the_nether", 0, 64, 0, 1)));
	}
}
