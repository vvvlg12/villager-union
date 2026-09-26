package com.vvvlg.fairtrade.core;

/**
 * Everything observed about a trader at the moment a trade starts.
 *
 * @param inVehicle  the trader rides any entity (boat, minecart, ...)
 * @param confined   the flood fill around the trader found fewer free cells than required
 * @param hasShop    the trader has a job site that passes all required shop conditions (tier >= 1)
 * @param shopTier   tier of that shop, 0 when there is none
 * @param workHours  the trader's schedule says WORK right now
 * @param atShop     the trader stands within the at-shop radius of its job site
 */
public record TraderFacts(boolean inVehicle, boolean confined, boolean hasShop, int shopTier, boolean workHours, boolean atShop) {
	/** Wandering traders have no shop or schedule: only vehicle and confinement apply to them. */
	public static TraderFacts wanderer(boolean inVehicle, boolean confined) {
		return new TraderFacts(inVehicle, confined, true, 1, true, true);
	}
}
