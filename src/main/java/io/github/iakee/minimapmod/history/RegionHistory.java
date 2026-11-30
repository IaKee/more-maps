package io.github.iakee.minimapmod.history;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pixel history of one region: a list of delta periods sorted by day, never overlapping. Each period holds the
 * cells whose color changed in it, with the color at the end of the period. The state at the end of a day is the
 * ordered application of every period that ended until then.
 *
 * <p>Not thread-safe: owned by the history IO thread.
 */
public final class RegionHistory {
	private static final int MAX_PERIODS = 1 << 20;
	private static final int MAX_CELLS_PER_PERIOD = 1 << 19;

	private final List<Period> periods = new ArrayList<>();
	/** State after every period, used to skip deltas that would not change anything. {@code null} = rebuild. */
	private CellColorMap latest = new CellColorMap();

	/**
	 * Records that {@code key} has {@code color} at the end of {@code day}. Color {@code 0} (never drawn) is
	 * ignored. Returns {@code true} if the history changed.
	 */
	public boolean record(long day, int key, byte color, CompactionState state) {
		if (color == 0) {
			return false;
		}
		Period last = periods.isEmpty() ? null : periods.get(periods.size() - 1);
		if (last == null || day > last.end) {
			if (latest().get(key) == color) {
				return false;
			}
			Period period = new Period(state.levelFor(day), state.periodStart(day), state.periodEnd(day));
			period.cells.put(key, color);
			periods.add(period);
			latest.put(key, color);
			return true;
		}
		if (day >= last.start) {
			if (latest().get(key) == color) {
				return false;
			}
			last.cells.put(key, color);
			latest.put(key, color);
			return true;
		}
		// The game day went backwards (/time set): write into the period of that day.
		int index = indexOfPeriodContaining(day);
		Period period;
		if (index >= 0) {
			period = periods.get(index);
		} else {
			period = new Period(state.levelFor(day), state.periodStart(day), state.periodEnd(day));
			periods.add(-index - 1, period);
		}
		period.cells.put(key, color);
		latest = null;
		return true;
	}

	/** State at the end of {@code effectiveDay}: for each cell, the color of the last period ending until then. */
	public CellColorMap resolve(long effectiveDay) {
		CellColorMap result = new CellColorMap();
		for (Period period : periods) {
			if (period.end > effectiveDay) {
				break;
			}
			result.putAll(period.cells);
		}
		return result;
	}

	/**
	 * Merges every period that the given watermarks place in a coarser period, keeping the state at the end of
	 * the merged period and dropping cells that end up unchanged. Returns {@code true} if anything changed.
	 */
	public boolean compact(CompactionState state) {
		List<Period> result = new ArrayList<>(periods.size());
		CellColorMap before = new CellColorMap();
		boolean changed = false;
		int i = 0;
		while (i < periods.size()) {
			Period first = periods.get(i);
			// Never split a period into a finer level (e.g. after the watermarks were lost).
			PeriodLevel target = state.levelFor(first.start);
			PeriodLevel level = target.compareTo(first.level) >= 0 ? target : first.level;
			long start = level.startOf(first.start);
			long end = level.endOf(first.start);
			int j = i + 1;
			while (j < periods.size() && periods.get(j).start <= end) {
				j++;
			}
			if (j == i + 1 && first.start == start && first.end == end) {
				result.add(first);
				before.putAll(first.cells);
			} else {
				CellColorMap merged = new CellColorMap();
				for (int k = i; k < j; k++) {
					merged.putAll(periods.get(k).cells);
				}
				Period period = new Period(level, start, end);
				merged.forEach((key, color) -> {
					if (!before.containsKey(key) || before.get(key) != color) {
						period.cells.put(key, color);
					}
				});
				if (!period.cells.isEmpty()) {
					result.add(period);
				}
				before.putAll(period.cells);
				changed = true;
			}
			i = j;
		}
		if (changed) {
			periods.clear();
			periods.addAll(result);
		}
		return changed;
	}

	public List<Period> periods() {
		return Collections.unmodifiableList(periods);
	}

	public boolean isEmpty() {
		return periods.isEmpty();
	}

	public long cellEntries() {
		long total = 0;
		for (Period period : periods) {
			total += period.cells.size();
		}
		return total;
	}

