package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HistoryFilesTest {
	@Test
	void containerRoundTripsPayloadsOfManySizesAndEntropies() throws IOException {
		Random random = new Random(42);
		for (int size : new int[] {1, 2, 13, 127, 128, 4096, 65_535, 65_536, 300_000}) {
			byte[] noisy = new byte[size];
			random.nextBytes(noisy);
			byte[] flat = new byte[size];
			Arrays.fill(flat, (byte) 7);
			for (byte[] payload : List.of(noisy, flat)) {
				byte[] file = HistoryFiles.encode(HistoryFiles.REGION_MAGIC, out -> out.write(payload));
				DataInputStream in = HistoryFiles.decode(HistoryFiles.REGION_MAGIC, file);
				byte[] read = in.readAllBytes();
				assertArrayEquals(payload, read, "payload of " + size + " bytes");
			}
		}
	}

	@Test
	void rejectsWrongMagicTruncationAndBitFlips() throws IOException {
		byte[] payload = new byte[2048];
		new Random(7).nextBytes(payload);
		byte[] file = HistoryFiles.encode(HistoryFiles.META_MAGIC, out -> out.write(payload));

		assertThrows(IOException.class, () -> HistoryFiles.decode(HistoryFiles.REGION_MAGIC, file));
		assertThrows(IOException.class, () -> HistoryFiles.decode(HistoryFiles.META_MAGIC,
			Arrays.copyOf(file, file.length / 2)));
		assertThrows(IOException.class, () -> HistoryFiles.decode(HistoryFiles.META_MAGIC,
			Arrays.copyOf(file, 5)));

		byte[] flipped = file.clone();
		flipped[flipped.length - 10] ^= 0x10;
		assertThrows(IOException.class, () -> HistoryFiles.decode(HistoryFiles.META_MAGIC, flipped));

		byte[] badCrc = file.clone();
		badCrc[12] ^= 0x01;
		assertThrows(IOException.class, () -> HistoryFiles.decode(HistoryFiles.META_MAGIC, badCrc));
	}

	@Test
	void atomicWriteReplacesTargetAndLeavesNoTemporaryFile(@TempDir Path root) throws IOException {
		HistoryFiles files = new HistoryFiles(root);
		Path target = files.regionPath(new RegionKey("minecraft:overworld", -3, 5));
		files.writeAtomic(target, new byte[] {1, 2, 3});
		files.writeAtomic(target, new byte[] {4, 5});

		assertArrayEquals(new byte[] {4, 5}, Files.readAllBytes(target));
		assertFalse(Files.exists(target.resolveSibling(target.getFileName() + HistoryFiles.TMP_SUFFIX)));
		assertEquals(List.of(new RegionKey("minecraft:overworld", -3, 5)), files.listRegions());
	}

	@Test
	void regionPathsOfNestedDimensionsAreListedBackAndLeftoverTmpFilesAreDeleted(@TempDir Path root)
		throws IOException {
		HistoryFiles files = new HistoryFiles(root);
		RegionKey nested = new RegionKey("somemod:deep/caves", 0, -1);
		files.writeAtomic(files.regionPath(nested), new byte[] {9});
		Path leftover = root.resolve("presence.dat" + HistoryFiles.TMP_SUFFIX);
		Files.write(leftover, new byte[] {1});

		assertEquals(List.of(nested), files.listRegions());
		assertTrue(files.scanSizes().containsKey(files.regionPath(nested)));
		assertFalse(Files.exists(leftover));
	}

	@Test
	void rejectsDimensionIdsThatCouldEscapeTheHistoryDirectory() {
		assertFalse(RegionKey.isValidDimension("minecraft:../evil"));
		assertFalse(RegionKey.isValidDimension("../x:y"));
		assertFalse(RegionKey.isValidDimension("minecraft:"));
		assertFalse(RegionKey.isValidDimension("noColon"));
		assertTrue(RegionKey.isValidDimension("minecraft:the_nether"));
	}
}
