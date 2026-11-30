package io.github.iakee.minimapmod.client.hud;

import io.github.iakee.minimapmod.hud.HudMapSelector;

public final class HudState {
	private boolean visible = true;
	private float zoom = 1.0F;

	public boolean isVisible() {
		return this.visible;
	}

	public void setVisible(boolean visible) {
		this.visible = visible;
	}

	public void toggleVisible() {
		this.visible = !this.visible;
	}

	public float getZoom() {
		return this.zoom;
	}

	public void setZoom(float zoom) {
		this.zoom = HudMapSelector.clampZoom(zoom);
	}

	public void zoomIn() {
		this.zoom = HudMapSelector.zoomIn(this.zoom);
	}

	public void zoomOut() {
		this.zoom = HudMapSelector.zoomOut(this.zoom);
	}
}
