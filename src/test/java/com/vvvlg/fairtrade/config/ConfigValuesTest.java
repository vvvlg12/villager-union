package com.vvvlg.fairtrade.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.vvvlg.fairtrade.config.ConfigValues.Kind;
import com.vvvlg.fairtrade.config.ConfigValues.Preset;
import com.vvvlg.fairtrade.core.VehicleBehavior;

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
	void presetsTouchOnlyPrices() {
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
}
