package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.core.TraderAssessment;

/**
 * What the mod applied to the trade that is currently open with a merchant.
 * Lives only in memory; it ends when the merchant's trading player is cleared.
 */
public record TradeSession(TraderAssessment assessment) {
	public double multiplier() {
		return this.assessment.multiplier();
	}

	public boolean refused() {
		return this.assessment.refused();
	}
}
