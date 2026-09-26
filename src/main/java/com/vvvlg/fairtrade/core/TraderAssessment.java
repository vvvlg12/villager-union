package com.vvvlg.fairtrade.core;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Result of evaluating a trader when a trade starts.
 *
 * @param primary    worst active state, or AT_SHOP when no penalty applies
 * @param penalties  all active penalty states (empty when AT_SHOP)
 * @param multiplier price multiplier applied to the base price of every offer
 * @param refused    the trader refuses to trade at all
 * @param shopTier   tier of the trader's shop, 0 when there is none
 */
public record TraderAssessment(TraderState primary, Set<TraderState> penalties, double multiplier, boolean refused, int shopTier) {
	public TraderAssessment {
		penalties = penalties.isEmpty()
			? Collections.unmodifiableSet(EnumSet.noneOf(TraderState.class))
			: Collections.unmodifiableSet(EnumSet.copyOf(penalties));
	}

	public boolean atShop() {
		return this.primary == TraderState.AT_SHOP;
	}
}
