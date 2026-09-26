package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExperienceMathTest {
	@Test
	void wholeResultsNeedNoRandomness() {
		assertEquals(3, ExperienceMath.scale(2, 1.5, 0.0));
		assertEquals(3, ExperienceMath.scale(2, 1.5, 0.99));
		assertEquals(15, ExperienceMath.scale(10, 1.5, 0.5));
		assertEquals(10, ExperienceMath.scale(10, 1.0, 0.0));
	}

	@Test
	void fractionIsPaidOutWithMatchingProbability() {
		// 1 * 1.25 = 1.25: one extra point for rolls below 0.25
		assertEquals(2, ExperienceMath.scale(1, 1.25, 0.1));
		assertEquals(1, ExperienceMath.scale(1, 1.25, 0.3));
		// 5 * 1.25 = 6.25
		assertEquals(7, ExperienceMath.scale(5, 1.25, 0.2));
		assertEquals(6, ExperienceMath.scale(5, 1.25, 0.25));
	}

	@Test
	void averageMatchesTheMultiplier() {
		int steps = 10_000;
		long total = 0;
		for (int i = 0; i < steps; i++) {
			total += ExperienceMath.scale(1, 1.25, (i + 0.5) / steps);
		}

		assertEquals(1.25, total / (double) steps, 1.0E-3);
	}

	@Test
	void invalidInputsLeaveExperienceUnchanged() {
		assertEquals(0, ExperienceMath.scale(0, 1.5, 0.0));
		assertEquals(5, ExperienceMath.scale(5, Double.NaN, 0.0));
		assertEquals(5, ExperienceMath.scale(5, -1.0, 0.0));
	}
}
