package com.vvvlg.fairtrade.network;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PlayerCooldownTest {
	@Test
	void theFirstUseNeverWaits() {
		assertFalse(PlayerCooldown.waiting(100L, null, 10L));
	}

	@Test
	void aUseWithinTheWaitIsHeldBack() {
		assertTrue(PlayerCooldown.waiting(100L, 100L, 10L));
		assertTrue(PlayerCooldown.waiting(109L, 100L, 10L));
		assertFalse(PlayerCooldown.waiting(110L, 100L, 10L));
	}

	@Test
	void aClockThatWentBackNeverMakesOneWait() {
		assertFalse(PlayerCooldown.waiting(50L, 100L, 10L));
	}
}
