package com.vvvlg.fairtrade.laws;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LawActionsTest {
	@Test
	void aRealScheduleAlwaysGoesThrough() {
		assertTrue(LawActions.acceptsSchedule(false, -1, true));
		assertTrue(LawActions.acceptsSchedule(false, 7, true));
	}

	@Test
	void aVillagerMayGoBackToTheVillageLaws() {
		assertTrue(LawActions.acceptsSchedule(true, 7, false));
	}

	/** The hole (0.4.2): "reset" let a bell save a schedule without work hours. */
	@Test
	void aBellNeverTakesAScheduleWithoutWork() {
		assertFalse(LawActions.acceptsSchedule(true, -1, false));
		assertFalse(LawActions.acceptsSchedule(false, -1, false));
	}
}
