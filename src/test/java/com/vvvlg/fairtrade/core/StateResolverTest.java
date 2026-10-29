package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;

import org.junit.jupiter.api.Test;

class StateResolverTest {
	private static final double EPS = 1.0E-9;
	private static final PricingSettings DEFAULTS = PricingSettings.DEFAULTS;

	private static TraderFacts facts(boolean vehicle, boolean confined, boolean hasShop, int tier, boolean work, boolean atShop) {
		return new TraderFacts(vehicle, confined, hasShop, tier, work, atShop);
	}

	private static PricingSettings with(CombineMode mode, double cap, VehicleBehavior vehicle) {
		PricingSettings d = DEFAULTS;
		return new PricingSettings(d.inVehicle(), d.confined(), d.noShop(), d.offHours(), d.away(), d.tier1(), d.tier2(), d.tier3(), mode, cap, vehicle);
	}

	@Test
	void goodShopUsesTierBonus() {
		for (int tier = 1; tier <= 3; tier++) {
			TraderAssessment a = StateResolver.resolve(facts(false, false, true, tier, true, true), DEFAULTS);
			assertEquals(TraderState.AT_SHOP, a.primary());
			assertTrue(a.penalties().isEmpty());
			assertFalse(a.refused());
			assertEquals(tier, a.shopTier());
			assertEquals(DEFAULTS.tierBonus(tier), a.multiplier(), EPS);
		}

		assertEquals(0.9, StateResolver.resolve(facts(false, false, true, 3, true, true), DEFAULTS).multiplier(), EPS);
	}

	/** A shop only through its village house: the tier stays (the experience goes by it), the price is a stall's. */
	@Test
	void villageHouseShopGetsTheBuiltTiersDiscount() {
		TraderAssessment house = StateResolver.resolve(new TraderFacts(false, false, true, 2, true, true, 1), DEFAULTS);
		assertEquals(2, house.shopTier());
		assertEquals(1, house.pricedTier());
		assertEquals(DEFAULTS.tierBonus(1), house.multiplier(), EPS);
		assertTrue(house.villageHousePrice());

		TraderAssessment built = StateResolver.resolve(new TraderFacts(false, false, true, 2, true, true, 2), DEFAULTS);
		assertEquals(DEFAULTS.tierBonus(2), built.multiplier(), EPS);
		assertFalse(built.villageHousePrice());

		// Away from the shop there is no discount to miss; a priced tier above the shop's never counts.
		assertFalse(StateResolver.resolve(new TraderFacts(false, false, true, 2, true, false, 1), DEFAULTS).villageHousePrice());
		assertEquals(DEFAULTS.tierBonus(2), StateResolver.resolve(new TraderFacts(false, false, true, 2, true, true, 3), DEFAULTS).multiplier(), EPS);
	}

	@Test
	void vehicleRefusesByDefault() {
		TraderAssessment a = StateResolver.resolve(facts(true, false, true, 3, true, true), DEFAULTS);
		assertEquals(TraderState.IN_VEHICLE, a.primary());
		assertTrue(a.refused());
	}

	@Test
	void vehiclePenaltyModeTradesAtVehicleMultiplier() {
		TraderAssessment a = StateResolver.resolve(facts(true, false, true, 3, true, true), with(CombineMode.MAX, 3.0, VehicleBehavior.PENALTY));
		assertEquals(TraderState.IN_VEHICLE, a.primary());
		assertFalse(a.refused());
		assertEquals(3.0, a.multiplier(), EPS);
	}

	@Test
	void singlePenalties() {
		assertState(facts(false, true, true, 2, true, true), TraderState.CONFINED, 2.0);
		assertState(facts(false, false, false, 0, true, false), TraderState.NO_SHOP, 1.5);
		assertState(facts(false, false, true, 1, false, true), TraderState.OFF_HOURS, 1.5);
		assertState(facts(false, false, true, 1, true, false), TraderState.AWAY, 1.25);
	}

	@Test
	void awayRequiresValidShopAndWorkHours() {
		TraderAssessment noShop = StateResolver.resolve(facts(false, false, false, 0, true, false), DEFAULTS);
		assertEquals(EnumSet.of(TraderState.NO_SHOP), noShop.penalties());

		TraderAssessment offHours = StateResolver.resolve(facts(false, false, true, 1, false, false), DEFAULTS);
		assertEquals(EnumSet.of(TraderState.OFF_HOURS), offHours.penalties());
	}

	@Test
	void worstStateIsPrimary() {
		TraderAssessment a = StateResolver.resolve(facts(false, true, false, 0, false, false), DEFAULTS);
		assertEquals(TraderState.CONFINED, a.primary());
		assertEquals(EnumSet.of(TraderState.CONFINED, TraderState.NO_SHOP, TraderState.OFF_HOURS), a.penalties());

		TraderAssessment b = StateResolver.resolve(facts(false, false, false, 0, false, false), DEFAULTS);
		assertEquals(TraderState.NO_SHOP, b.primary());
	}

	@Test
	void maxModeTakesLargestPenalty() {
		TraderAssessment a = StateResolver.resolve(facts(false, true, false, 0, false, false), DEFAULTS);
		assertEquals(2.0, a.multiplier(), EPS);
	}

	@Test
	void multiplyModeMultipliesAndCaps() {
		PricingSettings multiply = with(CombineMode.MULTIPLY, 3.0, VehicleBehavior.REFUSE);
		// 1.5 * 1.5 = 2.25, under the cap
		assertEquals(2.25, StateResolver.resolve(facts(false, false, false, 0, false, false), multiply).multiplier(), EPS);
		// 2.0 * 1.5 * 1.5 = 4.5, capped to 3.0
		assertEquals(3.0, StateResolver.resolve(facts(false, true, false, 0, false, false), multiply).multiplier(), EPS);
	}

	@Test
	void tierZeroOrMissingTierCountsAsTierOneWhenAtShop() {
		TraderAssessment a = StateResolver.resolve(facts(false, false, true, 0, true, true), DEFAULTS);
		assertEquals(TraderState.AT_SHOP, a.primary());
		assertEquals(1, a.shopTier());
		assertEquals(1.0, a.multiplier(), EPS);
	}

	@Test
	void wandererOnlyCaresAboutVehicleAndConfinement() {
		assertEquals(TraderState.AT_SHOP, StateResolver.resolve(TraderFacts.wanderer(false, false), DEFAULTS).primary());
		assertEquals(TraderState.CONFINED, StateResolver.resolve(TraderFacts.wanderer(false, true), DEFAULTS).primary());
		assertTrue(StateResolver.resolve(TraderFacts.wanderer(true, false), DEFAULTS).refused());
	}

	private static void assertState(TraderFacts facts, TraderState expected, double multiplier) {
		TraderAssessment a = StateResolver.resolve(facts, DEFAULTS);
		assertEquals(expected, a.primary());
		assertEquals(EnumSet.of(expected), a.penalties());
		assertFalse(a.refused());
		assertEquals(multiplier, a.multiplier(), EPS);
	}
}
