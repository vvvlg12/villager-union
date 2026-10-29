package com.vvvlg.fairtrade.core;

/**
 * Everything observed about a trader at the moment a trade starts.
 *
 * @param inVehicle  the trader rides any entity (boat, minecart, ...)
 * @param confined   the flood fill around the trader found fewer free cells than required
 * @param hasShop    the trader has a job site that passes all required shop conditions (tier >= 1)
 * @param shopTier   tier of that shop, 0 when there is none; the villager experience goes by it
 * @param workHours  the trader's schedule says WORK right now
 * @param atShop     the trader stands within the at-shop radius of its job site
 * @param pricedTier the tier whose discount the prices get: the shop's tier, or below it when only a village house
 *                   makes it a shop (pricing.village_house_discount off)
 */
public record TraderFacts(boolean inVehicle, boolean confined, boolean hasShop, int shopTier, boolean workHours, boolean atShop, int pricedTier) {
	/** The prices go by the shop's own tier. */
	public TraderFacts(boolean inVehicle, boolean confined, boolean hasShop, int shopTier, boolean workHours, boolean atShop) {
		this(inVehicle, confined, hasShop, shopTier, workHours, atShop, shopTier);
	}

	/** Wandering traders have no shop or schedule: only vehicle and confinement apply to them. */
	public static TraderFacts wanderer(boolean inVehicle, boolean confined) {
		return new TraderFacts(inVehicle, confined, true, 1, true, true);
	}
}
