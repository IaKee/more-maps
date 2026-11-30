package io.github.iakee.minimapmod.night;

import io.github.iakee.minimapmod.api.ModComponents.LightPoint;
import java.util.List;

/**
 * Pure night rendering (E9.5): darkens the map colors and adds a glow around each light, with a radius that grows
 * with the light level and the light's color. Works on ARGB pixels of any square resolution; light coordinates are
 * in 128x128 map pixels and are scaled to the resolution.
 */
public final class NightRenderMath {
	/** Glow radius in 128-map pixels of a level 15 light. */
	public static final float MAX_GLOW_RADIUS = 6.0F;

	private NightRenderMath() {
	}

	/** Night version of one ARGB pixel without lights; transparent pixels stay transparent. */
	public static int darken(int argb) {
		int alpha = argb >>> 24;
		if (alpha == 0) {
			return argb;
		}
		int r = (argb >> 16) & 0xFF;
		int g = (argb >> 8) & 0xFF;
		int b = argb & 0xFF;
		int nr = (int) (r * 0.20F + 4);
		int ng = (int) (g * 0.23F + 6);
		int nb = (int) (b * 0.34F + 18);
		return (alpha << 24) | (Math.min(255, nr) << 16) | (Math.min(255, ng) << 8) | Math.min(255, nb);
	}

	/** Returns a new array with the night image of {@code dayArgb} ({@code resolution}² pixels, row-major). */
	public static int[] render(int[] dayArgb, int resolution, List<LightPoint> lights) {
		if (dayArgb.length != resolution * resolution) {
			throw new IllegalArgumentException("pixel count does not match the resolution");
		}
		float[] addR = new float[dayArgb.length];
		float[] addG = new float[dayArgb.length];
		float[] addB = new float[dayArgb.length];
		float k = resolution / 128.0F;
		for (LightPoint light : lights) {
			float radius = Math.max(1.0F, MAX_GLOW_RADIUS * Math.clamp(light.level(), 1, 15) / 15.0F) * k;
			float cx = (light.px() + 0.5F) * k;
			float cz = (light.pz() + 0.5F) * k;
			int minX = Math.max(0, (int) Math.floor(cx - radius));
			int maxX = Math.min(resolution - 1, (int) Math.ceil(cx + radius));
			int minZ = Math.max(0, (int) Math.floor(cz - radius));
			int maxZ = Math.min(resolution - 1, (int) Math.ceil(cz + radius));
			float lr = ((light.colorRgb() >> 16) & 0xFF) / 255.0F;
			float lg = ((light.colorRgb() >> 8) & 0xFF) / 255.0F;
			float lb = (light.colorRgb() & 0xFF) / 255.0F;
			for (int z = minZ; z <= maxZ; z++) {
				for (int x = minX; x <= maxX; x++) {
					float dx = x + 0.5F - cx;
					float dz = z + 0.5F - cz;
					float distance = (float) Math.sqrt(dx * dx + dz * dz);
					if (distance >= radius) {
						continue;
					}
					float falloff = 1.0F - distance / radius;
					float intensity = falloff * falloff * 1.1F;
					int index = x + z * resolution;
					addR[index] += lr * intensity;
					addG[index] += lg * intensity;
					addB[index] += lb * intensity;
				}
			}
		}
		int[] result = new int[dayArgb.length];
		for (int i = 0; i < dayArgb.length; i++) {
			int day = dayArgb[i];
			int alpha = day >>> 24;
			if (alpha == 0) {
				result[i] = day;
				continue;
			}
			int night = darken(day);
			if (addR[i] == 0.0F && addG[i] == 0.0F && addB[i] == 0.0F) {
				result[i] = night;
				continue;
			}
			// Lit pixels blend from the night color towards the day color tinted by the light.
			int r = blend((night >> 16) & 0xFF, (day >> 16) & 0xFF, addR[i]);
			int g = blend((night >> 8) & 0xFF, (day >> 8) & 0xFF, addG[i]);
			int b = blend(night & 0xFF, day & 0xFF, addB[i]);
			result[i] = (alpha << 24) | (r << 16) | (g << 8) | b;
		}
		return result;
	}

	private static int blend(int night, int day, float light) {
		float lit = Math.min(1.6F, light);
		float value = night + (Math.max(day, 60) * 1.15F - night) * Math.min(1.0F, lit) + 70.0F * Math.max(0.0F, lit - 1.0F);
		return Math.clamp(Math.round(value), 0, 255);
	}
}
