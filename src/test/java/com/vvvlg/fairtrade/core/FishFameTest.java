package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FishFameTest {
	@Test
	void aSongEarnsMoreWithDancersTheHitAndTheFestival() {
		assertEquals(1, FishFame.gain(1, 2, 0, false, 2.0, false, 3.0));
		assertEquals(7, FishFame.gain(1, 2, 3, false, 2.0, false, 3.0));
		assertEquals(14, FishFame.gain(1, 2, 3, true, 2.0, false, 3.0));
		assertEquals(42, FishFame.gain(1, 2, 3, true, 2.0, true, 3.0));
		assertEquals(1, FishFame.gain(1, 2, -5, false, 0.1, false, 0.1), "a multiplier under one never takes fame away");
	}

	@Test
	void ranksGrowWithTheSquareRootOfFame() {
		assertEquals(0, FishFame.rank(0, 30));
		assertEquals(0, FishFame.rank(29, 30));
		assertEquals(1, FishFame.rank(30, 30));
		assertEquals(2, FishFame.rank(120, 30));
		assertEquals(3, FishFame.rank(270, 30));
		assertEquals(FishFame.MAX_RANK, FishFame.rank(480, 30));
		assertEquals(FishFame.MAX_RANK, FishFame.rank(100000, 30), "no rank beyond the last");
		assertEquals(0, FishFame.rank(500, 0), "a step of zero turns ranks off");
	}

	@Test
	void aRankStartsWhereItsFameDoes() {
		for (int rank = 0; rank <= FishFame.MAX_RANK; rank++) {
			assertEquals(rank, FishFame.rank(FishFame.fameFor(rank, 25), 25));
		}

		assertTrue(FishFame.fameFor(2, 25) > FishFame.fameFor(1, 25));
	}

	@Test
	void aStarDrawsItsAudienceFromFarther() {
		assertEquals(1.0, FishFame.reach(0, 0.25));
		assertEquals(2.0, FishFame.reach(4, 0.25));
		assertEquals(1.0, FishFame.reach(3, -1.0));
	}
}
