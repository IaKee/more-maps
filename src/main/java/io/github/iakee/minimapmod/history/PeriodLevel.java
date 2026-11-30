package io.github.iakee.minimapmod.history;

/**
 * Granularity of a stored delta period. Weeks are 7 game days and months are 4 weeks (28 game days), so
 * every period boundary nests cleanly inside the coarser one.
 */
public enum PeriodLevel {
	DAY(1),
	WEEK(7),
	MONTH(28);

	private final int days;

	PeriodLevel(int days) {
		this.days = days;
	}

	public int days() {
		return days;
	}

	public long startOf(long day) {
		return Math.floorDiv(day, (long) days) * days;
	}

	public long endOf(long day) {
		return startOf(day) + days - 1;
	}

	public static PeriodLevel byId(int id) {
		PeriodLevel[] values = values();
		if (id < 0 || id >= values.length) {
			throw new IllegalArgumentException("Unknown period level " + id);
		}
		return values[id];
	}
}
