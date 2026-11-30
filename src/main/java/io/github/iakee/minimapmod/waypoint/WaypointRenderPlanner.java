package io.github.iakee.minimapmod.waypoint;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure (Minecraft-free) selection of which banner waypoints are drawn in the 3D world this frame.
 *
 * <p>Several maps may carry the same banner; it is drawn once. Waypoints from other dimensions, closer than
 * {@code hideWithin} or farther than {@code maxRenderDistance} are dropped. The result is sorted farthest first,
 * so nearer labels are drawn over farther ones.
 *
 * @param <L> label type (a chat component on the client, a string in tests)
 */
public final class WaypointRenderPlanner {
	/** Upper bound of waypoints drawn per frame, to keep the cost predictable with many banners. */
	public static final int MAX_RENDERED_WAYPOINTS = 64;

	private WaypointRenderPlanner() {
	}

	public record Candidate<L>(String dimension, int x, int y, int z, int colorRgb, L label) {
		public Candidate {
			Objects.requireNonNull(dimension, "dimension");
		}
	}

	public record Planned<L>(int x, int y, int z, int colorRgb, L label, double distance, int displayDistance) {
	}

	public static <L> List<Planned<L>> plan(
		Collection<Candidate<L>> candidates,
		String currentDimension,
		double cameraX,
		double cameraY,
		double cameraZ,
		int maxRenderDistance,
		int hideWithin,
		int limit
	) {
		if (candidates == null || candidates.isEmpty() || currentDimension == null || limit <= 0) {
			return List.of();
		}
		Map<Long, Candidate<L>> unique = new LinkedHashMap<>();
		for (Candidate<L> candidate : candidates) {
			if (candidate == null || !currentDimension.equals(candidate.dimension())) {
				continue;
			}
			long key = packPos(candidate.x(), candidate.y(), candidate.z());
			Candidate<L> existing = unique.get(key);
			if (existing == null) {
				unique.put(key, candidate);
			} else if (existing.label() == null && candidate.label() != null) {
				unique.put(key, candidate);
			}
		}

		List<Planned<L>> planned = new ArrayList<>(unique.size());
		for (Candidate<L> candidate : unique.values()) {
			double distance = WaypointLogic.distanceToWaypoint(
				cameraX, cameraY, cameraZ, candidate.x(), candidate.y(), candidate.z()
			);
			if (!WaypointLogic.shouldRenderInWorld(distance, maxRenderDistance, hideWithin)) {
				continue;
			}
			planned.add(new Planned<>(
				candidate.x(),
				candidate.y(),
				candidate.z(),
				candidate.colorRgb(),
				candidate.label(),
				distance,
				Math.max(0, (int) Math.round(distance))
			));
		}

		planned.sort(Comparator.comparingDouble((Planned<L> p) -> p.distance()));
		if (planned.size() > limit) {
			planned = new ArrayList<>(planned.subList(0, limit));
		}
		planned.sort(Comparator.comparingDouble((Planned<L> p) -> p.distance()).reversed());
		return List.copyOf(planned);
	}

	/**
	 * Where to actually draw a waypoint: waypoints farther than {@code clampDistance} are pulled toward the
	 * camera along the view ray (and scaled up by the returned factor), so they never fall past the far plane
	 * or into fog.
	 *
	 * @return {@code {dx, dy, dz, scale}} relative to the camera
	 */
	public static double[] clampToCamera(double dx, double dy, double dz, double clampDistance) {
		double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (clampDistance <= 0.0 || distance <= clampDistance || distance == 0.0) {
			return new double[] {dx, dy, dz, 1.0};
		}
		double factor = clampDistance / distance;
		return new double[] {dx * factor, dy * factor, dz * factor, factor};
	}

	/**
	 * Label scale so text stays readable far away: constant on-screen size beyond {@code nearDistance}.
	 */
	public static float labelScale(double distance, double nearDistance) {
		if (nearDistance <= 0.0 || distance <= nearDistance) {
			return 1.0F;
		}
		return (float) (distance / nearDistance);
	}

	private static long packPos(int x, int y, int z) {
		return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFFL);
	}
}
