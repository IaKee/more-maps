package io.github.iakee.minimapmod.history;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListSet;

/** Game days in which each player was online at least for a moment. Thread-safe. */
public final class PresenceLog {
	private static final int MAX_PLAYERS = 1 << 20;
	private static final int MAX_DAYS = 1 << 24;

	private final Map<UUID, NavigableSet<Long>> days = new ConcurrentHashMap<>();

	/** Returns {@code true} if the day was not yet registered for the player. */
	public boolean mark(UUID player, long day) {
		return days.computeIfAbsent(player, ignored -> new ConcurrentSkipListSet<>()).add(day);
	}

	/** Days in ascending order; empty if the player was never seen. */
	public List<Long> days(UUID player) {
		NavigableSet<Long> set = days.get(player);
		return set == null ? List.of() : List.copyOf(set);
	}

	public int playerCount() {
		return days.size();
	}

	public void write(DataOutput out) throws IOException {
		Map<UUID, List<Long>> copy = new HashMap<>();
		days.forEach((player, set) -> copy.put(player, List.copyOf(set)));
		VarCodec.writeVarInt(out, copy.size());
		for (Map.Entry<UUID, List<Long>> entry : copy.entrySet()) {
			out.writeLong(entry.getKey().getMostSignificantBits());
			out.writeLong(entry.getKey().getLeastSignificantBits());
			List<Long> list = entry.getValue();
			VarCodec.writeVarInt(out, list.size());
			long previous = 0;
			for (long day : list) {
				VarCodec.writeSignedVarLong(out, day - previous);
				previous = day;
			}
		}
	}

	public static PresenceLog read(DataInput in) throws IOException {
		PresenceLog log = new PresenceLog();
		int players = VarCodec.readCount(in, MAX_PLAYERS);
		for (int p = 0; p < players; p++) {
			UUID player = new UUID(in.readLong(), in.readLong());
			int count = VarCodec.readCount(in, MAX_DAYS);
			NavigableSet<Long> set = new ConcurrentSkipListSet<>();
			long day = 0;
			for (int d = 0; d < count; d++) {
				day += VarCodec.readSignedVarLong(in);
				set.add(day);
			}
			log.days.put(player, set);
		}
		return log;
	}
}