	public long firstDay() {
		return periods.isEmpty() ? Long.MAX_VALUE : periods.get(0).start;
	}

	/** Last day represented by any stored period, or {@link Long#MIN_VALUE} when this region is empty. */
	public long lastDay() {
		return periods.isEmpty() ? Long.MIN_VALUE : periods.get(periods.size() - 1).end;
	}

	/** Last day of the latest period stored at {@code level}, or {@link Long#MIN_VALUE} if there is none. */
	public long lastEnd(PeriodLevel level) {
		for (int i = periods.size() - 1; i >= 0; i--) {
			if (periods.get(i).level == level) {
				return periods.get(i).end;
			}
		}
		return Long.MIN_VALUE;
	}

	public void write(DataOutput out) throws IOException {
		VarCodec.writeVarInt(out, periods.size());
		for (Period period : periods) {
			out.writeByte(period.level.ordinal());
			VarCodec.writeSignedVarLong(out, period.start);
			int[] keys = period.cells.sortedKeys();
			VarCodec.writeVarInt(out, keys.length);
			int previous = 0;
			for (int key : keys) {
				VarCodec.writeVarInt(out, key - previous);
				out.writeByte(period.cells.get(key));
				previous = key;
			}
		}
	}

	public static RegionHistory read(DataInput in) throws IOException {
		RegionHistory history = new RegionHistory();
		int count = VarCodec.readCount(in, MAX_PERIODS);
		long previousEnd = Long.MIN_VALUE;
		for (int p = 0; p < count; p++) {
			PeriodLevel level;
			try {
				level = PeriodLevel.byId(in.readUnsignedByte());
			} catch (IllegalArgumentException exception) {
				throw new IOException(exception.getMessage());
			}
			long start = VarCodec.readSignedVarLong(in);
			if (level.startOf(start) != start || (p > 0 && start <= previousEnd)) {
				throw new IOException("Misplaced period starting at day " + start);
			}
			Period period = new Period(level, start, level.endOf(start));
			int cells = VarCodec.readCount(in, MAX_CELLS_PER_PERIOD);
			int key = 0;
			for (int c = 0; c < cells; c++) {
				int delta = VarCodec.readVarInt(in);
				if (delta < 0 || (c > 0 && delta == 0)) {
					throw new IOException("Unsorted cell keys");
				}
				key += delta;
				if (!isValidKey(key)) {
					throw new IOException("Invalid cell key " + key);
				}
				period.cells.put(key, in.readByte());
			}
			history.periods.add(period);
			previousEnd = period.end;
		}
		history.latest = null;
		return history;
	}

	static boolean isValidKey(int key) {
		if (key < 0) {
			return false;
		}
		int scale = HistoryGeometry.keyScale(key);
		if (scale > HistoryGeometry.MAX_SCALE) {
			return false;
		}
		int local = key & ((1 << 2 * HistoryGeometry.REGION_SHIFT) - 1);
		return local < 1 << 2 * (HistoryGeometry.REGION_SHIFT - scale);
	}

	private CellColorMap latest() {
		if (latest == null) {
			latest = resolve(Long.MAX_VALUE);
		}
		return latest;
	}

	/** Binary search; returns the index, or {@code -(insertionPoint) - 1} if no period contains the day. */
	private int indexOfPeriodContaining(long day) {
		int low = 0;
		int high = periods.size() - 1;
		while (low <= high) {
			int mid = (low + high) >>> 1;
			Period period = periods.get(mid);
			if (period.end < day) {
				low = mid + 1;
			} else if (period.start > day) {
				high = mid - 1;
			} else {
				return mid;
			}
		}
		return -(low + 1);
	}

	public static final class Period {
		private final PeriodLevel level;
		private final long start;
		private final long end;
		private final CellColorMap cells = new CellColorMap();

		Period(PeriodLevel level, long start, long end) {
			this.level = level;
			this.start = start;
			this.end = end;
		}

		public PeriodLevel level() {
			return level;
		}

		public long start() {
			return start;
		}

		public long end() {
			return end;
		}

		public int cellCount() {
			return cells.size();
		}

		public byte color(int key) {
			return cells.get(key);
		}
	}
}
