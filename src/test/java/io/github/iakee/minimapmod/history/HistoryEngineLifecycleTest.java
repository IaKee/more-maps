package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** End-to-end checks of the history engine against real files: restart, disk limit, damage and odd clocks. */
class HistoryEngineLifecycleTest {
	private static final String OVERWORLD = "minecraft:overworld";
	private static final int SIZE = HistoryGeometry.MAP_SIZE;
	private static final int CENTER_PIXEL = 64 + 64 * SIZE;
	private static final int LAST_DAY = 69;

	/** Center pixel changes color every day and one more pixel of row 0 is drawn per day. */
	private static void recordDay(HistoryEngine engine, int day) {
		engine.recordPixels(OVERWORLD, 0, 0, 0, day, new int[] {CENTER_PIXEL, day}, new byte[] {centerColor(day), 3});
	}

	private static byte centerColor(long day) {
		return (byte) (day % 50 + 1);
	}

	private static void assertEndOfDay(HistoricalSnapshot snapshot, long effectiveDay) {
		assertEquals(effectiveDay, snapshot.effectiveDay());
		assertEquals(centerColor(effectiveDay), snapshot.color(64, 64), "center pixel at day " + effectiveDay);
		assertEquals(3, snapshot.color((int) effectiveDay, 0));
		assertEquals(0, snapshot.color((int) effectiveDay + 1, 0), "pixel drawn after day " + effectiveDay);
		assertEquals((int) effectiveDay + 2, snapshot.paintedPixels());
	}

	@Test
	void diskLimitCompactsDaysIntoWeeksAndMonthsAndSurvivesRestart(@TempDir Path root) throws Exception {
		AtomicLong limit = new AtomicLong(Long.MAX_VALUE);
		try (HistoryEngine engine = HistoryEngine.open(root, limit::get)) {
			for (int day = 0; day <= LAST_DAY; day++) {
				recordDay(engine, day);
			}
			engine.flush().get(10, TimeUnit.SECONDS);
			assertEquals(CompactionState.NONE, engine.compactionState());
			HistoricalSnapshot exact = engine.snapshot(OVERWORLD, 0, 0, 0, 10);
			assertFalse(exact.approximate());
			assertEndOfDay(exact, 10);

			limit.set(1);
			engine.flush().get(10, TimeUnit.SECONDS);

			// Current week (63..69) stays as days; 0..55 become two months, 56..62 one week.
			assertEquals(new CompactionState(63, 56), engine.compactionState());
			HistoricalSnapshot inMonth = engine.snapshot(OVERWORLD, 0, 0, 0, 10);
			assertTrue(inMonth.approximate());
			assertEquals(10, inMonth.requestedDay());
			assertEndOfDay(inMonth, 27);
			HistoricalSnapshot inWeek = engine.snapshot(OVERWORLD, 0, 0, 0, 58);
			assertTrue(inWeek.approximate());
			assertEndOfDay(inWeek, 62);
			HistoricalSnapshot recent = engine.snapshot(OVERWORLD, 0, 0, 0, 65);
			assertFalse(recent.approximate());
			assertEndOfDay(recent, 65);
		}

		try (HistoryEngine reopened = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			assertEquals(new CompactionState(63, 56), reopened.compactionState());
			assertEndOfDay(reopened.snapshot(OVERWORLD, 0, 0, 0, 40), 55);
			assertEndOfDay(reopened.snapshot(OVERWORLD, 0, 0, 0, LAST_DAY), LAST_DAY);

			// Recording keeps working after compaction, in the uncompacted week.
			recordDay(reopened, LAST_DAY + 1);
			assertEndOfDay(reopened.snapshot(OVERWORLD, 0, 0, 0, LAST_DAY + 1), LAST_DAY + 1);
		}
	}

	@Test
	void missingMetaAfterCompactionIsRebuiltFromRegionFiles(@TempDir Path root) throws Exception {
		try (HistoryEngine engine = HistoryEngine.open(root, () -> 1L)) {
			for (int day = 0; day <= LAST_DAY; day++) {
				recordDay(engine, day);
			}
			engine.flush().get(10, TimeUnit.SECONDS);
		}
		Files.delete(root.resolve("meta.dat"));

		try (HistoryEngine recovered = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			assertEquals(new CompactionState(63, 56), recovered.compactionState());
			assertEndOfDay(recovered.snapshot(OVERWORLD, 0, 0, 0, 3), 27);
		}
	}

