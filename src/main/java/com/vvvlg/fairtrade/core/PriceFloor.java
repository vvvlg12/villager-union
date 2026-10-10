package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The price floor: every discount on an offer (a villager cured from a zombie, reputation, Hero of the Village, the
 * mod's own shop discounts) adds up and shows, but the price never drops below a share of the offer's base price. A
 * villager kept locked up, in a boat or overworked has a higher floor than one treated well, so curing a villager and
 * keeping it in a cell isn't a way to buy for nothing. A floor of 0 leaves the price to vanilla.
 */
public final class PriceFloor {
	/** Guards against 0.3 * 10 = 3.0000000000000004 rounding up to 4. */
	private static final double EPSILON = 1.0E-9;
	/** Vanilla's Hero of the Village discount: 30% of the base price, 6.25% more for each level above the first. */
	private static final double HERO_SHARE = 0.3;
	private static final double HERO_SHARE_PER_LEVEL = 0.0625;

	private PriceFloor() {
	}

	/**
	 * How the price of an offer comes about, in items of its first cost; discounts are negative.
	 *
	 * @param base        the offer's base price
	 * @param cured       of vanilla's reputation discount, the part for curing the villager from a zombie
	 * @param reputation  the rest of vanilla's reputation discount (or the markup for a bad name)
	 * @param hero        vanilla's Hero of the Village discount
	 * @param markup      the mod's change: the trader's state, the shop's tier, how it feels, the village market
	 * @param floor       the lowest price the floor lets through; 0 without a floor
	 * @param raised      how much the floor put back on the price; 0 if it wasn't reached
	 */
	public record Breakdown(int base, int cured, int reputation, int hero, int markup, int floor, int raised) {
		/** Numbers per offer in {@link #pack}. */
		public static final int SIZE = 7;

		/** The change to the base price, everything together: what goes into the offer's special price. */
		public int diff() {
			return this.cured + this.reputation + this.hero + this.markup + this.raised;
		}

		/** The price before vanilla's demand markup and its bounds (1 to a stack). */
		public int price() {
			return this.base + this.diff();
		}

		private void writeTo(List<Integer> numbers) {
			numbers.addAll(List.of(this.base, this.cured, this.reputation, this.hero, this.markup, this.floor, this.raised));
		}
	}

	/** The floor for a trader: the higher one for a villager locked up, in a boat or overworked. */
	public static double floor(boolean mistreated, double floor, double mistreatedFloor) {
		return mistreated ? Math.max(floor, mistreatedFloor) : floor;
	}

	/** The lowest price the floor (a share of the base price, 0 to 1) lets through: at least 1; 0 without a floor. */
	public static int floorPrice(int base, double floor) {
		if (base <= 0 || !(floor > 0.0)) {
			return 0;
		}

		return Math.max(1, (int) Math.ceil(base * Math.min(1.0, floor) - EPSILON));
	}

	/** Vanilla's Hero of the Village discount on an offer, as a positive number; 0 without the effect (amplifier -1). */
	public static int heroDiscount(int base, int amplifier) {
		if (amplifier < 0 || base <= 0) {
			return 0;
		}

		return Math.max(1, (int) Math.floor((HERO_SHARE + HERO_SHARE_PER_LEVEL * amplifier) * base));
	}

	/** Vanilla's reputation discount on an offer, as a positive number (negative for a bad name). */
	public static int reputationDiscount(int reputation, float priceMultiplier) {
		return (int) Math.floor(reputation * priceMultiplier);
	}

	/**
	 * The breakdown of an offer's price. Vanilla's own change (its special price so far: reputation and the hero) is
	 * split into its parts; then the mod's markup, then the floor.
	 *
	 * @param vanillaDiff      vanilla's change to the price, everything together
	 * @param curedReputation  the villager's reputation of the player for curing it from a zombie
	 * @param priceMultiplier  the offer's price multiplier, which vanilla scales reputation by
	 * @param heroAmplifier    the player's Hero of the Village level, from 0; -1 without the effect
	 * @param markup           the mod's change, in items
	 * @param floor            share of the base price the price can't drop below; 0 for none
	 */
	public static Breakdown breakdown(int base, int vanillaDiff, int curedReputation, float priceMultiplier, int heroAmplifier, int markup, double floor) {
		int hero = -heroDiscount(base, heroAmplifier);
		int reputation = vanillaDiff - hero;
		int cured = 0;
		if (reputation < 0 && curedReputation > 0) {
			cured = -Math.min(-reputation, Math.max(0, reputationDiscount(curedReputation, priceMultiplier)));
			reputation -= cured;
		}

		int lowest = floorPrice(base, floor);
		int price = base + vanillaDiff + markup;
		int raised = lowest > 0 ? Math.max(0, lowest - price) : 0;
		return new Breakdown(base, cured, reputation, hero, markup, lowest, raised);
	}

	/** The breakdowns as numbers, to send to the client: {@link Breakdown#SIZE} per offer. */
	public static List<Integer> pack(List<Breakdown> breakdowns) {
		List<Integer> numbers = new ArrayList<>(breakdowns.size() * Breakdown.SIZE);
		for (Breakdown breakdown : breakdowns) {
			breakdown.writeTo(numbers);
		}

		return numbers;
	}

	/** The breakdowns back from numbers; a short tail is left out. */
	public static List<Breakdown> unpack(List<Integer> numbers) {
		List<Breakdown> breakdowns = new ArrayList<>(numbers.size() / Breakdown.SIZE);
		for (int i = 0; i + Breakdown.SIZE <= numbers.size(); i += Breakdown.SIZE) {
			breakdowns.add(new Breakdown(numbers.get(i), numbers.get(i + 1), numbers.get(i + 2), numbers.get(i + 3), numbers.get(i + 4),
				numbers.get(i + 5), numbers.get(i + 6)));
		}

		return breakdowns;
	}
}
