package io.github.iakee.minimapmod.history;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides which old periods to merge next. Oldest data first: a full month of weeks becomes a month as soon as
 * it exists, otherwise the oldest complete week of days becomes a week. The week holding {@code currentDay} is
 * never compacted.
 */
public final class CompactionPlanner {
	private CompactionPlanner() {
	}

	/** Returns the next single step, or {@code null} if nothing else can be compacted. */
	public static Step nextStep(CompactionState state, long firstDay, long currentDay) {
		if (firstDay == Long.MAX_VALUE) {
			return null;
		}
		if (state.weekBefore() != Long.MIN_VALUE) {
			long from = state.monthBefore() == Long.MIN_VALUE
				? PeriodLevel.MONTH.startOf(firstDay)
				: state.monthBefore();
			long to = from + PeriodLevel.MONTH.days();
			if (to <= state.weekBefore()) {
				return new Step(PeriodLevel.MONTH, from, to - 1, new CompactionState(state.weekBefore(), to));
			}
		}
		long from = state.weekBefore() == Long.MIN_VALUE
			? PeriodLevel.WEEK.startOf(firstDay)
			: state.weekBefore();
		long to = from + PeriodLevel.WEEK.days();
		if (to <= PeriodLevel.WEEK.startOf(currentDay)) {
			return new Step(PeriodLevel.WEEK, from, to - 1, new CompactionState(to, state.monthBefore()));
		}
		return null;
	}

	/**
	 * Plans a batch with about a quarter of every step still possible (at least one), so that a huge backlog is
	 * not rewritten one week at a time while a small one is not over-compacted.
	 */
	public static List<Step> planBatch(CompactionState state, long firstDay, long currentDay) {
		List<Step> all = new ArrayList<>();
		CompactionState current = state;
		Step step;
		while ((step = nextStep(current, firstDay, currentDay)) != null) {
			all.add(step);
			current = step.result();
		}
		if (all.isEmpty()) {
			return all;
		}
		int take = Math.max(1, (all.size() + 3) / 4);
		return List.copyOf(all.subList(0, take));
	}

	public record Step(PeriodLevel level, long fromDay, long toDay, CompactionState result) {
	}
}
