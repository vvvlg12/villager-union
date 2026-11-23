package com.vvvlg.fairtrade.contract;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EmploymentTest {
	@Test
	void aContractLapsesWhenTheEmployerStaysAwayLongEnough() {
		assertFalse(ContractMath.lapsed(1000L, 1000L + 13 * 24000L, 14));
		assertTrue(ContractMath.lapsed(1000L, 1000L + 14 * 24000L, 14));
	}

	@Test
	void aContractNeverSeenIsNotLapsedYet() {
		// Old saves have no time: the villager stamps one first, then the countdown starts.
		assertFalse(ContractMath.lapsed(0L, 1_000_000_000L, 14));
	}

	@Test
	void seeingTheEmployerAgainRestartsTheCountdown() {
		assertFalse(ContractMath.lapsed(1000L + 20 * 24000L, 1000L + 21 * 24000L, 14));
	}
}
