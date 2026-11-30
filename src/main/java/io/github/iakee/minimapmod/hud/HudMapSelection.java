package io.github.iakee.minimapmod.hud;

import java.util.Objects;

public record HudMapSelection(
	HudMapCandidate candidate,
	boolean coversPlayer,
	double distanceToBorder,
	double distanceToCenter,
	int distanceBlocks,
	double angleFromNorthDegrees,
	double playerMapPixelX,
	double playerMapPixelZ,
	double focusMapPixelX,
	double focusMapPixelZ
) {
	public HudMapSelection {
		Objects.requireNonNull(candidate, "candidate");
	}

	public static HudMapSelection of(HudMapCandidate candidate, double playerX, double playerZ) {
		boolean covers = candidate.covers(playerX, playerZ);
		double borderDist = candidate.distanceToBorder(playerX, playerZ);
		double centerDist = candidate.distanceToCenter(playerX, playerZ);
		int distBlocks = covers ? 0 : Math.max(1, (int) Math.round(borderDist));

		double dx = candidate.centerX() - playerX;
		double dz = candidate.centerZ() - playerZ;
		double angleFromNorthDeg = (dx == 0.0 && dz == 0.0)
			? 0.0
			: Math.toDegrees(Math.atan2(dx, -dz));

		double rawPixelX = candidate.toMapPixelX(playerX);
		double rawPixelZ = candidate.toMapPixelZ(playerZ);
		double focusX = Math.clamp(rawPixelX, 0.0, (double) HudMapCandidate.MAP_PIXEL_SIZE);
		double focusZ = Math.clamp(rawPixelZ, 0.0, (double) HudMapCandidate.MAP_PIXEL_SIZE);

		return new HudMapSelection(
			candidate,
			covers,
			borderDist,
			centerDist,
			distBlocks,
			angleFromNorthDeg,
			rawPixelX,
			rawPixelZ,
			focusX,
			focusZ
		);
	}

	public float borderArrowAngleDegrees(float playerYawDegrees, boolean rotateWithPlayer) {
		float angle = (float) this.angleFromNorthDegrees;
		if (rotateWithPlayer) {
			angle -= (playerYawDegrees + 180.0F);
		}
		return HudMapSelector.normalizeDegrees(angle);
	}
}
