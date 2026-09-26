package com.vvvlg.fairtrade.core;

/**
 * Pricing parameters, decoupled from the config file so the price logic stays free of Minecraft
 * and file-format concerns.
 */
public record PricingSettings(
	double inVehicle,
	double confined,
	double noShop,
	double offHours,
	double away,
	double tier1,
	double tier2,
	double tier3,
	CombineMode combineMode,
	double multiplyCap,
	VehicleBehavior vehicleBehavior
) {
	public static final PricingSettings DEFAULTS = new PricingSettings(
		3.0, 2.0, 1.5, 1.5, 1.25,
		1.0, 0.95, 0.9,
		CombineMode.MAX, 3.0, VehicleBehavior.REFUSE
	);

	public double penalty(TraderState state) {
		return switch (state) {
			case IN_VEHICLE -> this.inVehicle;
			case CONFINED -> this.confined;
			case NO_SHOP -> this.noShop;
			case OFF_HOURS -> this.offHours;
			case AWAY -> this.away;
			case AT_SHOP -> 1.0;
		};
	}

	/** Multiplier for a villager at a valid shop; tiers below 1 are treated as tier 1. */
	public double tierBonus(int tier) {
		if (tier >= 3) {
			return this.tier3;
		}

		return tier == 2 ? this.tier2 : this.tier1;
	}
}
