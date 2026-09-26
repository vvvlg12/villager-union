package com.vvvlg.fairtrade.core;

/** Converts required-condition results and scored points into a shop tier. */
public final class ShopScoring {
	public static final int MAX_TIER = 3;

	private ShopScoring() {
	}

	public static Score score(boolean requiredMet, int points, int maxPoints, int tier2Threshold, int tier3Threshold) {
		// A rule with tier 3 below tier 2 would make tier 2 unreachable; treat them as equal instead.
		int tier3 = Math.max(tier2Threshold, tier3Threshold);
		int tier;
		if (!requiredMet) {
			tier = 0;
		} else if (points >= tier3) {
			tier = 3;
		} else if (points >= tier2Threshold) {
			tier = 2;
		} else {
			tier = 1;
		}

		return new Score(tier, points, maxPoints, tier2Threshold, tier3);
	}

	/**
	 * @param tier            0 (not a shop) to 3
	 * @param points          points earned by scored conditions (counted even when tier is 0)
	 * @param maxPoints       points available in the rule
	 * @param tier2Threshold  points needed for tier 2
	 * @param tier3Threshold  points needed for tier 3
	 */
	public record Score(int tier, int points, int maxPoints, int tier2Threshold, int tier3Threshold) {
		/** Next tier to aim for, or -1 when already at the top. */
		public int nextTier() {
			return this.tier >= MAX_TIER ? -1 : this.tier + 1;
		}

		/** Points still missing for the next tier; 0 for tier 0 (requirements, not points, are missing) and tier 3. */
		public int pointsToNextTier() {
			return switch (this.tier) {
				case 1 -> Math.max(0, this.tier2Threshold - this.points);
				case 2 -> Math.max(0, this.tier3Threshold - this.points);
				default -> 0;
			};
		}

		/** Whether the next tier can be reached at all with the points this rule offers. */
		public boolean nextTierReachable() {
			return switch (this.tier) {
				case 0 -> true;
				case 1 -> this.maxPoints >= this.tier2Threshold;
				case 2 -> this.maxPoints >= this.tier3Threshold;
				default -> false;
			};
		}
	}
}
