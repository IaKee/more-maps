package io.github.iakee.minimapmod.death;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.github.iakee.minimapmod.api.ModComponents.DeathMarker;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;

/**
 * A death point (D36): an invisible banner at the place of a death, alive while at least one item dropped by that
 * death is still on the ground. {@code endedDay < 0} = active.
 */
public final class DeathPoint {
	public static final Codec<DeathPoint> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		DeathMarker.CODEC.fieldOf("marker").forGetter(DeathPoint::marker),
		UUIDUtil.CODEC.listOf().optionalFieldOf("tracked_items", List.of()).forGetter(point -> List.copyOf(point.tracked)),
		Codec.LONG.optionalFieldOf("ended_day", -1L).forGetter(DeathPoint::endedDay)
	).apply(instance, DeathPoint::new));

	private final DeathMarker marker;
	private final Set<UUID> tracked;
	private long endedDay;

	public DeathPoint(DeathMarker marker, List<UUID> trackedItems, long endedDay) {
		this.marker = marker;
		this.tracked = new HashSet<>(trackedItems);
		this.endedDay = endedDay;
	}

	public DeathMarker marker() {
		return marker;
	}

	public UUID id() {
		return marker.deathId();
	}

	public Set<UUID> tracked() {
		return tracked;
	}

	public long endedDay() {
		return endedDay;
	}

	public boolean isActive() {
		return endedDay < 0;
	}

	void end(long day) {
		endedDay = Math.max(0, day);
		tracked.clear();
	}
}
