package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ShopScoringTest {
	@Test
	void missingRequirementMeansTierZero() {
		ShopScoring.Score s = ShopScoring.score(false, 7, 8, 3, 6);
		assertEquals(0, s.tier());
		assertEquals(7, s.points());
		assertEquals(1, s.nextTier());
		assertEquals(0, s.pointsToNextTier());
	}

	@Test
	void tiersByThreshold() {
		assertEquals(1, ShopScoring.score(true, 0, 8, 3, 6).tier());
		assertEquals(1, ShopScoring.score(true, 2, 8, 3, 6).tier());
		assertEquals(2, ShopScoring.score(true, 3, 8, 3, 6).tier());
		assertEquals(2, ShopScoring.score(true, 5, 8, 3, 6).tier());
		assertEquals(3, ShopScoring.score(true, 6, 8, 3, 6).tier());
		assertEquals(3, ShopScoring.score(true, 8, 8, 3, 6).tier());
	}

	@Test
	void pointsToNextTier() {
		assertEquals(2, ShopScoring.score(true, 1, 8, 3, 6).pointsToNextTier());
		assertEquals(1, ShopScoring.score(true, 5, 8, 3, 6).pointsToNextTier());
		ShopScoring.Score top = ShopScoring.score(true, 7, 8, 3, 6);
		assertEquals(-1, top.nextTier());
		assertEquals(0, top.pointsToNextTier());
		assertFalse(top.nextTierReachable());
	}

	@Test
	void unreachableTier() {
		ShopScoring.Score s = ShopScoring.score(true, 4, 4, 2, 6);
		assertEquals(2, s.tier());
		assertFalse(s.nextTierReachable());
		assertTrue(ShopScoring.score(true, 0, 4, 2, 4).nextTierReachable());
	}

	@Test
	void invertedThresholdsAreNormalized() {
		ShopScoring.Score s = ShopScoring.score(true, 4, 8, 5, 3);
		assertEquals(1, s.tier());
		assertEquals(5, s.tier3Threshold());
		assertEquals(3, ShopScoring.score(true, 5, 8, 5, 3).tier());
	}
}
