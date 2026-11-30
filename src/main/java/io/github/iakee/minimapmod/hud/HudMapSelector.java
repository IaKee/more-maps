package io.github.iakee.minimapmod.hud;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class HudMapSelector {
	public static final float MIN_ZOOM = 1.0F;
	public static final float MAX_ZOOM = 4.0F;
	public static final float ZOOM_STEP = 0.5F;

	private static final Comparator<HudMapCandidate> COVERING_COMPARATOR = Comparator
		.comparingInt(HudMapCandidate::scale)
		.thenComparingInt(HudMapCandidate::slotIndex);

	private HudMapSelector() {
	}

	public static Optional<HudMapSelection> select(
		List<HudMapCandidate> candidates,
		String currentDimension,
		double playerX,
		double playerZ
	) {
		if (candidates == null || candidates.isEmpty() || currentDimension == null || currentDimension.isBlank()) {
			return Optional.empty();
		}

		List<HudMapCandidate> sameDimension = candidates.stream()
			.filter(candidate -> candidate != null && currentDimension.equals(candidate.dimension()))
			.toList();

		if (sameDimension.isEmpty()) {
			return Optional.empty();
		}

		// 1. Non-historical maps covering the current position: lowest scale (highest detail), then first slot.
		Optional<HudMapCandidate> coveringNormal = sameDimension.stream()
			.filter(candidate -> !candidate.historical() && candidate.covers(playerX, playerZ))
			.min(COVERING_COMPARATOR);

		if (coveringNormal.isPresent()) {
			return Optional.of(HudMapSelection.of(coveringNormal.get(), playerX, playerZ));
		}

		// 2. Historical maps covering the current position (only if no normal map covers the position).
		Optional<HudMapCandidate> coveringHistorical = sameDimension.stream()
			.filter(candidate -> candidate.historical() && candidate.covers(playerX, playerZ))
			.min(COVERING_COMPARATOR);

		if (coveringHistorical.isPresent()) {
			return Optional.of(HudMapSelection.of(coveringHistorical.get(), playerX, playerZ));
		}

		// 3. No map covers the current position: nearest map of the same dimension.
		Comparator<HudMapCandidate> nearestComparator = Comparator
			.<HudMapCandidate>comparingDouble(candidate -> candidate.distanceToBorder(playerX, playerZ))
			.thenComparingDouble(candidate -> candidate.distanceToCenter(playerX, playerZ))
			.thenComparing(HudMapCandidate::historical)
			.thenComparingInt(HudMapCandidate::scale)
			.thenComparingInt(HudMapCandidate::slotIndex);

		return sameDimension.stream()
			.min(nearestComparator)
			.map(candidate -> HudMapSelection.of(candidate, playerX, playerZ));
	}

	public static float clampZoom(float zoom) {
		return Math.clamp(zoom, MIN_ZOOM, MAX_ZOOM);
	}

	public static float zoomIn(float currentZoom) {
		return clampZoom(currentZoom + ZOOM_STEP);
	}

	public static float zoomOut(float currentZoom) {
		return clampZoom(currentZoom - ZOOM_STEP);
	}

	public static float playerArrowAngleDegrees(float playerYawDegrees, boolean rotateWithPlayer) {
		if (rotateWithPlayer) {
			return 0.0F;
		}
		return normalizeDegrees(playerYawDegrees + 180.0F);
	}

	public static float mapRotationDegrees(float playerYawDegrees, boolean rotateWithPlayer) {
		if (!rotateWithPlayer) {
			return 0.0F;
		}
		return normalizeDegrees(-(playerYawDegrees + 180.0F));
	}

	public static float northIndicatorAngleDegrees(float playerYawDegrees, boolean rotateWithPlayer) {
		if (!rotateWithPlayer) {
			return 0.0F;
		}
		return normalizeDegrees(-(playerYawDegrees + 180.0F));
	}

	public static float normalizeDegrees(float degrees) {
		float wrapped = degrees % 360.0F;
		if (wrapped <= -180.0F) {
			wrapped += 360.0F;
		} else if (wrapped > 180.0F) {
			wrapped -= 360.0F;
		}
		return wrapped == -0.0F ? 0.0F : wrapped;
	}
}
