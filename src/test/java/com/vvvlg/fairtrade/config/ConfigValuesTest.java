package com.vvvlg.fairtrade.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.config.ConfigValues.Kind;
import com.vvvlg.fairtrade.config.ConfigValues.Preset;
import com.vvvlg.fairtrade.core.VehicleBehavior;

import java.util.List;

import org.junit.jupiter.api.Test;

class ConfigValuesTest {
	private static final double EPS = 1.0E-9;

	@Test
	void multipliersShowAsChanges() {
		assertEquals(Kind.MULTIPLIER, ConfigValues.kind("pricing.multipliers.away"));
		assertEquals("+25%", ConfigValues.format(Kind.MULTIPLIER, 1.25));
		assertEquals("-10%", ConfigValues.format(Kind.MULTIPLIER, 0.9));
		assertEquals("0%", ConfigValues.format(Kind.MULTIPLIER, 1.0));
		assertEquals("+200%", ConfigValues.format(Kind.MULTIPLIER, 3.0));
		assertEquals(1.25, ConfigValues.parse(Kind.MULTIPLIER, "+25%"), EPS);
		assertEquals(1.25, ConfigValues.parse(Kind.MULTIPLIER, "25"), EPS);
		assertEquals(0.875, ConfigValues.parse(Kind.MULTIPLIER, "-12,5 %"), EPS);
	}

	@Test
	void chancesShowAsPercent() {
		assertEquals(Kind.CHANCE, ConfigValues.kind("laws.death_chance"));
		assertEquals("35%", ConfigValues.format(Kind.CHANCE, 0.35));
		assertEquals(0.5, ConfigValues.parse(Kind.CHANCE, "50%"), EPS);
	}

	@Test
	void plainNumbersStayPlain() {
		assertEquals(Kind.NUMBER, ConfigValues.kind("laws.sick_leave_hours"));
		assertEquals("24", ConfigValues.format(Kind.NUMBER, 24.0));
		assertEquals("12.5", ConfigValues.format(Kind.NUMBER, 12.5));
		assertEquals(12.5, ConfigValues.parse(Kind.NUMBER, "12,5"), EPS);
		assertNull(ConfigValues.parse(Kind.NUMBER, "12%"));
		assertNull(ConfigValues.parse(Kind.MULTIPLIER, "lots"));
	}

	@Test
	void presetsSetThePricesAndLeaveTheRest() {
		FairTradeConfig config = new FairTradeConfig();
		config.laws.sickLeaveHours = 10.0;
		ConfigValues.apply(config, Preset.STRICT);
		assertEquals(3.0, config.pricing.multipliers.confined, EPS);
		assertEquals(0.8, config.pricing.tierBonus.tier3, EPS);
		assertEquals(10.0, config.laws.sickLeaveHours, EPS);

		ConfigValues.apply(config, Preset.SOFT);
		assertEquals(VehicleBehavior.PENALTY, config.pricing.inVehicleBehavior);
		assertEquals(1.1, config.pricing.multipliers.away, EPS);

		ConfigValues.apply(config, Preset.STANDARD);
		FairTradeConfig defaults = new FairTradeConfig();
		assertEquals(defaults.pricing.multipliers.confined, config.pricing.multipliers.confined, EPS);
		assertEquals(defaults.pricing.tierBonus.tier3, config.pricing.tierBonus.tier3, EPS);
		assertEquals(VehicleBehavior.REFUSE, config.pricing.inVehicleBehavior);
	}

	/** 0.3.0: the presets set how hard the villagers' union and the price floor are too; never what is switched on. */
	@Test
	void presetsSetHowHardTheUnionIs() {
		FairTradeConfig defaults = new FairTradeConfig();
		FairTradeConfig soft = new FairTradeConfig();
		soft.rallies.petitions = false;
		soft.rallies.chants = false;
		ConfigValues.apply(soft, Preset.SOFT);
		FairTradeConfig strict = new FairTradeConfig();
		ConfigValues.apply(strict, Preset.STRICT);
		FairTradeConfig standard = new FairTradeConfig();
		ConfigValues.apply(strict, Preset.STANDARD);
		ConfigValues.apply(standard, Preset.STRICT);
		ConfigValues.apply(standard, Preset.STANDARD);

		// Softer: later rallies, cheaper to pay off, a lower floor; stricter the other way.
		assertTrue(soft.rallies.threshold > defaults.rallies.threshold);
		assertTrue(soft.rallies.payoff < defaults.rallies.payoff);
		assertTrue(soft.rallies.boycottAfter > defaults.rallies.boycottAfter);
		assertTrue(soft.pricing.priceFloor < defaults.pricing.priceFloor);
		assertTrue(soft.pricing.priceFloorMistreated < defaults.pricing.priceFloorMistreated);
		FairTradeConfig strictAgain = new FairTradeConfig();
		ConfigValues.apply(strictAgain, Preset.STRICT);
		assertTrue(strictAgain.rallies.threshold < defaults.rallies.threshold);
		assertTrue(strictAgain.rallies.payoff > defaults.rallies.payoff);
		assertTrue(strictAgain.rallies.boycottDays > defaults.rallies.boycottDays);
		assertTrue(strictAgain.rallies.killingPoints > defaults.rallies.killingPoints);
		assertTrue(strictAgain.pricing.priceFloor > defaults.pricing.priceFloor);
		// Back to the standard: the defaults.
		for (FairTradeConfig config : List.of(strict, standard)) {
			assertEquals(defaults.rallies.threshold, config.rallies.threshold);
			assertEquals(defaults.rallies.payoff, config.rallies.payoff);
			assertEquals(defaults.rallies.hitPoints, config.rallies.hitPoints);
			assertEquals(defaults.rallies.golemAfter, config.rallies.golemAfter);
			assertEquals(defaults.pricing.priceFloor, config.pricing.priceFloor, EPS);
		}

		// What is switched on stays as it was.
		assertFalse(soft.rallies.petitions);
		assertFalse(soft.rallies.chants);
		assertTrue(soft.rallies.enabled && soft.rallies.thanks && soft.rallies.jailbreak && soft.rallies.golemWarning && soft.rallies.tablet);
	}

	@Test
	void ordersStayInBounds() {
		// Found in the 0.4.2 review: an order of no work days, a deposit over a stack, a finished order given up at once.
		FairTradeConfig config = new FairTradeConfig();
		config.orders.workDays = Double.NaN;
		config.orders.keepDays = -3;
		config.orders.price = 1000;
		config.sanitize();
		assertEquals(0.1, config.orders.workDays, EPS);
		assertEquals(1, config.orders.keepDays);
		assertEquals(128, config.orders.price);
		assertEquals(64, config.orders.deposit());
		assertEquals(64, config.orders.remainder());
		config.orders.price = 0;
		config.sanitize();
		assertEquals(2, config.orders.price);
	}
}
