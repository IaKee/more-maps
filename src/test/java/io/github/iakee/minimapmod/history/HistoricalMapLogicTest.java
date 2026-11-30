package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.iakee.minimapmod.history.HistoricalMapLogic.Request;
import io.github.iakee.minimapmod.history.HistoricalMapLogic.Result;
import java.util.List;
import org.junit.jupiter.api.Test;

class HistoricalMapLogicTest {
	private static final List<Long> ONLINE = List.of(3L, 12L, 15L);

	private static Request request(long day, int emptyMaps, int clocks, int inkSacs, int painted) {
		return new Request(day, ONLINE, true, true, emptyMaps, clocks, inkSacs, painted, 4096);
	}

	@Test
	void inkCostIsOneSacPerQuarterMapRoundedUpWithMinimumOne() {
		assertEquals(1, HistoricalMapLogic.inkCost(0, 4096));
		assertEquals(1, HistoricalMapLogic.inkCost(1, 4096));
		assertEquals(1, HistoricalMapLogic.inkCost(4096, 4096));
		assertEquals(2, HistoricalMapLogic.inkCost(4097, 4096));
		assertEquals(4, HistoricalMapLogic.inkCost(128 * 128, 4096));
		assertEquals(16384, HistoricalMapLogic.inkCost(16384, 1));
		assertEquals(1, HistoricalMapLogic.inkCost(500, 0), "invalid config never makes the map free or impossible");
	}

	@Test
	void listShowsOnlyOnlineDaysMostRecentFirst() {
		assertEquals(List.of(15L, 12L, 3L), HistoricalMapLogic.daysForList(List.of(3L, 15L, 12L, 15L)));
		assertEquals(List.of(), HistoricalMapLogic.daysForList(List.of()));
	}

	@Test
	void validatesDayTemplateItemsAndInkInOrder() {
		assertEquals(Result.OK, HistoricalMapLogic.validate(request(12, 1, 1, 1, 4096)));
		assertEquals(Result.OK, HistoricalMapLogic.validate(request(12, 1, 1, 1, 0)), "blank day still costs 1 sac");
		assertEquals(Result.DAY_NOT_ALLOWED, HistoricalMapLogic.validate(request(13, 1, 1, 9, 10)));
		assertEquals(Result.MISSING_TEMPLATE, HistoricalMapLogic.validate(
			new Request(12, ONLINE, false, false, 1, 1, 1, 10, 4096)));
		assertEquals(Result.MISSING_TEMPLATE, HistoricalMapLogic.validate(
			new Request(12, ONLINE, true, false, 1, 1, 1, 10, 4096)));
		assertEquals(Result.MISSING_EMPTY_MAP, HistoricalMapLogic.validate(request(12, 0, 1, 1, 10)));
		assertEquals(Result.MISSING_CLOCK, HistoricalMapLogic.validate(request(12, 1, 0, 1, 10)));
		assertEquals(Result.NOT_ENOUGH_INK, HistoricalMapLogic.validate(request(12, 1, 1, 1, 4097)));
		assertEquals(Result.OK, HistoricalMapLogic.validate(request(12, 1, 1, 2, 4097)));
	}

	@Test
	void everyResultHasATranslationKey() {
		assertEquals("minimapmod.history.error.not_enough_ink", Result.NOT_ENOUGH_INK.translationKey());
	}
}
