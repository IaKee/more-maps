package io.github.iakee.minimapmod.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ModConfigTest {
	@Test
	void emptyJsonUsesAllDefaults(@TempDir Path tempDir) throws IOException {
		Path path = tempDir.resolve("minimapmod.json");
		Files.writeString(path, "{}");

		ModConfig config = ModConfig.read(path);

		assertEquals(4096, config.ink().pixelsPerInkSac());
		assertEquals("TOP_RIGHT", config.hud().corner());
		assertEquals(128, config.hud().size());
		assertEquals(1.0, config.hud().opacity());
		assertFalse(config.hud().rotate());
		assertFalse(config.hud().circle());
		assertTrue(config.hud().showCoords());
		assertTrue(config.hud().showBiome());
		assertEquals(6, config.scales().maxScale());
		assertEquals(1024, config.waypoint().maxRenderDistance());
		assertEquals(4, config.waypoint().hideWithin());
		assertEquals(512, config.history().maxDiskMb());
	}
}
