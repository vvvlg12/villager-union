package com.vvvlg.fairtrade.core;

/** Price arithmetic shared by the pricing hook and the player feedback. */
public final class PriceMath {
	/** Guards against values like 1.15 - 1.0 = 0.1499999... rounding the wrong way. */
	private static final double EPSILON = 1.0E-9;

	private PriceMath() {
	}

	/**
	 * Change of the first cost of an offer, in items, for the given multiplier.
	 * Computed from the base price and rounded half away from zero, so penalties and discounts
	 * of the same size are symmetric. Vanilla later clamps the final price to [1, max stack size].
	 */
	public static int delta(int baseCount, double multiplier) {
		if (baseCount <= 0 || !Double.isFinite(multiplier) || multiplier <= 0.0) {
			return 0;
		}

		double raw = baseCount * (multiplier - 1.0);
		int magnitude = (int) Math.floor(Math.abs(raw) + 0.5 + EPSILON);
		return raw < 0.0 ? -magnitude : magnitude;
	}

	/** Multiplier as a signed whole percentage: 1.25 is 25, 0.95 is -5. */
	public static int percent(double multiplier) {
		return (int) Math.round((multiplier - 1.0) * 100.0);
	}

	/** Signed percentage text such as "+25%" or "-5%". */
	public static String percentText(double multiplier) {
		int percent = percent(multiplier);
		return (percent > 0 ? "+" : "") + percent + "%";
	}
}
