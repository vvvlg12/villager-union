package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Tips: a player gives a villager emeralds. Each emerald counts toward softening what the village holds against the
 * player (emeralds_per_point of them make one point), and the first tip of a day may win the player a small discount from
 * that villager the next day. A villager takes only so many emeralds a day from one player.
 */
public final class TipMath {
	private TipMath() {
	}

	/**
	 * What one player has given one villager.
	 *
	 * @param day          the day of the last tip (counted from sunrise, as the village calendar counts)
	 * @param given        emeralds given on that day
	 * @param carry        emeralds given toward the next point (less than emeralds_per_point)
	 * @param discountDay  the day the discount holds on, -1 for none
	 */
	public record Tip(long day, int given, int carry, long discountDay) {
		public static final Tip NONE = new Tip(-1L, 0, 0, -1L);
		public static final Codec<Tip> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.optionalFieldOf("day", -1L).forGetter(Tip::day),
			Codec.INT.optionalFieldOf("given", 0).forGetter(Tip::given),
			Codec.INT.optionalFieldOf("carry", 0).forGetter(Tip::carry),
			Codec.LONG.optionalFieldOf("discount_day", -1L).forGetter(Tip::discountDay)
		).apply(i, (format, day, given, carry, discountDay) -> new Tip(day, given, carry, discountDay)));

		/** Emeralds given today. */
		public int givenOn(long today) {
			return this.day == today ? this.given : 0;
		}

		/** The villager gives a discount today. */
		public boolean discounted(long today) {
			return this.discountDay == today;
		}

		/** Nothing left worth keeping on that day: no discount to come, no emeralds toward a point. */
		public boolean stale(long today) {
			return this.discountDay < today && this.carry == 0 && this.day < today - 3;
		}
	}

	/**
	 * One emerald given.
	 *
	 * @param tip       what the player has given the villager now
	 * @param accepted  false when the villager takes no more today: nothing changed, the emerald stays with the player
	 * @param points    how many points of the village's grudge it softens (0 or 1)
	 * @param lucky     the tip won a discount for tomorrow
	 */
	public record Outcome(Tip tip, boolean accepted, int points, boolean lucky) {
	}

	/**
	 * @param perDay       emeralds a villager takes from one player in a day
	 * @param perPoint     emeralds that soften one point (at least 1)
	 * @param chance       the first tip of a day wins the discount with this chance (0 to 1)
	 * @param roll         a random number from 0 up to 1, below chance wins
	 */
	public static Outcome tip(Tip old, long today, int perDay, int perPoint, double chance, double roll) {
		int given = old.givenOn(today);
		if (given >= perDay) {
			return new Outcome(old, false, 0, false);
		}

		int carry = old.carry() + 1;
		int points = 0;
		if (carry >= Math.max(1, perPoint)) {
			points = 1;
			carry = 0;
		}

		// One chance a day, so more emeralds don't buy more chances; none while a discount is still to come (today's or
		// tomorrow's), so a lucky tip never takes away the one the villager gives today. A discount further off than
		// tomorrow can't be (the clock was set back, before the mod kept its own count of days): it is forgotten.
		long kept = old.discountDay() > today + 1 ? -1L : old.discountDay();
		boolean lucky = given == 0 && kept < today && roll < chance;
		long discountDay = lucky ? today + 1 : kept;
		return new Outcome(new Tip(today, given + 1, carry, discountDay), true, points, lucky);
	}
}
