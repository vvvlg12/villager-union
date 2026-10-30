package com.vvvlg.fairtrade.core;

/** What rival shops of the same trade at a village's bell do to a shop's prices. */
public final class CompetitionMath {
	private CompetitionMath() {
	}

	/**
	 * The price multiplier: each rival takes {@code perRival} off, all of them together no more than {@code max}.
	 * 1.0 without rivals.
	 */
	public static double multiplier(int rivals, double perRival, double max) {
		return 1.0 - Math.min(Math.max(0, rivals) * perRival, max);
	}
}
