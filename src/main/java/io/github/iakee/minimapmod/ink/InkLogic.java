package io.github.iakee.minimapmod.ink;

import java.util.Arrays;

/** Pure ink accounting and pixel-diff logic, independent of Minecraft classes. */
public final class InkLogic {
	private InkLogic() {
	}

	public static SpendResult spend(int currentInk, int requestedPixels, int pixelsPerSac, int availableSacs) {
		int ink = Math.max(0, currentInk);
		int requested = Math.max(0, requestedPixels);
		int sacs = Math.max(0, availableSacs);
		int accepted = 0;
		int consumed = 0;

		while (accepted < requested) {
			if (ink == 0) {
				if (sacs == 0 || pixelsPerSac <= 0) {
					return new SpendResult(accepted, 0, consumed, true);
				}
				ink = pixelsPerSac;
				sacs--;
				consumed++;
			}

			int used = Math.min(ink, requested - accepted);
			ink -= used;
			accepted += used;
		}

		// Refill/finalize as soon as a charge reaches zero, even between map updates.
		if (ink == 0) {
			if (sacs == 0 || pixelsPerSac <= 0) {
				return new SpendResult(accepted, 0, consumed, true);
			}
			ink = pixelsPerSac;
			consumed++;
		}
		return new SpendResult(accepted, ink, consumed, false);
	}

	public static int[] findNewPixels(byte[] before, byte[] after) {
		if (before.length != after.length) {
			throw new IllegalArgumentException("Pixel arrays must have the same length");
		}
		int[] indices = new int[before.length];
		int count = 0;
		for (int index = 0; index < before.length; index++) {
			if (before[index] == 0 && after[index] != 0) {
				indices[count++] = index;
			}
		}
		return Arrays.copyOf(indices, count);
	}

	/**
	 * Indices whose color changed to a non-zero color: new pixels and repaints of pixels that already had a color
	 * (the world changed). Feeds {@code MapEvents.PIXELS_DRAWN}; only new pixels cost ink (D44).
	 */
	public static int[] findChangedPixels(byte[] before, byte[] after) {
		if (before.length != after.length) {
			throw new IllegalArgumentException("Pixel arrays must have the same length");
		}
		int[] indices = new int[before.length];
		int count = 0;
		for (int index = 0; index < before.length; index++) {
			if (after[index] != 0 && before[index] != after[index]) {
				indices[count++] = index;
			}
		}
		return Arrays.copyOf(indices, count);
	}

	public record SpendResult(int acceptedPixels, int inkPixels, int sacsConsumed, boolean finalized) {
	}
}
