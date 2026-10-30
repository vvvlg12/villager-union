package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CompetitionMathTest {
	@Test
	void eachRivalTakesItsShareUpToTheCap() {
		assertEquals(1.0, CompetitionMath.multiplier(0, 0.03, 0.1), 1e-9);
		assertEquals(0.97, CompetitionMath.multiplier(1, 0.03, 0.1), 1e-9);
		assertEquals(0.94, CompetitionMath.multiplier(2, 0.03, 0.1), 1e-9);
		assertEquals(0.91, CompetitionMath.multiplier(3, 0.03, 0.1), 1e-9);
		// Four rivals would take 12%: the cap holds it at 10%, and twenty don't take more.
		assertEquals(0.9, CompetitionMath.multiplier(4, 0.03, 0.1), 1e-9);
		assertEquals(0.9, CompetitionMath.multiplier(20, 0.03, 0.1), 1e-9);
		assertEquals(1.0, CompetitionMath.multiplier(-1, 0.03, 0.1), 1e-9);
	}
}
