package com.vvvlg.fairtrade.blueprint;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SharedGhostsTest {
	private static final long NEVER = Long.MIN_VALUE;

	@Test
	void movesGoTenTimesASecondAtMost() {
		assertFalse(SharedGhosts.mayGo(101L, 100L, NEVER, false));
		assertTrue(SharedGhosts.mayGo(100L + SharedGhosts.MOVE_COOLDOWN, 100L, NEVER, false));
	}

	/**
	 * The hole (0.4.2): flipping between "chosen, nobody chosen" and "everyone" with the same blueprint sent every viewer
	 * the whole blueprint each time. Blocks now go once a second at most, whatever the client does.
	 */
	@Test
	void wholeBlueprintsGoOnceASecondAtMost() {
		assertTrue(SharedGhosts.mayGo(100L, 0L, NEVER, true));
		assertFalse(SharedGhosts.mayGo(110L, 100L, 100L, true));
		assertTrue(SharedGhosts.mayGo(110L, 100L, 100L, false));
		assertTrue(SharedGhosts.mayGo(100L + SharedGhosts.BLOCKS_COOLDOWN, 100L, 100L, true));
	}

	@Test
	void aClockThatWentBackLetsItGo() {
		assertTrue(SharedGhosts.mayGo(50L, 100L, 100L, true));
	}
}
