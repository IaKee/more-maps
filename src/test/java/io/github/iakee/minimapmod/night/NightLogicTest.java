package io.github.iakee.minimapmod.night;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.iakee.minimapmod.api.ModComponents.LightPoint;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class NightLogicTest {
	@Test
	void packRoundTripsNegativeCoordinates() {
		long packed = LightTimeline.pack(-30_000_000, -64, 29_999_999);
		assertEquals(-30_000_000, LightTimeline.unpackX(packed));
		assertEquals(-64, LightTimeline.unpackY(packed));
		assertEquals(29_999_999, LightTimeline.unpackZ(packed));
	}

	@Test
	void timelineAnswersLightsAtEndOfEachDay() {
		LightTimeline timeline = new LightTimeline();
		long torch = LightTimeline.pack(10, 70, 10);
		long lamp = LightTimeline.pack(20, 70, 20);
		assertTrue(timeline.record(3, torch, 14, NightLogic.WARM));
		assertTrue(timeline.record(4, lamp, 15, NightLogic.PALE));
		assertTrue(timeline.record(6, torch, 0, 0));
		assertFalse(timeline.record(7, torch, 0, 0));

		assertEquals(0, timeline.lightsAt(2).size());
		assertEquals(1, timeline.lightsAt(3).size());
		assertEquals(2, timeline.lightsAt(5).size());
		List<LightTimeline.Light> day6 = timeline.lightsAt(6);
		assertEquals(1, day6.size());
		assertEquals(20, day6.get(0).x());
	}

	@Test
	void sameDayChangesReplaceAndCancelOut() {
		LightTimeline timeline = new LightTimeline();
		long pos = LightTimeline.pack(1, 2, 3);
		timeline.record(5, pos, 15, NightLogic.PALE);
		timeline.record(5, pos, 0, 0);
		assertTrue(timeline.isEmpty());
		timeline.record(5, pos, 15, NightLogic.PALE);
		timeline.record(8, pos, 0, 0);
		timeline.record(8, pos, 15, NightLogic.PALE);
		assertEquals(1, timeline.lightsAt(8).size());
		assertEquals(1, timeline.positionCount());
	}

	@Test
	void timelineSurvivesSerialization() throws IOException {
		LightTimeline timeline = new LightTimeline();
		timeline.record(1, LightTimeline.pack(-5, 64, 7), 12, NightLogic.SOUL);
		timeline.record(9, LightTimeline.pack(-5, 64, 7), 0, 0);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		timeline.write(new DataOutputStream(bytes));
		LightTimeline copy = LightTimeline.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
		assertEquals(1, copy.lightsAt(8).size());
		assertEquals(NightLogic.SOUL, copy.lightsAt(8).get(0).colorRgb());
		assertEquals(0, copy.lightsAt(9).size());
	}

	@Test
	void minimumLevelAndDepthRules() {
		assertTrue(NightLogic.isLightSource(14, 6));
		assertTrue(NightLogic.isLightSource(6, 6));
		assertFalse(NightLogic.isLightSource(3, 6));
		assertFalse(NightLogic.isLightSource(0, 0));
		assertTrue(NightLogic.isVisibleFromAbove(true, 60, 65));
		assertFalse(NightLogic.isVisibleFromAbove(true, 20, 65));
		assertTrue(NightLogic.isVisibleFromAbove(false, 20, 128));
	}

	@Test
	void colorsByBlockType() {
		assertEquals(NightLogic.WARM, NightLogic.colorFor("minecraft:torch"));
		assertEquals(NightLogic.SOUL, NightLogic.colorFor("soul_lantern"));
		assertEquals(NightLogic.RED, NightLogic.colorFor("redstone_torch"));
		assertEquals(NightLogic.PALE, NightLogic.colorFor("redstone_lamp"));
		assertEquals(NightLogic.PALE, NightLogic.colorFor("glowstone"));
	}

	@Test
	void photoKeepsOnlyLightsOverDrawnPixelsOneBrightestPerPixel() {
		byte[] colors = new byte[128 * 128];
		// Map centered on 0,0 at scale 1: pixel = floor(x / 2) + 64.
		colors[64 + 64 * 128] = 5;
		colors[70 + 64 * 128] = 5;
		List<LightTimeline.Light> lights = List.of(
			new LightTimeline.Light(0, 70, 0, 14, NightLogic.WARM),
			new LightTimeline.Light(1, 70, 1, 15, NightLogic.PALE),
			new LightTimeline.Light(12, 70, 0, 10, NightLogic.WARM),
			new LightTimeline.Light(20, 70, 0, 15, NightLogic.WARM),
			new LightTimeline.Light(500, 70, 0, 15, NightLogic.WARM)
		);
		List<LightPoint> photo = NightLogic.photo(lights, colors, 0, 0, 1);
		assertEquals(2, photo.size());
		assertEquals(new LightPoint(64, 64, 15, NightLogic.PALE), photo.get(0));
		assertEquals(new LightPoint(70, 64, 10, NightLogic.WARM), photo.get(1));
	}

	@Test
	void nightRenderDarkensAndLightsGlow() {
		int resolution = 128;
		int[] day = new int[resolution * resolution];
		java.util.Arrays.fill(day, 0xFF80A040);
		day[0] = 0;
		int[] night = NightRenderMath.render(day, resolution, List.of(new LightPoint(64, 64, 15, NightLogic.WARM)));
		assertEquals(0, night[0]);
		int far = night[10 + 10 * resolution];
		int near = night[64 + 64 * resolution];
		assertEquals(NightRenderMath.darken(0xFF80A040), far);
		assertTrue(((near >> 16) & 0xFF) > ((far >> 16) & 0xFF) + 60);
		assertNotEquals(far, night[66 + 64 * resolution]);

		int[] hiRes = NightRenderMath.render(new int[512 * 512], 512, List.of(new LightPoint(64, 64, 15, NightLogic.WARM)));
		assertEquals(512 * 512, hiRes.length);
	}
}
