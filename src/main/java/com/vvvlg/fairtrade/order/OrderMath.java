package com.vvvlg.fairtrade.order;

import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.WorkSchedule;

/**
 * Special orders without the world: what one costs this player, when a villager working on one takes a break, which
 * offers it still sells then, and when it has become a master.
 */
public final class OrderMath {
	/** The level a villager takes orders from: master. */
	public static final int MASTER = 5;
	/** Vanilla gives every level two trades, in the order of the levels: the first two are the novice's. */
	public static final int FIRST_LEVEL_OFFERS = 2;
	/** Reputation counts on an order as on a master's trades. */
	public static final float PRICE_MULTIPLIER = 0.05F;
	/** Emeralds paid at a time, at most: a stack. */
	private static final int MAX_PAYMENT = 64;

	private OrderMath() {
	}

	/**
	 * What an order costs: paid now (the deposit, half) and when collecting it.
	 *
	 * @param price      the order's price, all discounts and the floor counted
	 * @param breakdown  how the price comes about, as on the trading screen
	 */
	public record Quote(int deposit, int remainder, PriceFloor.Breakdown breakdown) {
		public int price() {
			return this.deposit + this.remainder;
		}
	}

	/**
	 * The order's price for this player: the configured price with vanilla's discounts (curing, reputation, the hero),
	 * the mod's markup (multiplier) and the floor, as any offer of the villager. Half now, the rest later, a stack at
	 * most each time.
	 */
	public static Quote quote(int price, int reputation, int curedReputation, int heroAmplifier, double multiplier, double floor) {
		int base = Math.max(1, price);
		int vanilla = -PriceFloor.reputationDiscount(reputation, PRICE_MULTIPLIER) - PriceFloor.heroDiscount(base, heroAmplifier);
		PriceFloor.Breakdown breakdown = PriceFloor.breakdown(base, vanilla, curedReputation, PRICE_MULTIPLIER, heroAmplifier,
			PriceMath.delta(base, multiplier), floor);
		int total = Math.clamp(breakdown.price(), 1, 2 * MAX_PAYMENT);
		int deposit = Math.clamp(total / 2, 1, MAX_PAYMENT);
		return new Quote(deposit, Math.clamp(total - deposit, 0, MAX_PAYMENT), breakdown);
	}

	/** Whole days of work the order takes, as the villager says it: at least one. */
	public static int days(double workDays) {
		return Math.max(1, (int) Math.ceil(workDays - 1.0E-9));
	}

	/**
	 * Whether the villager working on an order is on a break: after a round of work, for a while (till breakUntil, game
	 * time), and out of its work hours while it is up (before work and after it). Asleep, it is no break: it sleeps.
	 */
	public static boolean onBreak(long now, long breakUntil, WorkSchedule.Slot slot) {
		return now < breakUntil || slot == WorkSchedule.Slot.IDLE || slot == WorkSchedule.Slot.MEET;
	}

	/** Whether the work done (ticks, from before to after) just finished a round of it, with more to do: time for a break. */
	public static boolean breakAfter(int before, int after, int round, int duration) {
		return round > 0 && after < duration && after / round > before / round;
	}

	/** The offers a villager on a break from its order still sells: its first level's. */
	public static int offersOnBreak(int offers) {
		return Math.min(FIRST_LEVEL_OFFERS, Math.max(0, offers));
	}

	/** The villager's level went from below master to master: it says so. Not when first seen (a world loaded). */
	public static boolean mastered(int before, int after) {
		return before > 0 && before < MASTER && after >= MASTER;
	}
}
