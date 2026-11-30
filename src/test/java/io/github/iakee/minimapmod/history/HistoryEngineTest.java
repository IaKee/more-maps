package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryEngineTest {
	private static final UUID PLAYER = UUID.fromString("12345678-1234-5678-9abc-def012345678");
	private static final String DIMENSION = "minecraft:overworld";
	private static final int CENTER_PIXEL = 64 + 64 * HistoryGeometry.MAP_SIZE;

	@Test
	void persistsPresenceAndDeltasAndRecoversCompactionMetadata(@TempDir Path root) throws Exception {
		try (HistoryEngine engine = HistoryEngine.open(root, () -> Long.MAX_VALUE)) {
			engine.markPresence(PLAYER, 0);
			engine.markPresence(PLAYER, 14);
			engine.recordPixels(DIMENSION, 0, 0, 0, 0, new int[] {CENTER_PIXEL}, new byte[] {4});
			engine.recordPixels(DIMENSION, 0, 0, 0, 14, new int[] {CENTER_PIXEL}, new byte[] {9});
			engine.flush().get(10, TimeUnit.SECONDS);

			HistoricalSnapshot snapshot = engine.snapshot(DIMENSION, 0, 0, 0, 14);
			assertEquals(9, Byte.toUnsignedInt(snapshot.color(64, 64)));
			assertEquals(1, snapshot.paintedPixels());
		}

		Files.delete(root.resolve("meta.dat"));
		try (HistoryEngine recovered = HistoryEngine.open(root, () -> 1L)) {
			recovered.flush().get(10, TimeUnit.SECONDS);

			assertEquals(List.of(0L, 14L), recovered.daysOnline(PLAYER));
			assertEquals(9, Byte.toUnsignedInt(recovered.snapshot(DIMENSION, 0, 0, 0, 14).color(64, 64)));
			assertTrue(recovered.compactionState().weekBefore() >= 7,
				"latest day must be recovered from region files so old days can still compact");
		}
	}
}
