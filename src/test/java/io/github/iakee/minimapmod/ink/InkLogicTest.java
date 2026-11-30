package io.github.iakee.minimapmod.ink;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class InkLogicTest {
	@Test
	void spendsOnlyRequestedNewPixels() {
		InkLogic.SpendResult result = InkLogic.spend(10, 4, 100, 0);

		assertEquals(4, result.acceptedPixels());
		assertEquals(6, result.inkPixels());
		assertEquals(0, result.sacsConsumed());
		assertFalse(result.finalized());
	}

	@Test
	void exactExhaustionAutomaticallyLoadsNextSac() {
		InkLogic.SpendResult result = InkLogic.spend(4, 4, 100, 2);

		assertEquals(4, result.acceptedPixels());
		assertEquals(100, result.inkPixels());
		assertEquals(1, result.sacsConsumed());
		assertFalse(result.finalized());
	}

	@Test
	void finalizesAndRejectsExcessPixelsWhenInkRunsOut() {
		InkLogic.SpendResult result = InkLogic.spend(3, 5, 100, 0);

		assertEquals(3, result.acceptedPixels());
		assertEquals(0, result.inkPixels());
		assertEquals(0, result.sacsConsumed());
		assertTrue(result.finalized());
	}

	@Test
	void emptyChargeRefillsBeforeDrawing() {
		InkLogic.SpendResult result = InkLogic.spend(0, 0, 64, 1);

		assertEquals(64, result.inkPixels());
		assertEquals(1, result.sacsConsumed());
		assertFalse(result.finalized());
	}

	@Test
	void emptyChargeWithoutSacFinalizesImmediately() {
		InkLogic.SpendResult result = InkLogic.spend(0, 0, 64, 0);

		assertEquals(0, result.inkPixels());
		assertEquals(0, result.sacsConsumed());
		assertTrue(result.finalized());
	}

	@Test
	void canConsumeMultipleSacsForOneBatch() {
		InkLogic.SpendResult result = InkLogic.spend(2, 8, 3, 3);

		assertEquals(8, result.acceptedPixels());
		assertEquals(3, result.inkPixels());
		assertEquals(3, result.sacsConsumed());
		assertFalse(result.finalized());
	}

	@Test
	void newPixelDetectionIgnoresReexplorationAndColorChanges() {
		byte[] before = {0, 4, 8, 0};
		byte[] after = {3, 4, 9, 0};

		assertArrayEquals(new int[] {0}, InkLogic.findNewPixels(before, after));
	}

	@Test
	void pixelArraysMustHaveEqualLengths() {
		assertThrows(IllegalArgumentException.class, () -> InkLogic.findNewPixels(new byte[1], new byte[2]));
	}

	@Test
	void changedPixelsIncludeNewPixelsAndRepaintsButNotErasures() {
		byte[] before = {0, 4, 8, 0, 5};
		byte[] after = {3, 4, 9, 0, 0};

		assertArrayEquals(new int[] {0, 2}, InkLogic.findChangedPixels(before, after));
	}
}
