package com.vvvlg.fairtrade.core;

import java.util.EnumSet;
import java.util.Set;

/** Turns observed facts into a trader state and a price multiplier. */
public final class StateResolver {
	private StateResolver() {
	}

	public static TraderAssessment resolve(TraderFacts facts, PricingSettings settings) {
		EnumSet<TraderState> penalties = EnumSet.noneOf(TraderState.class);
		if (facts.inVehicle()) {
			penalties.add(TraderState.IN_VEHICLE);
		}

		if (facts.confined()) {
			penalties.add(TraderState.CONFINED);
		}

		if (!facts.hasShop()) {
			penalties.add(TraderState.NO_SHOP);
		}

		if (!facts.workHours()) {
			penalties.add(TraderState.OFF_HOURS);
		}

		// AWAY only makes sense for a valid shop during working hours.
		if (facts.hasShop() && facts.workHours() && !facts.atShop()) {
			penalties.add(TraderState.AWAY);
		}

		if (penalties.isEmpty()) {
			int tier = Math.max(1, facts.shopTier());
			int priced = Math.clamp(facts.pricedTier(), 1, tier);
			return new TraderAssessment(TraderState.AT_SHOP, penalties, settings.tierBonus(priced), false, tier, priced);
		}

		// EnumSet iterates in declaration order, which is worst-first.
		TraderState primary = penalties.iterator().next();
		boolean refused = penalties.contains(TraderState.IN_VEHICLE) && settings.vehicleBehavior() == VehicleBehavior.REFUSE;
		return new TraderAssessment(primary, penalties, combine(penalties, settings), refused, facts.shopTier(), facts.pricedTier());
	}

	static double combine(Set<TraderState> penalties, PricingSettings settings) {
		if (settings.combineMode() == CombineMode.MULTIPLY) {
			double product = 1.0;
			for (TraderState state : penalties) {
				product *= settings.penalty(state);
			}

			return Math.min(product, settings.multiplyCap());
		}

		double max = 1.0;
		for (TraderState state : penalties) {
			max = Math.max(max, settings.penalty(state));
		}

		return max;
	}
}
