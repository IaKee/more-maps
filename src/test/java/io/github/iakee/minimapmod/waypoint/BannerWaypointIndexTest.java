package io.github.iakee.minimapmod.waypoint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BannerWaypointIndexTest {
	private static final BannerPosKey A = new BannerPosKey("minecraft:overworld", 10, 64, -20);
	private static final BannerPosKey B = new BannerPosKey("minecraft:overworld", 11, 64, -20);
	private static final BannerPosKey A_NETHER = new BannerPosKey("minecraft:the_nether", 10, 64, -20);

	@Test
	void addIsIdempotentAndTracksBothDirections() {
		BannerWaypointIndex index = new BannerWaypointIndex();

		assertTrue(index.add(A, 1));
		assertFalse(index.add(A, 1), "second add is a no-op");
		assertTrue(index.add(A, 2));
		assertTrue(index.add(B, 1));

		assertEquals(Set.of(1, 2), index.getMapsForBanner(A));
		assertEquals(Set.of(A, B), index.getBannersForMap(1));
		assertEquals(Set.of(A), index.getBannersForMap(2));
		assertEquals(2, index.size());
	}

	@Test
	void sameCoordinatesInAnotherDimensionAreDistinct() {
		BannerWaypointIndex index = new BannerWaypointIndex();
		index.add(A, 1);
		index.add(A_NETHER, 7);

		assertEquals(Set.of(1), index.removeBanner(A));
		assertEquals(Set.of(7), index.getMapsForBanner(A_NETHER));
	}

	@Test
	void removeBannerReturnsEveryMapAndCleansReverseIndex() {
		BannerWaypointIndex index = new BannerWaypointIndex();
		index.add(A, 1);
		index.add(A, 2);
		index.add(A, 3);
		index.add(B, 2);

		Set<Integer> removed = index.removeBanner(A);

		assertEquals(Set.of(1, 2, 3), removed);
		assertTrue(index.getMapsForBanner(A).isEmpty());
		assertTrue(index.getBannersForMap(1).isEmpty());
		assertEquals(Set.of(B), index.getBannersForMap(2));
		assertTrue(index.removeBanner(A).isEmpty(), "removing twice finds nothing");
	}

	@Test
	void removeSingleMapKeepsOthers() {
		BannerWaypointIndex index = new BannerWaypointIndex();
		index.add(A, 1);
		index.add(A, 2);

		assertTrue(index.remove(A, 1));
		assertFalse(index.remove(A, 1));
		assertEquals(Set.of(2), index.getMapsForBanner(A));
		assertTrue(index.remove(A, 2));
		assertTrue(index.isEmpty());
	}

	@Test
	void syncMapBannersReplacesTheMapsSet() {
		BannerWaypointIndex index = new BannerWaypointIndex();
		index.add(A, 1);
		index.add(B, 2);

		assertTrue(index.syncMapBanners(1, List.of(B)));
		assertEquals(Set.of(B), index.getBannersForMap(1));
		assertTrue(index.getMapsForBanner(A).isEmpty());
		assertEquals(Set.of(1, 2), index.getMapsForBanner(B));
		assertFalse(index.syncMapBanners(1, List.of(B)), "no change");
		assertTrue(index.syncMapBanners(1, null));
		assertTrue(index.getBannersForMap(1).isEmpty());
	}

	@Test
	void snapshotRoundTripsThroughFromEntries() {
		BannerWaypointIndex index = new BannerWaypointIndex();
		index.add(A, 1);
		index.add(A, 2);
		index.add(A_NETHER, 9);

		Map<BannerPosKey, Set<Integer>> snapshot = index.snapshot();
		BannerWaypointIndex restored = BannerWaypointIndex.fromEntries(snapshot);

		assertEquals(snapshot, restored.snapshot());
		assertEquals(Set.of(A), restored.getBannersForMap(2));
		assertTrue(BannerWaypointIndex.fromEntries(null).isEmpty());
	}

	@Test
	void vanillaBannerIdMatchesMapBannerFormat() {
		assertEquals("banner-10,64,-20", A.vanillaBannerId());
	}

	@Test
	void keysOrderByDimensionThenCoordinates() {
		assertTrue(A.compareTo(B) < 0);
		assertTrue(A.compareTo(A_NETHER) < 0);
		assertEquals(0, A.compareTo(new BannerPosKey("minecraft:overworld", 10, 64, -20)));
	}
}
