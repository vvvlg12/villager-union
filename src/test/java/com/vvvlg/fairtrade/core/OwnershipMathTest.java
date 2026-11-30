package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.core.OwnershipMath.Rule;
import com.vvvlg.fairtrade.core.OwnershipMath.Solo;
import com.vvvlg.fairtrade.core.OwnershipMath.Verdict;
import com.vvvlg.fairtrade.core.TrustMath.Step;

import org.junit.jupiter.api.Test;

class OwnershipMathTest {
	private static Rule rule(boolean solo, Solo mode) {
		return new Rule(true, solo, mode, Step.ONE_OF_US, 60.0, Step.ACQUAINTANCE);
	}

	@Test
	void aServerAsksForTheStepTheTrustAndTheElder() {
		Rule server = rule(false, Solo.EASY);
		assertEquals(Verdict.NEEDS_TRUST, OwnershipMath.claim(server, 5, Step.REGULAR, 40.0, true, true));
		// One of us, but below the trust asked for.
		assertEquals(Verdict.NEEDS_TRUST, OwnershipMath.claim(server, 5, Step.ONE_OF_US, 55.0, true, true));
		assertEquals(Verdict.NEEDS_ELDER, OwnershipMath.claim(server, 5, Step.ONE_OF_US, 61.0, true, false));
		assertEquals(Verdict.ALLOWED, OwnershipMath.claim(server, 5, Step.ONE_OF_US, 61.0, true, true));
		assertEquals(Verdict.ALLOWED, OwnershipMath.claim(server, 5, Step.KEEPER, 80.0, false, false));
	}

	@Test
	void aBellWithNoVillagersIsTheFoundersAtOnce() {
		assertEquals(Verdict.ALLOWED, OwnershipMath.claim(rule(false, Solo.FULL), 0, Step.STRANGER, 0.0, false, false));
	}

	@Test
	void singlePlayerFollowsItsSetting() {
		assertEquals(Verdict.ALLOWED, OwnershipMath.claim(rule(true, Solo.OFF), 5, Step.STRANGER, 0.0, true, false));
		assertEquals(Verdict.NEEDS_TRUST, OwnershipMath.claim(rule(true, Solo.EASY), 5, Step.STRANGER, 0.0, true, true));
		// EASY: an acquaintance, no elder needed.
		assertEquals(Verdict.ALLOWED, OwnershipMath.claim(rule(true, Solo.EASY), 5, Step.ACQUAINTANCE, 12.0, true, false));
		assertEquals(Verdict.NEEDS_TRUST, OwnershipMath.claim(rule(true, Solo.FULL), 5, Step.ACQUAINTANCE, 12.0, true, true));
		// Off altogether: the old rule.
		assertEquals(Verdict.ALLOWED, OwnershipMath.claim(new Rule(false, false, Solo.FULL, Step.ONE_OF_US, 60.0, Step.ACQUAINTANCE), 5, Step.OUTCAST,
			-50.0, true, false));
	}

	@Test
	void aVillageBellIsBrokenOnlyByItsOwn() {
		Rule server = rule(false, Solo.EASY);
		assertFalse(OwnershipMath.mayBreak(server, true, 4, Step.REGULAR));
		assertTrue(OwnershipMath.mayBreak(server, true, 4, Step.ONE_OF_US));
		assertTrue(OwnershipMath.mayBreak(server, false, 4, Step.STRANGER));
		assertTrue(OwnershipMath.mayBreak(server, true, 0, Step.STRANGER));
		assertTrue(OwnershipMath.mayBreak(rule(true, Solo.EASY), true, 4, Step.ACQUAINTANCE));
		assertTrue(OwnershipMath.mayBreak(rule(true, Solo.OFF), true, 4, Step.OUTCAST));
	}
}
