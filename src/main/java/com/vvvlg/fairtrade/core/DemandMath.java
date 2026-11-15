package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Village demand: players buying a lot of one item from a village make it dearer at all its traders. The first
 * free_per_day purchases of a day cost nothing extra; each one after adds step_percent, up to max_percent. The surge
 * cools by max_percent over cool_days, so a full surge is gone cool_days after the buying stops.
 */
public final class DemandMath {
	private DemandMath() {
	}

	/**
	 * @param freePerDay  purchases a day that don't raise the price
	 * @param stepPercent each purchase after those adds this much, in percent
	 * @param maxPercent  the most the price rises, in percent
	 * @param coolDays    days a full surge takes to cool down
	 */
	public record Settings(int freePerDay, double stepPercent, double maxPercent, double coolDays) {
		/** Percent the surge cools a day. */
		public double coolPerDay() {
			return this.coolDays <= 0.0 ? Double.MAX_VALUE : this.maxPercent / this.coolDays;
		}
	}

	/**
	 * One item's demand in one village.
	 *
	 * @param day    the day it was last brought up to
	 * @param bought purchases on that day
	 * @param surge  the price rise now, in percent
	 */
	public record Demand(long day, int bought, double surge) {
		public static final Demand NONE = new Demand(-1L, 0, 0.0);
		public static final Codec<Demand> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.optionalFieldOf("day", -1L).forGetter(Demand::day),
			Codec.INT.optionalFieldOf("bought", 0).forGetter(Demand::bought),
			Codec.DOUBLE.optionalFieldOf("surge", 0.0).forGetter(Demand::surge)
		).apply(i, (format, day, bought, surge) -> new Demand(day, bought, surge)));
	}

	/**
	 * The demand brought up to today: a new day starts its count again, and the surge cools for each day passed. A day
	 * still to come (the clock was set back, before the mod kept its own count of days) is today: the surge cools from
	 * here rather than wait for that day.
	 */
	public static Demand cooled(Demand demand, long today, Settings settings) {
		if (demand.day() == today) {
			return demand;
		}

		if (demand.day() > today) {
			return new Demand(today, 0, demand.surge());
		}

		long days = demand.day() < 0 ? 0 : today - demand.day();
		double surge = Math.max(0.0, demand.surge() - settings.coolPerDay() * days);
		return new Demand(today, 0, surge);
	}

	/** One more purchase today. */
	public static Demand bought(Demand demand, long today, Settings settings) {
		Demand now = cooled(demand, today, settings);
		int bought = now.bought() + 1;
		double surge = bought > settings.freePerDay() ? Math.min(settings.maxPercent(), now.surge() + settings.stepPercent()) : now.surge();
		return new Demand(today, bought, surge);
	}

	/** Price multiplier today: 1 without a surge. */
	public static double multiplier(Demand demand, long today, Settings settings) {
		return 1.0 + cooled(demand, today, settings).surge() / 100.0;
	}

	/** Nothing left to remember: no surge and no purchases today. */
	public static boolean stale(Demand demand, long today, Settings settings) {
		Demand now = cooled(demand, today, settings);
		return now.surge() <= 0.0 && now.bought() == 0;
	}
}