	@Test
	void damagedRegionFileIsSetAsideAndRecordingStartsOver(@TempDir Path root) throws Exception {
		// Only the center pixel: a single region file (0,0).
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			engine.recordPixels(OVERWORLD, 0, 0, 0, 0, new int[] {CENTER_PIXEL}, new byte[] {4});
			engine.flush().get(10, TimeUnit.SECONDS);
		}
		Path region;
		try (Stream<Path> files = Files.walk(root.resolve(HistoryFiles.REGIONS_DIR))) {
			region = files.filter(path -> path.toString().endsWith(HistoryFiles.REGION_EXTENSION)).findFirst()
				.orElseThrow();
		}
		Files.write(region, new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15});

		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			assertEquals(0, engine.snapshot(OVERWORLD, 0, 0, 0, 0).paintedPixels());
			engine.recordPixels(OVERWORLD, 0, 0, 0, 1, new int[] {CENTER_PIXEL}, new byte[] {6});
			assertEquals(6, engine.snapshot(OVERWORLD, 0, 0, 0, 1).color(64, 64));
			engine.flush().get(10, TimeUnit.SECONDS);
		}
		try (Stream<Path> files = Files.list(region.getParent())) {
			assertTrue(files.anyMatch(path -> path.getFileName().toString().contains(".corrupt-")),
				"damaged file must be kept aside for inspection");
		}
	}

	@Test
	void clockGoingBackwardsKeepsBothTimelinesReadableAfterRestart(@TempDir Path root) throws Exception {
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			engine.recordPixels(OVERWORLD, 0, 0, 0, 10, new int[] {CENTER_PIXEL}, new byte[] {5});
			// /time set back to day 3
			engine.recordPixels(OVERWORLD, 0, 0, 0, 3, new int[] {CENTER_PIXEL}, new byte[] {7});
			engine.recordPixels(OVERWORLD, 0, 0, 0, 4, new int[] {CENTER_PIXEL + 1}, new byte[] {8});
			engine.flush().get(10, TimeUnit.SECONDS);
		}
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			assertEquals(7, engine.snapshot(OVERWORLD, 0, 0, 0, 3).color(64, 64));
			assertEquals(8, engine.snapshot(OVERWORLD, 0, 0, 0, 4).color(65, 64));
			assertEquals(5, engine.snapshot(OVERWORLD, 0, 0, 0, 10).color(64, 64));
			assertEquals(0, engine.snapshot(OVERWORLD, 0, 0, 0, 2).paintedPixels());
		}
	}

	@Test
	void mapsAcrossRegionBordersAndScalesShareTheSameHistory(@TempDir Path root) throws Exception {
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			// Scale-0 map centered on 0,0 covers blocks -64..63: four regions around the origin.
			int topLeft = 0;
			int bottomRight = 127 + 127 * SIZE;
			engine.recordPixels(OVERWORLD, 0, 0, 0, 1, new int[] {topLeft, bottomRight}, new byte[] {11, 12});

			HistoricalSnapshot same = engine.snapshot(OVERWORLD, 0, 0, 0, 1);
			assertEquals(11, same.color(0, 0));
			assertEquals(12, same.color(127, 127));
			assertEquals(2, same.paintedPixels());

			// A different scale-0 map of the same area (another MapId) sees the same pixels.
			assertEquals(same, engine.snapshot(OVERWORLD, 0, 0, 0, 1));

			// Scale-1 map centered on 64,64 covers blocks -64..191: the same blocks land on pixels 0 and 63.
			HistoricalSnapshot zoomedOut = engine.snapshot(OVERWORLD, 64, 64, 1, 1);
			assertEquals(11, zoomedOut.color(0, 0));
			assertEquals(12, zoomedOut.color(63, 63));
			assertEquals(2, zoomedOut.paintedPixels());

			// Other dimensions do not see it.
			assertEquals(0, engine.snapshot("minecraft:the_nether", 0, 0, 0, 1).paintedPixels());
		}
	}

	@Test
	void presenceSurvivesRestartAndIgnoresDuplicates(@TempDir Path root) throws Exception {
		UUID alice = UUID.fromString("00000000-0000-0000-0000-00000000000a");
		UUID bob = UUID.fromString("00000000-0000-0000-0000-00000000000b");
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			engine.markPresence(alice, 12);
			engine.markPresence(alice, 12);
			engine.markPresence(alice, 15);
			engine.markPresence(bob, 15);
		}
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			assertEquals(List.of(12L, 15L), engine.daysOnline(alice));
			assertEquals(List.of(15L), engine.daysOnline(bob));
			assertEquals(List.of(), engine.daysOnline(UUID.randomUUID()));
		}
	}
}
