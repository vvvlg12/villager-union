package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.Map;

/**
 * Affinity: how one villager feels about one player, from 0 up to a cap. It grows from trades with that villager, tips
 * and special orders, only while the villager works in decent conditions, and no more than so much a day, so trading
 * the same villager a hundred times in a row is no shortcut.
 *
 * @param perTrade       points for a completed trade
 * @param perTip         points for an emerald the villager took as a tip
 * @param perOrder       points for a special order collected; not held by the daily cap
 * @param offShopFactor  what a gain is multiplied by while the villager is not at its own shop
 * @param dailyCap       the most points trades and tips bring in one day
 * @param cap            the most points a bond holds
 * @param friendlyAt     points from which the villager is friendly
 * @param friendAt       points from which it is a friend
 * @param closeAt        points from which it is a close friend
 */
public record AffinityMath(double perTrade, double perTip, double perOrder, double offShopFactor, double dailyCap, double cap, double friendlyAt, double friendAt,
	double closeAt) {
	/** Players one villager remembers, so its data stays small; the weakest bond goes first. */
	public static final int MAX_PLAYERS = 64;

	/** What a gain comes from. */
	public enum Source {
		TRADE,
		TIP,
		/** A special order collected: rare by its own rules, so the daily cap doesn't hold it. */
		ORDER
	}

	/** How the villager is kept while the player deals with it. */
	public enum Conditions {
		/** At its own shop, free, rested: the full gain. */
		DECENT,
		/** Free and rested, but not at a shop of its own (no shop, off hours, away from it). */
		OFF_SHOP,
		/** Locked up, in a boat, overworked, on strike or hired away: it warms to nobody. */
		MISTREATED
	}

	/** How the villager treats the player, in a word. */
	public enum Band {
		STRANGER("stranger"),
		KNOWN("known"),
		FRIENDLY("friendly"),
		FRIEND("friend"),
		CLOSE("close");

		private final String key;

		Band(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/**
	 * One villager's bond with one player.
	 *
	 * @param points  0 to the cap
	 * @param day     the day of the last gain held by the daily cap (counted from sunrise, as the village calendar counts)
	 * @param today   points gained on that day toward the daily cap
	 */
	public record Bond(double points, long day, double today) {
		public static final Bond NONE = new Bond(0.0, -1L, 0.0);
		public static final Codec<Bond> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.DOUBLE.optionalFieldOf("points", 0.0).forGetter(Bond::points),
			Codec.LONG.optionalFieldOf("day", -1L).forGetter(Bond::day),
			Codec.DOUBLE.optionalFieldOf("today", 0.0).forGetter(Bond::today)
		).apply(i, (format, points, day, today) -> new Bond(points, day, today)));

		/** Points gained today toward the daily cap. */
		public double gainedOn(long today) {
			return this.day == today ? this.today : 0.0;
		}
	}

	/**
	 * The bond after one deed of the player.
	 *
	 * @return the same bond if nothing was gained
	 */
	public Bond gain(Bond old, long today, Source source, Conditions conditions) {
		if (conditions == Conditions.MISTREATED) {
			return old;
		}

		double amount = switch (source) {
			case TRADE -> this.perTrade;
			case TIP -> this.perTip;
			case ORDER -> this.perOrder;
		};
		if (conditions == Conditions.OFF_SHOP) {
			amount *= this.offShopFactor;
		}

		double gainedToday = old.gainedOn(today);
		if (source != Source.ORDER) {
			amount = Math.min(amount, this.dailyCap - gainedToday);
		}

		amount = Math.min(amount, this.cap - old.points());
		if (amount <= 0.0) {
			return old;
		}

		return source == Source.ORDER
			? new Bond(old.points() + amount, old.day(), old.today())
			: new Bond(old.points() + amount, today, gainedToday + amount);
	}

	public Band band(double points) {
		if (points <= 0.0) {
			return Band.STRANGER;
		}

		if (points >= this.closeAt) {
			return Band.CLOSE;
		}

		if (points >= this.friendAt) {
			return Band.FRIEND;
		}

		return points >= this.friendlyAt ? Band.FRIENDLY : Band.KNOWN;
	}

	/**
	 * A villager's bonds with one of them set: a bond of nothing is dropped, and past {@link #MAX_PLAYERS} the weakest
	 * of the others goes.
	 *
	 * @param <K>  the player's id
	 */
	public static <K> Map<K, Bond> with(Map<K, Bond> bonds, K player, Bond bond) {
		Map<K, Bond> result = new HashMap<>(bonds);
		if (bond.points() <= 0.0) {
			result.remove(player);
			return result;
		}

		result.put(player, bond);
		while (result.size() > MAX_PLAYERS) {
			K weakest = null;
			for (Map.Entry<K, Bond> entry : result.entrySet()) {
				if (!entry.getKey().equals(player) && (weakest == null || entry.getValue().points() < result.get(weakest).points())) {
					weakest = entry.getKey();
				}
			}

			result.remove(weakest);
		}

		return result;
	}
}
