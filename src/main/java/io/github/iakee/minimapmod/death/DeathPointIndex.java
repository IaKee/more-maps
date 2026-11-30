package io.github.iakee.minimapmod.death;

import io.github.iakee.minimapmod.api.ModComponents.DeathMarker;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Death points of the world and the items each one still waits for (D36, D37, D42). Pure logic: item entities are
 * known only by UUID, and the caller says when one leaves the world for good.
 */
public final class DeathPointIndex {
	private final Map<UUID, DeathPoint> points = new LinkedHashMap<>();
	private final Map<UUID, UUID> pointByItem = new HashMap<>();

	public void add(DeathPoint point) {
		points.put(point.id(), point);
		for (UUID item : point.tracked()) {
			pointByItem.put(item, point.id());
		}
	}

	public DeathPoint get(UUID deathId) {
		return points.get(deathId);
	}

	public Collection<DeathPoint> all() {
		return points.values();
	}

	public List<DeathPoint> active() {
		List<DeathPoint> result = new ArrayList<>();
		for (DeathPoint point : points.values()) {
			if (point.isActive()) {
				result.add(point);
			}
		}
		return result;
	}

	public boolean isTracked(UUID item) {
		return pointByItem.containsKey(item);
	}

	/** Adds {@code item} to the items of {@code deathId}. */
	public boolean track(UUID deathId, UUID item) {
		DeathPoint point = points.get(deathId);
		if (point == null || !point.isActive() || !point.tracked().add(item)) {
			return false;
		}
		pointByItem.put(item, deathId);
		return true;
	}

	/** {@code into} received (part of) the stack of tracked item {@code from}: it now belongs to the same death. */
	public boolean transfer(UUID from, UUID into) {
		UUID deathId = pointByItem.get(from);
		return deathId != null && !pointByItem.containsKey(into) && track(deathId, into);
	}

	/**
	 * A tracked item left the world for good (picked up by anyone, despawned, burned, fell into the void...). Returns
	 * the death point that ended because of it, or {@code null}. Partial pickups and chunk unloads must not call this.
	 */
	public DeathPoint itemGone(UUID item, long day) {
		UUID deathId = pointByItem.remove(item);
		if (deathId == null) {
			return null;
		}
		DeathPoint point = points.get(deathId);
		if (point == null) {
			return null;
		}
		point.tracked().remove(item);
		if (point.isActive() && point.tracked().isEmpty()) {
			point.end(day);
			return point;
		}
		return null;
	}

	/** Drops ended points older than {@code keepDays} from the index (the markers on finalized maps stay, D40). */
	public int forgetEnded(long today, int keepDays) {
		int removed = 0;
		Iterator<DeathPoint> iterator = points.values().iterator();
		while (iterator.hasNext()) {
			DeathPoint point = iterator.next();
			if (!point.isActive() && today - point.endedDay() >= Math.max(0, keepDays)) {
				iterator.remove();
				removed++;
			}
		}
		return removed;
	}

	public void remove(UUID deathId) {
		DeathPoint point = points.remove(deathId);
		if (point != null) {
			for (UUID item : point.tracked()) {
				pointByItem.remove(item);
			}
		}
	}

	/**
	 * E10.5 + D48: the markers a drawing map should have. Keeps markers of active points, drops markers of ended
	 * or forgotten points and adds every active point (of any player) inside the map area.
	 */
	public List<DeathMarker> syncDrawingMap(List<DeathMarker> current, MapArea area) {
		List<DeathMarker> result = new ArrayList<>();
		for (DeathMarker marker : current) {
			DeathPoint point = points.get(marker.deathId());
			if (point != null && point.isActive()) {
				result.add(marker);
			}
		}
		for (DeathPoint point : points.values()) {
			if (!point.isActive() || !area.contains(point.marker())) {
				continue;
			}
			boolean present = false;
			for (DeathMarker marker : result) {
				if (marker.deathId().equals(point.id())) {
					present = true;
					break;
				}
			}
			if (!present) {
				result.add(point.marker());
			}
		}
		return result;
	}

	/** Area of a map: dimension and block bounds [minX, maxX) x [minZ, maxZ). */
	public record MapArea(String dimension, int minX, int minZ, int maxX, int maxZ) {
		public static MapArea of(String dimension, int centerX, int centerZ, int scale) {
			int half = 64 << scale;
			return new MapArea(dimension, centerX - half, centerZ - half, centerX + half, centerZ + half);
		}

		public boolean contains(DeathMarker marker) {
			return dimension.equals(marker.dimension()) && marker.x() >= minX && marker.x() < maxX
				&& marker.z() >= minZ && marker.z() < maxZ;
		}
	}
}
