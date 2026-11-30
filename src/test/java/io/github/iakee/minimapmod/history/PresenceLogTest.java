package io.github.iakee.minimapmod.history;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PresenceLogTest {
	@Test
	void recordsEachDayOnceInAscendingOrderAndRoundTrips() throws Exception {
		UUID player = UUID.fromString("12345678-1234-5678-9abc-def012345678");
		PresenceLog log = new PresenceLog();

		assertTrue(log.mark(player, 12));
		assertTrue(log.mark(player, 3));
		assertFalse(log.mark(player, 12));
		assertEquals(List.of(3L, 12L), log.days(player));

		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		log.write(new DataOutputStream(bytes));
		PresenceLog restored = PresenceLog.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));

		assertEquals(List.of(3L, 12L), restored.days(player));
		assertEquals(1, restored.playerCount());
	}
}
