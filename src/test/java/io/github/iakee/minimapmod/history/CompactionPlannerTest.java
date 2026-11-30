package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class CompactionPlannerTest {
	@Test
	void advancesDaysToWeeksThenWeeksToMonthsWithoutTouchingCurrentWeek() {
		CompactionPlanner.Step firstWeek = CompactionPlanner.nextStep(CompactionState.NONE, 2, 35);
		assertEquals(PeriodLevel.WEEK, firstWeek.level());
		assertEquals(0, firstWeek.fromDay());
		assertEquals(6, firstWeek.toDay());

		CompactionState state = firstWeek.result();
		state = CompactionPlanner.nextStep(state, 2, 35).result();
		state = CompactionPlanner.nextStep(state, 2, 35).result();
		state = CompactionPlanner.nextStep(state, 2, 35).result();
		CompactionPlanner.Step month = CompactionPlanner.nextStep(state, 2, 35);

		assertEquals(PeriodLevel.MONTH, month.level());
		assertEquals(0, month.fromDay());
		assertEquals(27, month.toDay());
		assertEquals(28, month.result().monthBefore());
	}

	@Test
	void hasNoWorkWhenOnlyTheCurrentWeekExists() {
		assertNull(CompactionPlanner.nextStep(CompactionState.NONE, 35, 35));
	}
}
