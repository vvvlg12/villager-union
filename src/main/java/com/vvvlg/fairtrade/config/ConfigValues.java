package com.vvvlg.fairtrade.config;

import com.vvvlg.fairtrade.core.VehicleBehavior;

import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * How the settings screen shows numbers people think of as percentages, and the price presets. The file keeps
 * multipliers (1.25) and chances (0.35); the screen shows "+25%" and "35%".
 */
public final class ConfigValues {
	/** Price and experience multipliers, shown as a change: 1.25 is "+25%", 0.9 is "-10%". */
	private static final Set<String> MULTIPLIERS = Set.of(
		"pricing.multiply_cap", "pricing.min_multiplier", "pricing.max_multiplier",
		"pricing.multipliers.in_vehicle", "pricing.multipliers.confined", "pricing.multipliers.no_shop",
		"pricing.multipliers.off_hours", "pricing.multipliers.away",
		"pricing.tier_bonus.tier1", "pricing.tier_bonus.tier2", "pricing.tier_bonus.tier3",
		"experience.tier1", "experience.tier2", "experience.tier3",
		"laws.tired_price", "laws.exhausted_price", "laws.content_price",
		"leisure.bored_price", "leisure.gloomy_price", "calendar.market_price", "calendar.night_shift_price",
		"market.deficit_price", "market.surplus_price", "market.need_price"
	);
	/** Chances and shares from 0 to 1, shown as 0% to 100%. */
	private static final Set<String> CHANCES = Set.of("laws.confused_offer_chance", "laws.lose_job_chance", "laws.death_chance",
		"leisure.gloomy_recovery", "affinity.off_shop_factor", "pricing.price_floor", "pricing.price_floor_mistreated", "pricing.repeat_cure_markup",
		"calendar.wandering_trader_chance",
		"shops.rival_discount", "shops.max_rival_discount", "fish.low_battery", "fish.golden_chance");

	private ConfigValues() {
	}

	public enum Kind {
		NUMBER,
		MULTIPLIER,
		CHANCE
	}

	public enum Preset {
		/** Small penalties; a villager in a boat trades at double price instead of refusing. */
		SOFT,
		/** The defaults. */
		STANDARD,
		/** Big penalties and a bigger reward for a good shop. */
		STRICT
	}

	public static Kind kind(String key) {
		if (MULTIPLIERS.contains(key)) {
			return Kind.MULTIPLIER;
		}

		return CHANCES.contains(key) ? Kind.CHANCE : Kind.NUMBER;
	}

	public static String format(Kind kind, double value) {
		return switch (kind) {
			case MULTIPLIER -> signed(round((value - 1.0) * 100.0)) + "%";
			case CHANCE -> plain(round(value * 100.0)) + "%";
			case NUMBER -> plain(value);
		};
	}

	/** The value typed into the screen, as stored in the file; null if it isn't a number. */
	public static @Nullable Double parse(Kind kind, String text) {
		String cleaned = text.trim().replace(',', '.').replace(" ", "");
		if (kind != Kind.NUMBER && cleaned.endsWith("%")) {
			cleaned = cleaned.substring(0, cleaned.length() - 1);
		}

		if (cleaned.startsWith("+")) {
			cleaned = cleaned.substring(1);
		}

		double number;
		try {
			number = Double.parseDouble(cleaned);
		} catch (NumberFormatException e) {
			return null;
		}

		if (!Double.isFinite(number)) {
			return null;
		}

		return switch (kind) {
			case MULTIPLIER -> 1.0 + number / 100.0;
			case CHANCE -> number / 100.0;
			case NUMBER -> number;
		};
	}

	/**
	 * Sets what a preset is about: the price changes, the price floor and how hard the villagers' union is (how soon it
	 * rallies, what the offences count, the payoff, the boycott, when the picketers break a cell open and the golem
	 * comes). What is switched on or off, and everything else, stays as it is.
	 */
	public static void apply(FairTradeConfig config, Preset preset) {
		FairTradeConfig.Pricing pricing = config.pricing;
		FairTradeConfig.Multipliers m = new FairTradeConfig.Multipliers();
		FairTradeConfig.TierBonus t = new FairTradeConfig.TierBonus();
		FairTradeConfig.Pricing floors = new FairTradeConfig.Pricing();
		FairTradeConfig.Rallies union = new FairTradeConfig.Rallies();
		pricing.inVehicleBehavior = VehicleBehavior.REFUSE;
		switch (preset) {
			case SOFT -> {
				m.inVehicle = 2.0;
				m.confined = 1.5;
				m.noShop = 1.2;
				m.offHours = 1.2;
				m.away = 1.1;
				pricing.inVehicleBehavior = VehicleBehavior.PENALTY;
				floors.priceFloor = 0.2;
				floors.priceFloorMistreated = 0.4;
				union.prisonerPoints = 2;
				union.killingPoints = 4;
				union.homePoints = 1;
				union.threshold = 15;
				union.forgivePerDay = 2;
				union.payoff = 8;
				union.boycottAfter = 4;
				union.boycottDays = 2;
				union.jailbreakAfter = 2;
				union.golemAfter = 3;
			}
			case STANDARD -> {
			}
			case STRICT -> {
				m.inVehicle = 3.0;
				m.confined = 3.0;
				m.noShop = 2.0;
				m.offHours = 2.0;
				m.away = 1.5;
				t.tier2 = 0.9;
				t.tier3 = 0.8;
				floors.priceFloor = 0.4;
				floors.priceFloorMistreated = 0.7;
				union.prisonerPoints = 4;
				union.killingPoints = 8;
				union.overworkPoints = 4;
				union.childPoints = 8;
				union.hitPoints = 2;
				union.homePoints = 3;
				union.threshold = 8;
				union.payoff = 24;
				union.boycottAfter = 2;
				union.boycottDays = 5;
				union.golemAfter = 1;
			}
		}

		pricing.multipliers = m;
		pricing.tierBonus = t;
		pricing.priceFloor = floors.priceFloor;
		pricing.priceFloorMistreated = floors.priceFloorMistreated;
		FairTradeConfig.Rallies rallies = config.rallies;
		rallies.prisonerPoints = union.prisonerPoints;
		rallies.killingPoints = union.killingPoints;
		rallies.overworkPoints = union.overworkPoints;
		rallies.childPoints = union.childPoints;
		rallies.hitPoints = union.hitPoints;
		rallies.homePoints = union.homePoints;
		rallies.threshold = union.threshold;
		rallies.forgivePerDay = union.forgivePerDay;
		rallies.payoff = union.payoff;
		rallies.boycottAfter = union.boycottAfter;
		rallies.boycottDays = union.boycottDays;
		rallies.jailbreakAfter = union.jailbreakAfter;
		rallies.golemAfter = union.golemAfter;
	}

	private static double round(double value) {
		return Math.round(value * 10.0) / 10.0;
	}

	private static String signed(double value) {
		return (value > 0 ? "+" : "") + plain(value);
	}

	/** 25.0 as "25", 12.5 as "12.5". */
	private static String plain(double value) {
		return value == Math.rint(value) && Math.abs(value) < 1.0E15 ? String.valueOf((long) value) : String.format(Locale.ROOT, "%s", value);
	}
}
