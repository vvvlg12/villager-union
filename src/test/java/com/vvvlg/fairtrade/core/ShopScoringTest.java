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

	/** A failed "must for tier 3" condition keeps a shop with store points at tier 2, and says so. */
	@Test
	void missingSignatureLocksTheStore() {
		ShopScoring.Score locked = ShopScoring.score(true, 14, 7, 16, 8, 5, 13, 3);
		assertEquals(2, locked.tier());
		assertEquals(0, locked.pointsToNextTier());
		assertTrue(locked.nextTierLocked());
		assertTrue(locked.nextTierReachable());

		ShopScoring.Score stall = ShopScoring.score(true, 2, 2, 16, 8, 5, 13, 3);
		assertEquals(1, stall.tier());
		assertFalse(stall.nextTierLocked());

		assertEquals(3, ShopScoring.score(true, 14, 7, 16, 8, 5, 13, 0).tier());
		assertEquals(0, ShopScoring.score(false, 14, 7, 16, 8, 5, 13, 3).tier());
	}

	/**
	 * Walls, floor and windows count for a store only: an ordinary house with a bare workstation (all its points from
	 * the building) stays a stall, and a store still needs the stall's own points.
	 */
	@Test
	void buildingPointsCountForTheStoreOnly() {
		ShopScoring.Score house = ShopScoring.score(true, 8, 0, 16, 8, 5, 13, 0);
		assertEquals(1, house.tier());
		assertEquals(5, house.pointsToNextTier());

		ShopScoring.Score shop = ShopScoring.score(true, 11, 6, 16, 8, 5, 13, 0);
		assertEquals(2, shop.tier());
		assertEquals(2, shop.pointsToNextTier());

		assertEquals(1, ShopScoring.score(true, 13, 4, 16, 8, 5, 13, 0).tier());
		assertFalse(ShopScoring.score(true, 0, 0, 16, 4, 5, 13, 0).nextTierReachable());
	}

	@Test
	void aRichVillageHouseCanGrantAShop() {
		// A tier-marked rich house grants a tier; an ordinary house has no grant.
		assertEquals(1, ShopScoring.score(true, 1, 1, 16, 8, 5, 13, 0, 0).tier());
		assertEquals(2, ShopScoring.score(true, 1, 1, 16, 8, 5, 13, 0, 2).tier());
		assertEquals(3, ShopScoring.score(true, 14, 8, 16, 8, 5, 13, 0, 2).tier());
		assertEquals(0, ShopScoring.score(false, 1, 1, 16, 8, 5, 13, 0, 2).tier());
		assertEquals(1, ShopScoring.score(true, 1, 1, 16, 8, 5, 13, 2, 2).tier());
	}

	/** The tier built for the shop, without the village house: what its discount goes by. */
	@Test
	void earnedTierLeavesTheVillageHouseOut() {
		ShopScoring.Score house = ShopScoring.score(true, 1, 1, 16, 8, 5, 13, 0, 2);
		assertEquals(2, house.tier());
		assertEquals(1, house.earnedTier());
		assertTrue(house.grantedOnly());

		// Done up by the player to a shop or a store, it is earned: the house adds nothing.
		ShopScoring.Score built = ShopScoring.score(true, 7, 6, 16, 8, 5, 13, 0, 2);
		assertEquals(2, built.earnedTier());
		assertFalse(built.grantedOnly());
		ShopScoring.Score store = ShopScoring.score(true, 14, 8, 16, 8, 5, 13, 0, 2);
		assertEquals(3, store.earnedTier());
		assertFalse(store.grantedOnly());

		// A lock holds the earned tier down as well; no grant means earned is the tier.
		assertEquals(2, ShopScoring.score(true, 14, 8, 16, 8, 5, 13, 3, 2).earnedTier());
		assertEquals(0, ShopScoring.score(false, 1, 1, 16, 8, 5, 13, 0, 2).earnedTier());
		ShopScoring.Score plain = ShopScoring.score(true, 7, 6, 16, 8, 5, 13, 0);
		assertEquals(plain.tier(), plain.earnedTier());
	}

	/** A rich village's house built as a stall or a shop holds its shop there, however much is in it. */
	@Test
	void ceilingHoldsTheTierDown() {
		ShopScoring.Score stall = ShopScoring.score(true, 14, 8, 16, 8, 5, 13, 0, 2, 1);
		assertEquals(1, stall.tier());
		assertEquals(1, stall.earnedTier());
		assertTrue(stall.atCeiling());
		assertEquals(-1, stall.nextTier());
		assertEquals(0, stall.pointsToNextTier());
		assertFalse(stall.nextTierReachable());

		ShopScoring.Score shop = ShopScoring.score(true, 14, 8, 16, 8, 5, 13, 0, 0, 2);
		assertEquals(2, shop.tier());
		assertTrue(shop.atCeiling());

		// Below its ceiling a shop climbs as any other; a ceiling raises nothing.
		ShopScoring.Score bare = ShopScoring.score(true, 1, 1, 16, 8, 5, 13, 0, 0, 2);
		assertEquals(1, bare.tier());
		assertFalse(bare.atCeiling());
		assertEquals(2, bare.nextTier());
		assertEquals(0, ShopScoring.score(false, 14, 8, 16, 8, 5, 13, 0, 0, 2).tier());
	}

	@Test
	void invertedThresholdsAreNormalized() {
		ShopScoring.Score s = ShopScoring.score(true, 4, 8, 5, 3);
		assertEquals(1, s.tier());
		assertEquals(5, s.tier3Threshold());
		assertEquals(3, ShopScoring.score(true, 5, 8, 5, 3).tier());
	}
}
