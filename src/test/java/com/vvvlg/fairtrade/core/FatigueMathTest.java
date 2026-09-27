package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.core.FatigueMath.Condition;
import com.vvvlg.fairtrade.core.FatigueMath.Level;

import org.junit.jupiter.api.Test;

class FatigueMathTest {
	private static final double EPS = 1.0E-9;
	/** The config defaults. */
	private static final FatigueMath DEFAULTS = new FatigueMath(2.0, 1.0, 2.0, 3.0, 40.0, 70.0, 40.0);

	@Test
	void vanillaDayNeverTires() {
		assertTrue(DEFAULTS.dailyChange(WorkSchedule.VANILLA, true) < 0);
		assertTrue(DEFAULTS.dailyChange(WorkSchedule.VANILLA, false) < 0, "even without a bed");
	}

	@Test
	void longDaysTire() {
		WorkSchedule eighteen = new WorkSchedule(6, 6, 0, 0);
		assertEquals(18, eighteen.workHours());
		assertEquals(18.0, DEFAULTS.dailyChange(eighteen, true), EPS);
		// From rested to collapse in six days.
		assertEquals(6, Math.ceil(FatigueMath.MAX / DEFAULTS.dailyChange(eighteen, true)), EPS);
		assertEquals(46.0, DEFAULTS.dailyChange(new WorkSchedule(6, 6, 4, 6), true), EPS);
	}

	@Test
	void stepStaysInRange() {
		assertEquals(0.0, DEFAULTS.step(1.0, Condition.SLEEPING, 10.0), EPS);
		assertEquals(FatigueMath.MAX, DEFAULTS.step(99.0, Condition.WORKING, 10.0), EPS);
		assertEquals(52.0, DEFAULTS.step(50.0, Condition.WORKING, 1.0), EPS);
		assertEquals(51.0, DEFAULTS.step(50.0, Condition.AWAKE, 1.0), EPS);
		assertEquals(48.0, DEFAULTS.step(50.0, Condition.RESTING, 1.0), EPS);
		assertEquals(47.0, DEFAULTS.step(50.0, Condition.SLEEPING, 1.0), EPS);
	}

	@Test
	void levels() {
		assertEquals(Level.RESTED, DEFAULTS.level(39.9, false));
		assertEquals(Level.TIRED, DEFAULTS.level(40.0, false));
		assertEquals(Level.EXHAUSTED, DEFAULTS.level(70.0, false));
		assertEquals(Level.COLLAPSED, DEFAULTS.level(FatigueMath.MAX, false));
		// A collapsed villager stays collapsed until it recovers, whatever the value.
		assertEquals(Level.COLLAPSED, DEFAULTS.level(10.0, true));
		assertTrue(DEFAULTS.recovered(40.0));
		assertFalse(DEFAULTS.recovered(40.1));
	}
}
