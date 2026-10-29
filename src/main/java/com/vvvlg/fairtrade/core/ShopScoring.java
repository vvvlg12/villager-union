package com.vvvlg.fairtrade.core;

/**
 * Converts required-condition results and scored points into a shop tier: 1 a stall (the workstation near a bell),
 * 2 a shop, 3 a store. Tier 2 counts the points of a stall done up (roof, light, sign, the trade's things); tier 3
 * counts everything, the building too (walls, floor...), which only a store needs, so a house a player builds isn't a
 * shop just for being a house; the houses a village is built with are, through a condition that grants the tier. A condition marked "required_for" a tier keeps the shop below that tier while
 * it fails (a store needs its profession's signature items).
 */
public final class ShopScoring {
	public static final int MAX_TIER = 3;

	private ShopScoring() {
	}

	/** Every point counts for every tier, nothing is a must. */
	public static Score score(boolean requiredMet, int points, int maxPoints, int tier2Threshold, int tier3Threshold) {
		return score(requiredMet, points, points, maxPoints, maxPoints, tier2Threshold, tier3Threshold, 0, 0);
	}

	/** No condition grants a tier. */
	public static Score score(boolean requiredMet, int points, int tier2Points, int maxPoints, int maxTier2Points,
		int tier2Threshold, int tier3Threshold, int lockedTier) {
		return score(requiredMet, points, tier2Points, maxPoints, maxTier2Points, tier2Threshold, tier3Threshold, lockedTier, 0);
	}

	/**
	 * @param points       all points earned
	 * @param tier2Points  the points that count towards tier 2
	 * @param lockedTier   the lowest tier a failed "required_for" condition bars, 0 if none
	 * @param grantedTier  the highest tier a met "grants_tier" condition gives whatever the points (a village house is
	 *                     a shop), 0 if none
	 */
	public static Score score(boolean requiredMet, int points, int tier2Points, int maxPoints, int maxTier2Points,
		int tier2Threshold, int tier3Threshold, int lockedTier, int grantedTier) {
		return score(requiredMet, points, tier2Points, maxPoints, maxTier2Points, tier2Threshold, tier3Threshold, lockedTier, grantedTier, 0);
	}

	/**
	 * @param ceilingTier  the highest tier the building may give whatever is in it (a rich village's house built as a
	 *                     stall or a shop: a store is the player's to build), 0 if none
	 */
	public static Score score(boolean requiredMet, int points, int tier2Points, int maxPoints, int maxTier2Points,
		int tier2Threshold, int tier3Threshold, int lockedTier, int grantedTier, int ceilingTier) {
		// A rule with tier 3 below tier 2 would make tier 2 unreachable; treat them as equal instead.
		int tier3 = Math.max(tier2Threshold, tier3Threshold);
		int tier;
		if (!requiredMet) {
			tier = 0;
		} else if (tier2Points < tier2Threshold) {
			tier = 1;
		} else {
			tier = points >= tier3 ? 3 : 2;
		}

		int earned = tier;
		if (requiredMet) {
			tier = Math.max(tier, grantedTier);
		}

		if (lockedTier > 0) {
			tier = Math.min(tier, lockedTier - 1);
			earned = Math.min(earned, lockedTier - 1);
		}

		if (ceilingTier > 0) {
			tier = Math.min(tier, ceilingTier);
			earned = Math.min(earned, ceilingTier);
		}

		return new Score(tier, points, tier2Points, maxPoints, maxTier2Points, tier2Threshold, tier3, lockedTier, grantedTier, earned, ceilingTier);
	}

	/**
	 * @param tier            0 (not a shop) to 3
	 * @param points          points earned by scored conditions (counted even when tier is 0)
	 * @param tier2Points     the part of them that counts towards tier 2
	 * @param maxPoints       points available in the rule
	 * @param maxTier2Points  points available towards tier 2
	 * @param tier2Threshold  points needed for tier 2
	 * @param tier3Threshold  points needed for tier 3
	 * @param lockedTier      the lowest tier a failed "required_for" condition bars, 0 if none
	 * @param grantedTier     the tier a met "grants_tier" condition gives, 0 if none
	 * @param earnedTier      the tier the points and musts give alone, without a granted one: what was built for the
	 *                        shop, not the village house it stands in
	 * @param ceilingTier     the highest tier the building may give, 0 if none
	 */
	public record Score(int tier, int points, int tier2Points, int maxPoints, int maxTier2Points, int tier2Threshold, int tier3Threshold,
		int lockedTier, int grantedTier, int earnedTier, int ceilingTier) {
		/** Whether the shop owes its tier to a condition that grants it (a village house) rather than to what is built. */
		public boolean grantedOnly() {
			return this.tier > this.earnedTier;
		}

		/** Whether the building's ceiling holds the shop where it is. */
		public boolean atCeiling() {
			return this.ceilingTier > 0 && this.tier >= this.ceilingTier;
		}

		/** Next tier to aim for, or -1 when already at the top (of the tiers, or of what the building allows). */
		public int nextTier() {
			return this.tier >= MAX_TIER || this.atCeiling() ? -1 : this.tier + 1;
		}

		/** Points still missing for the next tier; 0 for tier 0 (requirements, not points, are missing) and tier 3. */
		public int pointsToNextTier() {
			if (this.atCeiling()) {
				return 0;
			}

			return switch (this.tier) {
				case 1 -> Math.max(0, this.tier2Threshold - this.tier2Points);
				case 2 -> Math.max(0, this.tier3Threshold - this.points);
				default -> 0;
			};
		}

		/** Whether the next tier also needs conditions marked "required_for" it that fail now. */
		public boolean nextTierLocked() {
			return this.lockedTier > 0 && this.nextTier() >= this.lockedTier;
		}

		/** Whether the next tier can be reached at all with the points this rule offers. */
		public boolean nextTierReachable() {
			if (this.atCeiling()) {
				return false;
			}

			return switch (this.tier) {
				case 0 -> true;
				case 1 -> this.maxTier2Points >= this.tier2Threshold;
				case 2 -> this.maxPoints >= this.tier3Threshold;
				default -> false;
			};
		}
	}
}
