package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The mod's own count of days (found in the 0.4.2 bug hunt): with the world clock standing still or set back, whatever
 * counted the clock's days waited for ever. The count goes on whatever the clock does.
 */
class DayCounterTest {
	private static final long DAY = DayCounter.DAY;
	/** A day while the clock is stuck: as long as a day of the clock. */
	private static final long STUCK = DAY;

	/** Ticks the game on, the clock running with it at this many clock ticks a game tick (1: as usual; 0: standing still). */
	private static DayCounter run(DayCounter counter, long ticks, double rate) {
		double clock = counter.clock();
		long game = counter.game();
		for (long i = 0; i < ticks; i++) {
			clock += rate;
			game++;
			counter = counter.at((long) Math.floor(clock + 1.0E-9), game, STUCK);
		}

		return counter;
	}

	@Test
	void theClocksOwnDaysAreCountedAsTheyCome() {
		DayCounter counter = DayCounter.start(1000L, 500L);
		assertEquals(0L, counter.day());
		assertEquals(2L, DayCounter.start(2 * DAY + 10L, 0L).day(), "a world saved by the clock's days starts on the clock's day");
		counter = run(counter, DAY - 1001L, 1.0);
		assertEquals(0L, counter.day(), "a tick before sunrise");
		counter = run(counter, 1L, 1.0);
		assertEquals(1L, counter.day(), "sunrise");
		// Many days of the running clock: one each, never one more from the stuck rule.
		assertEquals(11L, run(counter, 10 * DAY, 1.0).day());
	}

	@Test
	void aNightSleptThroughAndTimeAddedAreDays() {
		DayCounter counter = run(DayCounter.start(0L, 0L), 13000L, 1.0);
		// The players sleep: the clock jumps to the next sunrise.
		counter = counter.at(DAY, counter.game() + 1L, STUCK);
		assertEquals(1L, counter.day());
		// /time add 10d.
		counter = counter.at(counter.clock() + 10 * DAY, counter.game(), STUCK);
		assertEquals(11L, counter.day());
	}

	@Test
	void aClockStandingStillStillBringsDays() {
		DayCounter counter = run(DayCounter.start(6000L, 0L), 3 * STUCK, 0.0);
		assertEquals(3L, counter.day(), "advance_time off: a day each stuck-day ticks");
		// stuck_day_minutes 0: no day comes while the clock stands still.
		DayCounter off = DayCounter.start(6000L, 0L);
		for (long game = 1; game <= 3 * STUCK; game++) {
			off = off.at(6000L, game, 0L);
		}

		assertEquals(0L, off.day());
		// The game itself frozen (/tick freeze): its time stands still, and so does the count.
		DayCounter frozen = DayCounter.start(6000L, 100L);
		for (int look = 0; look < 100_000; look++) {
			frozen = frozen.at(6000L, 100L, STUCK);
		}

		assertEquals(0L, frozen.day());
	}

	@Test
	void aSlowClockIsNotStuck() {
		// A day twice as long (/time rate 0.5): a day at each of its sunrises, none in between.
		DayCounter counter = run(DayCounter.start(0L, 0L), 2 * DAY - 1L, 0.5);
		assertEquals(0L, counter.day());
		// The counter keeps whole clock ticks, so the half tick left over is two ticks of the slow clock on.
		assertEquals(1L, run(counter, 2L, 0.5).day());
		assertEquals(5L, run(DayCounter.start(0L, 0L), 10 * DAY, 0.5).day());
	}

	@Test
	void theClockSetBackTakesNoDayAway() {
		// Day 300, eight in the morning; /time set day of 1.21.1 puts the clock at 1000: day 0 of the clock.
		DayCounter counter = run(DayCounter.start(300 * DAY, 0L), 2000L, 1.0);
		counter = counter.at(1000L, counter.game(), STUCK);
		assertEquals(300L, counter.day(), "the count went back with the clock");
		// The clock runs on to its next sunrise: one day, not two (the stuck rule doesn't come in before it).
		counter = run(counter, DAY - 1001L, 1.0);
		assertEquals(300L, counter.day());
		assertEquals(301L, run(counter, 1L, 1.0).day());
		assertEquals(303L, run(counter, 1L + 2 * DAY, 1.0).day());
	}

	@Test
	void theNightSkippedBySettingTheClockBackIsADay() {
		// Each evening an operator sets the morning again (/time set day, 1.21.1): the clock never gets past day 0.
		DayCounter counter = DayCounter.start(1000L, 0L);
		for (int evening = 1; evening <= 5; evening++) {
			counter = run(counter, 12000L, 1.0);
			counter = counter.at(1000L, counter.game(), STUCK);
			assertEquals(evening, counter.day(), "evening " + evening);
		}

		// Set to the morning twice in a row: one day, not two.
		assertEquals(5L, counter.at(1000L, counter.game(), STUCK).day());
		// A small step back in the morning (the same morning again) is no new day, and the day still ends at sunrise.
		DayCounter morning = run(DayCounter.start(0L, 0L), 4000L, 1.0);
		morning = morning.at(1000L, morning.game(), STUCK);
		morning = run(morning, DAY - 1001L, 1.0);
		assertEquals(0L, morning.day());
		assertEquals(1L, run(morning, 1L, 1.0).day());
	}

	@Test
	void aClockPinnedByACommandBlockBringsDays() {
		// Set back to noon once a second: it runs, but gets nowhere.
		DayCounter counter = DayCounter.start(6000L, 0L);
		long game = 0L;
		for (int second = 0; second < 3 * STUCK / 20; second++) {
			for (int tick = 1; tick <= 20; tick++) {
				counter = counter.at(6000L + tick, ++game, STUCK);
			}

			counter = counter.at(6000L, game, STUCK);
		}

		assertEquals(3L, counter.day());
	}
}
