package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RegionHistoryTest {
	private static final int CELL_A = HistoryGeometry.cellKey(0, 0, 0);
	private static final int CELL_B = HistoryGeometry.cellKey(0, 1, 0);

	@Test
	void storesEndOfDayDeltasAndResolvesStateAtRequestedDay() {
		RegionHistory history = new RegionHistory();

		assertTrue(history.record(2, CELL_A, (byte) 4, CompactionState.NONE));
		assertTrue(history.record(2, CELL_A, (byte) 7, CompactionState.NONE));
		assertTrue(history.record(5, CELL_B, (byte) 9, CompactionState.NONE));
		assertFalse(history.record(6, CELL_B, (byte) 9, CompactionState.NONE));

		assertEquals(0, history.resolve(1).size());
		assertEquals(7, history.resolve(2).get(CELL_A));
		assertEquals(0, history.resolve(2).get(CELL_B));
		assertEquals(7, history.resolve(5).get(CELL_A));
		assertEquals(9, history.resolve(5).get(CELL_B));
		assertEquals(2, history.periods().size());
		assertEquals(2, history.firstDay());
		assertEquals(5, history.lastDay());
	}

	@Test
	void compactionKeepsEndOfPeriodStateAndMarksOldQueriesApproximate() {
		RegionHistory history = new RegionHistory();
		history.record(0, CELL_A, (byte) 1, CompactionState.NONE);
		history.record(3, CELL_A, (byte) 2, CompactionState.NONE);
		history.record(6, CELL_B, (byte) 3, CompactionState.NONE);
		history.record(8, CELL_A, (byte) 4, CompactionState.NONE);

		CompactionState oneWeek = new CompactionState(7, Long.MIN_VALUE);
		assertTrue(history.compact(oneWeek));
		assertEquals(2, history.periods().size());
		assertEquals(PeriodLevel.WEEK, history.periods().get(0).level());
		assertEquals(0, history.periods().get(0).start());
		assertEquals(6, history.periods().get(0).end());
		assertEquals(2, history.resolve(6).get(CELL_A));
		assertEquals(3, history.resolve(6).get(CELL_B));
		assertEquals(4, history.resolve(8).get(CELL_A));

		CompactionState.QueryDay query = oneWeek.query(2);
		assertTrue(query.approximate());
		assertEquals(6, query.effectiveDay());
		assertEquals(PeriodLevel.WEEK, query.level());
		assertEquals(8, history.lastDay());
	}
}
