package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.function.ToDoubleFunction;

/**
 * The village market: a warehouse at the bell keeps what players sell to the villagers that meet there, and the
 * village uses it up day by day. How many days a good's stock lasts sets its price: little of it and the villagers
 * ask for fewer items per emerald, a lot and they ask for more, full and they buy none.
 *
 * @param deficitDays        stock for fewer days than this is a deficit
 * @param surplusFromDays    stock for this many days or more is a surplus
 * @param fullDays           stock for this many days or more fills the warehouse: the villagers buy none
 * @param deficitPrice       price multiplier of a good in deficit (below 1: fewer items per emerald)
 * @param surplusPrice       price multiplier of a good just short of full; it grows to it through the surplus
 * @param needPrice          extra price multiplier of a good the village needs today
 * @param villagersPerTrade  villagers that use up one trade's worth of a good a day
 */
public record MarketMath(double deficitDays, double surplusFromDays, double fullDays, double deficitPrice, double surplusPrice, double needPrice,
	int villagersPerTrade) {
	public enum Level {
		DEFICIT("deficit"),
		NORMAL("normal"),
		SURPLUS("surplus"),
		/** The warehouse holds as much as it takes: the villagers buy none. */
		FULL("full");

		private final String key;

		Level(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** Trades' worth of each good the village uses a day: one per villagers_per_trade villagers, at least one. */
	public int tradesPerDay(int villagers) {
		return Math.max(1, Math.ceilDiv(Math.max(villagers, 0), Math.max(this.villagersPerTrade, 1)));
	}

	/**
	 * Items of a good the village uses a day.
	 *
	 * @param unit  items one trade takes at the base price
	 */
	public int dailyUse(int unit, int villagers) {
		return (int) Math.clamp((long) Math.max(unit, 1) * this.tradesPerDay(villagers), 1L, Integer.MAX_VALUE);
	}

	/** Days a stock lasts. */
	public static double days(int stock, int dailyUse) {
		return dailyUse > 0 ? Math.max(stock, 0) / (double) dailyUse : 0.0;
	}

	public Level level(double days) {
		if (days >= this.fullDays) {
			return Level.FULL;
		}

		if (days >= this.surplusFromDays) {
			return Level.SURPLUS;
		}

		return days < this.deficitDays ? Level.DEFICIT : Level.NORMAL;
	}

	/** Price multiplier of a good whose stock lasts this many days; a full warehouse buys none, it keeps the top price. */
	public double price(double days, boolean needed) {
		double price = switch (this.level(days)) {
			case DEFICIT -> this.deficitPrice;
			case NORMAL -> 1.0;
			case SURPLUS -> 1.0 + (this.surplusPrice - 1.0) * (days - this.surplusFromDays) / (this.fullDays - this.surplusFromDays);
			case FULL -> this.surplusPrice;
		};
		return needed ? price * this.needPrice : price;
	}

	/** What a good the warehouse has never kept starts with: the middle of normal, so its first trades cost what vanilla asks. */
	public int startingStock(int dailyUse) {
		return (int) Math.round(dailyUse * (this.deficitDays + this.surplusFromDays) / 2.0);
	}

	/** Stock left after the village used a good for this many days. */
	public static int consume(int stock, int dailyUse, long days) {
		if (days <= 0L) {
			return stock;
		}

		long used = days >= Integer.MAX_VALUE ? Long.MAX_VALUE : (long) dailyUse * days;
		return (int) Math.max(0L, stock - used);
	}

	/** Whole days a stock lasts, for "enough for N days". */
	public static int wholeDays(int stock, int dailyUse) {
		return (int) Math.floor(days(stock, dailyUse) + 1.0E-9);
	}

	/**
	 * Today's needs: the goods that run out first, left out those in surplus. Goods that last equally long (all out
	 * of stock, say) come in an order shuffled by the seed, so a village's needs change from day to day.
	 *
	 * @param days  days a good's stock lasts
	 */
	public <T> List<T> needs(List<T> goods, ToDoubleFunction<T> days, long seed, int count) {
		List<T> candidates = new ArrayList<>();
		for (T good : goods) {
			if (days.applyAsDouble(good) < this.surplusFromDays) {
				candidates.add(good);
			}
		}

		Collections.shuffle(candidates, new Random(seed));
		candidates.sort(Comparator.comparingDouble(days));
		return List.copyOf(candidates.subList(0, Math.min(Math.max(count, 0), candidates.size())));
	}
}
