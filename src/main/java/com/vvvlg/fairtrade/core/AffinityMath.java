package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Affinity: how one villager feels about one player, from 0 up to a cap. It grows from trades with that villager, tips
 * and special orders, only while the villager works in decent conditions, and no more than so much a day, so trading
 * the same villager a hundred times in a row is no shortcut. A bond left alone cools, down to a floor set by the best
 * it ever was, and it makes that villager's prices a little lower for that player.
 *
 * @param perTrade            points for a completed trade
 * @param perTip              points for an emerald the villager took as a tip
 * @param perOrder            points for a special order collected; not held by the daily cap
 * @param offShopFactor       what a gain is multiplied by while the villager is not at its own shop
 * @param dailyCap            the most points trades and tips bring in one day
 * @param cap                 the most points a bond holds
 * @param friendlyAt          points from which the villager is friendly
 * @param friendAt            points from which it is a friend
 * @param closeAt             points from which it is a close friend
 * @param coolingAfterDays    days without a gain after which the bond starts to cool
 * @param coolingPerDay       points lost for each day past that; 0 for a bond that never cools
 * @param maxDiscountPercent  the discount of a bond at the cap, in percent; less in proportion below it
 */
public record AffinityMath(double perTrade, double perTip, double perOrder, double offShopFactor, double dailyCap, double cap, double friendlyAt, double friendAt,
	double closeAt, int coolingAfterDays, double coolingPerDay, double maxDiscountPercent) {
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
	 * @param points  0 to the cap, as of the day {@code last}; what it is today, see {@link AffinityMath#cooled}
	 * @param day     the day of the last gain held by the daily cap (counted from sunrise, as the village calendar counts)
	 * @param today   points gained on that day toward the daily cap
	 * @param peak    the most points the bond ever had: it never cools below a floor set by this
	 * @param last    the day the points are counted from when cooling: the day of the last gain of any kind, or the day
	 *                cooling was last worked out up to; {@link #UNDATED} if not known, and then the bond does not cool
	 */
	public record Bond(double points, long day, double today, double peak, long last) {
		/** For {@code last}: no gain with a day to it yet. */
		public static final long UNDATED = Long.MIN_VALUE;
		public static final Bond NONE = new Bond(0.0, -1L, 0.0, 0.0, UNDATED);
		public static final Codec<Bond> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.DOUBLE.optionalFieldOf("points", 0.0).forGetter(Bond::points),
			Codec.LONG.optionalFieldOf("day", -1L).forGetter(Bond::day),
			Codec.DOUBLE.optionalFieldOf("today", 0.0).forGetter(Bond::today),
			// Bonds saved before cooling have neither: the best they had is what they have, counted from their last gain.
			Codec.DOUBLE.optionalFieldOf("peak").forGetter(bond -> Optional.of(bond.peak())),
			Codec.LONG.optionalFieldOf("last").forGetter(bond -> Optional.of(bond.last()))
		).apply(i, (format, points, day, today, peak, last) -> new Bond(points, day, today, Math.max(points, peak.orElse(points)), last.orElse(day >= 0L ? day : UNDATED))));

		/** A bond that was never higher than it is, last gained on {@code day}. */
		public Bond(double points, long day, double today) {
			this(points, day, today, points, day >= 0L ? day : UNDATED);
		}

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

		// What is left of the bond today is what grows.
		Bond now = this.cooled(old, today);
		double gainedToday = now.gainedOn(today);
		if (source != Source.ORDER) {
			amount = Math.min(amount, this.dailyCap - gainedToday);
		}

		amount = Math.min(amount, this.cap - now.points());
		if (amount <= 0.0) {
			return old;
		}

		double points = now.points() + amount;
		double peak = Math.max(now.peak(), points);
		return source == Source.ORDER
			? new Bond(points, now.day(), now.today(), peak, today)
			: new Bond(points, today, gainedToday + amount, peak, today);
	}

	/**
	 * The bond as it is on the given day: after cooling_after_days without a gain it loses cooling_per_day a day, but
	 * never falls below {@link #floor}. Worked out when the bond is read, so nothing ticks.
	 *
	 * @return the same bond if it has not cooled
	 */
	public Bond cooled(Bond bond, long today) {
		if (this.coolingPerDay <= 0.0 || bond.points() <= 0.0 || bond.last() == Bond.UNDATED) {
			return bond;
		}

		long idle = today - bond.last() - this.coolingAfterDays;
		double floor = this.floor(bond.peak());
		if (idle <= 0L || bond.points() <= floor) {
			return bond;
		}

		// Counted up to today: working it out again the same day changes nothing.
		return new Bond(Math.max(floor, bond.points() - idle * this.coolingPerDay), bond.day(), bond.today(), bond.peak(), today - this.coolingAfterDays);
	}

	/**
	 * What a bond never cools below, by the best it ever was: a close friend stays a friend, a friend stays friendly,
	 * a friendly villager keeps half of what friendly takes, and one that only knew the player's face forgets it.
	 */
	public double floor(double peak) {
		return switch (this.band(peak)) {
			case CLOSE -> this.friendAt;
			case FRIEND -> this.friendlyAt;
			case FRIENDLY -> this.friendlyAt / 2.0;
			default -> 0.0;
		};
	}

	/** The discount a bond of so many points gives, as a part of the price: in proportion, max_discount_percent at the cap. */
	public double discount(double points) {
		if (this.cap <= 0.0 || points <= 0.0) {
			return 0.0;
		}

		return this.maxDiscountPercent / 100.0 * Math.min(points, this.cap) / this.cap;
	}

	/** The discount as shown to the player, in tenths of a percent. */
	public int discountTenths(double points) {
		return (int) Math.round(this.discount(points) * 1000.0);
	}

	/** A discount in tenths of a percent as text: "-3%", "-2.4%". */
	public static String discountText(int tenths) {
		return tenths % 10 == 0 ? "-" + tenths / 10 + "%" : "-" + tenths / 10 + "." + tenths % 10 + "%";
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
