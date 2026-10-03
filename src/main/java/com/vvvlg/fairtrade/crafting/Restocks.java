package com.vvvlg.fairtrade.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * Vanilla's restocks, twice a day for real. Vanilla lets a villager restock twice a day at its workstation, but takes
 * half a day (ten minutes) since its last restock for a new day: the count starts again and the sold-out offers come
 * back for free besides. Here a day is the calendar day: two restocks in it at most, the second half a working day
 * after the first (a morning and an afternoon delivery), and the free refill of a new day once, when the day turns.
 */
public final class Restocks {
	/** Ticks between the two restocks of a day: half a working day (vanilla works from 2000 to 9000). */
	public static final long BETWEEN = 3500L;
	public static final int PER_DAY = 2;

	/**
	 * @param day        the calendar day the counts are for
	 * @param count      restocks that day
	 * @param last       game time of the last one
	 * @param caughtUp   the day vanilla's free refill last went through, and {@code caughtUpAt} the game time
	 */
	record State(long day, int count, long last, long caughtUp, long caughtUpAt) {
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.fieldOf("day").forGetter(State::day),
			Codec.INT.fieldOf("count").forGetter(State::count),
			Codec.LONG.fieldOf("last").forGetter(State::last),
			Codec.LONG.optionalFieldOf("caught_up", -1L).forGetter(State::caughtUp),
			Codec.LONG.optionalFieldOf("caught_up_at", -1L).forGetter(State::caughtUpAt)
		).apply(i, (format, day, count, last, caughtUp, caughtUpAt) -> new State(day, count, last, caughtUp, caughtUpAt)));

		State on(long today) {
			return today == this.day ? this : new State(today, 0, this.last, this.caughtUp, this.caughtUpAt);
		}
	}

	private static final Attachment<State> STATE = Platform.INSTANCE.attachment(FairTrade.id("restocks"), State.CODEC);

	private Restocks() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/** Whether restocks keep to the mod's schedule rather than vanilla's count. */
	public static boolean onSchedule() {
		return ConfigManager.get().enabled && ConfigManager.get().crafting.restocksOnSchedule;
	}

	/** Something to restock: an offer used, not one being made or a special order's. */
	public static boolean needsRestock(Villager villager) {
		return villager.getOffers().stream()
			.anyMatch(offer -> offer.needsRestock() && !Crafting.beingMade(villager, offer) && !Orders.isOrderOffer(offer));
	}

	private static State state(Villager villager, ServerLevel level) {
		long today = LeisureMath.day(level.getOverworldClockTime());
		State state = STATE.get(villager);
		return state == null ? new State(today, 0, Long.MIN_VALUE / 2, -1L, -1L) : state.on(today);
	}

	/**
	 * Whether the villager may restock now, as far as the day goes: fewer than two restocks today (one for a gloomy
	 * villager, see leisure), and half a working day since the first.
	 */
	public static boolean mayRestock(Villager villager, int vanillaCount) {
		if (!(villager.level() instanceof ServerLevel level) || !onSchedule()) {
			return Leisure.mayRestock(villager, vanillaCount);
		}

		State state = state(villager, level);
		return state.count() < PER_DAY && Leisure.mayRestock(villager, state.count())
			&& (state.count() == 0 || level.getGameTime() - state.last() >= BETWEEN);
	}

	/** The villager restocked. */
	public static void restocked(Villager villager) {
		if (villager.level() instanceof ServerLevel level) {
			State state = state(villager, level);
			STATE.set(villager, new State(state.day(), state.count() + 1, level.getGameTime(), state.caughtUp(), state.caughtUpAt()));
		}
	}

	/**
	 * Whether vanilla's free refill of a new day goes through: once a calendar day (every offer of that one refill),
	 * not each time vanilla takes ten minutes for a new day.
	 */
	public static boolean catchesUp(Villager villager) {
		if (!(villager.level() instanceof ServerLevel level) || !onSchedule()) {
			return true;
		}

		State state = state(villager, level);
		long now = level.getGameTime();
		if (state.caughtUp() == state.day() && state.caughtUpAt() != now) {
			return false;
		}

		STATE.set(villager, new State(state.day(), state.count(), state.last(), state.day(), now));
		return true;
	}

	/** Restocks today, for tests and the ledger. */
	public static int today(Villager villager) {
		return villager.level() instanceof ServerLevel level ? state(villager, level).count() : 0;
	}
}
