package com.vvvlg.fairtrade.core;

/** Scaling of the villager experience earned per trade. */
public final class ExperienceMath {
	private static final double EPSILON = 1.0E-9;

	private ExperienceMath() {
	}

	/**
	 * Experience after applying the multiplier. The fractional part becomes one extra point with that
	 * probability, so a x1.25 bonus on a 1 xp trade still pays off on average instead of rounding to nothing.
	 *
	 * @param roll uniform random number in [0, 1)
	 */
	public static int scale(int xp, double multiplier, double roll) {
		if (xp <= 0 || !Double.isFinite(multiplier) || multiplier <= 0.0) {
			return xp;
		}

		double scaled = xp * multiplier;
		int whole = (int) Math.floor(scaled + EPSILON);
		double fraction = scaled - whole;
		return fraction > EPSILON && roll < fraction ? whole + 1 : whole;
	}
}
