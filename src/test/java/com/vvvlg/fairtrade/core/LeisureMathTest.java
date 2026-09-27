package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.vvvlg.fairtrade.core.LeisureMath.Mood;

import org.junit.jupiter.api.Test;

class LeisureMathTest {
	/** The config default: gloomy from the third day. */
	private static final LeisureMath DEFAULTS = new LeisureMath(3);

	@Test
	void moodByDays() {
		assertEquals(Mood.FINE, DEFAULTS.mood(0));
		assertEquals(Mood.BORED, DEFAULTS.mood(1));
		assertEquals(Mood.BORED, DEFAULTS.mood(2));
		assertEquals(Mood.GLOOMY, DEFAULTS.mood(3));
		assertEquals(Mood.GLOOMY, DEFAULTS.mood(40));
		assertEquals(Mood.BORED, new LeisureMath(5).mood(4));
	}

	@Test
	void aDayIndoorsCounts() {
		assertEquals(1, LeisureMath.closeDay(0, LeisureMath.MIN_AWAKE_TICKS, false));
		assertEquals(3, LeisureMath.closeDay(2, 12000, false));
	}

	@Test
	void goingOutStartsAfresh() {
		assertEquals(0, LeisureMath.closeDay(7, 12000, true));
	}

	@Test
	void aDayItHardlySawDoesNotCount() {
		// Unloaded most of the day, asleep, or skipped with /time add.
		assertEquals(2, LeisureMath.closeDay(2, LeisureMath.MIN_AWAKE_TICKS - 1, false));
		assertEquals(0, LeisureMath.closeDay(0, 0, false));
	}

	@Test
	void daysStartAtSunrise() {
		assertEquals(0, LeisureMath.day(0));
		assertEquals(0, LeisureMath.day(23999));
		assertEquals(1, LeisureMath.day(24000));
		assertEquals(-1, LeisureMath.day(-1));
	}
}
