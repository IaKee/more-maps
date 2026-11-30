package io.github.iakee.minimapmod.history;

/**
 * Global compaction watermarks shared by every region file.
 *
 * <p>Days {@code < monthBefore} are stored as 28-day months, days {@code < weekBefore} as 7-day weeks and the
 * rest as single days. {@link Long#MIN_VALUE} means "nothing compacted at this level". Because the watermarks are
 * global and aligned to period boundaries, every region agrees on which period a day belongs to.
 */
public record CompactionState(long weekBefore, long monthBefore) {
	public static final CompactionState NONE = new CompactionState(Long.MIN_VALUE, Long.MIN_VALUE);

	public CompactionState {
		if (weekBefore != Long.MIN_VALUE && Math.floorMod(weekBefore, PeriodLevel.WEEK.days()) != 0) {
			throw new IllegalArgumentException("weekBefore not aligned to a week: " + weekBefore);
		}
		if (monthBefore != Long.MIN_VALUE && Math.floorMod(monthBefore, PeriodLevel.MONTH.days()) != 0) {
			throw new IllegalArgumentException("monthBefore not aligned to a month: " + monthBefore);
		}
		if (monthBefore > weekBefore) {
			throw new IllegalArgumentException("monthBefore " + monthBefore + " > weekBefore " + weekBefore);
		}
	}

	public PeriodLevel levelFor(long day) {
		if (day < monthBefore) {
			return PeriodLevel.MONTH;
		}
		if (day < weekBefore) {
			return PeriodLevel.WEEK;
		}
		return PeriodLevel.DAY;
	}

	public long periodStart(long day) {
		return levelFor(day).startOf(day);
	}

	public long periodEnd(long day) {
		return levelFor(day).endOf(day);
	}

	/** Maps a requested day to the day whose end-of-day state can actually be answered. */
	public QueryDay query(long day) {
		PeriodLevel level = levelFor(day);
		long effective = level.endOf(day);
		return new QueryDay(day, effective, level, effective != day);
	}

	public record QueryDay(long requestedDay, long effectiveDay, PeriodLevel level, boolean approximate) {
	}
}
