package com.vvvlg.fairtrade.calendar;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.DayCounter;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import org.jspecify.annotations.Nullable;

/**
 * The day it is, for everything in the mod that counts days: restocks, what a villager makes again, the union's
 * grievances, rallies and boycotts, orders, tips, demand, the village warehouse and the calendar. It is the mod's own
 * count ({@link DayCounter}), kept on the overworld: the same as the world clock's day while the clock just runs, but
 * it goes on when the clock stands still and never goes back when the clock is set back. Working hours and the time of
 * day stay the world clock's.
 */
public final class Days {
	/** On the overworld (saved). */
	private static final Attachment<DayCounter> COUNTER = Platform.INSTANCE.attachment(FairTrade.id("days"), DayCounter.CODEC);
	/** Game ticks between two saves of the count while the day stays the same (a new day is saved at once). */
	private static final long SAVE_EVERY = 20L * 60;

	/** The server the count in memory is of: another world of the same game starts its own. */
	private static @Nullable MinecraftServer server;
	private static @Nullable DayCounter counter;
	private static long savedAt;

	private Days() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/** The day it is now. */
	public static long today(ServerLevel level) {
		return sync(level.getServer()).day();
	}

	/**
	 * How many days the count is ahead of the world clock's own day: 0 unless the clock stood still or was set back.
	 * For what turns a day of the count into a time on the clock (the debug commands that skip to a day).
	 */
	public static long ahead(ServerLevel level) {
		MinecraftServer current = level.getServer();
		return sync(current).day() - LeisureMath.day(current.overworld().getOverworldClockTime());
	}

	/** The end of every server tick: the count sees every tick of the clock, also with nobody asking the day. */
	public static void tick(MinecraftServer current) {
		sync(current);
	}

	/** Forgets the count in memory: a new world. */
	public static void clear() {
		server = null;
		counter = null;
	}

	private static DayCounter sync(MinecraftServer current) {
		ServerLevel overworld = current.overworld();
		long clock = overworld.getOverworldClockTime();
		long game = overworld.getGameTime();
		DayCounter before = server == current ? counter : null;
		if (before == null) {
			// A world from before the count was kept starts on the clock's day: its saved days were the clock's.
			DayCounter kept = COUNTER.get(overworld);
			before = kept != null ? kept : DayCounter.start(clock, game);
			server = current;
			counter = before;
			savedAt = game;
			if (kept == null) {
				COUNTER.set(overworld, before);
			}
		}

		if (before.clock() == clock && before.game() == game) {
			return before;
		}

		DayCounter now = before.at(clock, game, ConfigManager.get().calendar.stuckDayMinutes * 1200L);
		counter = now;
		if (now.day() != before.day() || game - savedAt >= SAVE_EVERY || game < savedAt) {
			COUNTER.set(overworld, now);
			savedAt = game;
			if (now.day() != before.day()) {
				FairTrade.debug("Day {} of the mod's count (the world clock's day {})", now.day(), LeisureMath.day(clock));
			}
		}

		return now;
	}
}
