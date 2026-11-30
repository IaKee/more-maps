package io.github.iakee.minimapmod.hud;

/**
 * E4.5/E10.8: a marker outside the visible part of the minimap is drawn pinned to the border, pointing to where it
 * is. Pure geometry in screen units relative to the minimap center.
 */
public final class HudEdgeMarkers {
	private HudEdgeMarkers() {
	}

	/** Position on the border and direction (radians, 0 = +x, screen y down) of an off-view marker. */
	public record Edge(float x, float y, float angle) {
	}

	/**
	 * Returns {@code null} if the marker at ({@code dx}, {@code dy}) is visible inside a minimap of half size
	 * {@code half} (minus {@code margin}); otherwise where to pin it, {@code inset} units inside the border.
	 */
	public static Edge edge(float dx, float dy, float half, boolean circle, float margin, float inset) {
		float limit = half - margin;
		if (circle) {
			float distance = (float) Math.sqrt(dx * dx + dy * dy);
			if (distance <= limit || distance == 0.0F) {
				return null;
			}
			float radius = half - inset;
			return new Edge(dx / distance * radius, dy / distance * radius, (float) Math.atan2(dy, dx));
		}
		float largest = Math.max(Math.abs(dx), Math.abs(dy));
		if (largest <= limit || largest == 0.0F) {
			return null;
		}
		float factor = (half - inset) / largest;
		return new Edge(dx * factor, dy * factor, (float) Math.atan2(dy, dx));
	}
}
