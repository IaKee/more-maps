package io.github.iakee.minimapmod.night;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.LongPredicate;

/**
 * Light sources of one region of the world over time (E9.3). For every block position it keeps the changes by game
 * day (light placed, removed, turned on or off), so it can answer "which lights were active at the end of day D".
 * Pure logic: positions are packed longs ({@link #pack}), no Minecraft classes.
 */
public final class LightTimeline {
	private static final int FORMAT_VERSION = 1;
	/** Changes of one position, ordered by day; {@code level == 0} means no light. */
	private final Map<Long, List<Change>> changes = new HashMap<>();

	public record Change(long day, int level, int colorRgb) {
	}

	/** A light active at a given day. */
	public record Light(int x, int y, int z, int level, int colorRgb) {
	}

	public static long pack(int x, int y, int z) {
		return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
	}

	public static int unpackX(long packed) {
		return (int) (packed >> 38);
	}

	public static int unpackY(long packed) {
		return (int) (packed << 52 >> 52);
	}

	public static int unpackZ(long packed) {
		return (int) (packed << 26 >> 38);
	}

	/**
	 * Records the light at {@code pos} from {@code day} on ({@code level <= 0} = removed). Returns {@code true} if the
	 * timeline changed. A change on the same day as the last one replaces it; a day before the last change is
	 * treated as that last day (the clock went back with {@code /time set}).
	 */
	public boolean record(long day, long pos, int level, int colorRgb) {
		int lightLevel = Math.max(0, level);
		int color = lightLevel == 0 ? 0 : colorRgb;
		List<Change> list = changes.get(pos);
		if (list == null) {
			if (lightLevel == 0) {
				return false;
			}
			list = new ArrayList<>(1);
			list.add(new Change(day, lightLevel, color));
			changes.put(pos, list);
			return true;
		}
		Change last = list.get(list.size() - 1);
		if (last.level() == lightLevel && last.colorRgb() == color) {
			return false;
		}
		if (day <= last.day()) {
			list.set(list.size() - 1, new Change(last.day(), lightLevel, color));
			if (list.size() == 1 && lightLevel == 0) {
				changes.remove(pos);
			} else if (list.size() > 1) {
				Change previous = list.get(list.size() - 2);
				if (previous.level() == lightLevel && previous.colorRgb() == color) {
					list.remove(list.size() - 1);
				}
			}
			return true;
		}
		list.add(new Change(day, lightLevel, color));
		return true;
	}

	/** Lights active at the end of {@code day}. */
	public List<Light> lightsAt(long day) {
		List<Light> result = new ArrayList<>();
		for (Map.Entry<Long, List<Change>> entry : changes.entrySet()) {
			Change state = stateAt(entry.getValue(), day);
			if (state != null && state.level() > 0) {
				long pos = entry.getKey();
				result.add(new Light(unpackX(pos), unpackY(pos), unpackZ(pos), state.level(), state.colorRgb()));
			}
		}
		return result;
	}

	/** Positions whose latest state is an active light and that match {@code filter}. */
	public List<Long> activePositions(LongPredicate filter) {
		List<Long> result = new ArrayList<>();
		for (Map.Entry<Long, List<Change>> entry : changes.entrySet()) {
			List<Change> list = entry.getValue();
			if (list.get(list.size() - 1).level() > 0 && filter.test(entry.getKey())) {
				result.add(entry.getKey());
			}
		}
		return result;
	}

	public boolean isEmpty() {
		return changes.isEmpty();
	}

	public int positionCount() {
		return changes.size();
	}

	private static Change stateAt(List<Change> list, long day) {
		Change found = null;
		for (Change change : list) {
			if (change.day() > day) {
				break;
			}
			found = change;
		}
		return found;
	}

	public void write(DataOutputStream out) throws IOException {
		out.writeInt(FORMAT_VERSION);
		out.writeInt(changes.size());
		for (Map.Entry<Long, List<Change>> entry : changes.entrySet()) {
			out.writeLong(entry.getKey());
			out.writeInt(entry.getValue().size());
			for (Change change : entry.getValue()) {
				out.writeLong(change.day());
				out.writeByte(change.level());
				out.writeInt(change.colorRgb());
			}
		}
	}

	public static LightTimeline read(DataInputStream in) throws IOException {
		int version = in.readInt();
		if (version != FORMAT_VERSION) {
			throw new IOException("Unknown light timeline format " + version);
		}
		LightTimeline timeline = new LightTimeline();
		int positions = in.readInt();
		if (positions < 0) {
			throw new IOException("Negative position count");
		}
		for (int i = 0; i < positions; i++) {
			long pos = in.readLong();
			int count = in.readInt();
			if (count <= 0 || count > 1_000_000) {
				throw new IOException("Invalid change count " + count);
			}
			List<Change> list = new ArrayList<>(count);
			for (int c = 0; c < count; c++) {
				list.add(new Change(in.readLong(), in.readUnsignedByte(), in.readInt()));
			}
			timeline.changes.put(pos, list);
		}
		return timeline;
	}
}
