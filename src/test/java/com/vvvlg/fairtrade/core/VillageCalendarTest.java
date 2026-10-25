package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.vvvlg.fairtrade.core.VillageCalendar.Date;
import com.vvvlg.fairtrade.core.VillageCalendar.DayType;

import org.junit.jupiter.api.Test;

class VillageCalendarTest {
	/** The config defaults: a week of 7, months of 30, 12 months; a market every 3 days, a day off every 7. */
	private static final VillageCalendar DEFAULTS = new VillageCalendar(7, 30, 12, 3, 7);

	@Test
	void daysStartAtSunrise() {
		assertEquals(0, VillageCalendar.day(0));
		assertEquals(0, VillageCalendar.day(23_999));
		assertEquals(1, VillageCalendar.day(24_000));
	}

	@Test
	void dates() {
		assertEquals(new Date(0, 1, 1, 1, 1), DEFAULTS.date(0));
		assertEquals(new Date(6, 7, 7, 1, 1), DEFAULTS.date(6));
		assertEquals(new Date(7, 1, 8, 1, 1), DEFAULTS.date(7));
		assertEquals(new Date(30, 3, 1, 2, 1), DEFAULTS.date(30));
		assertEquals(new Date(359, 3, 30, 12, 1), DEFAULTS.date(359));
		assertEquals(new Date(360, 4, 1, 1, 2), DEFAULTS.date(360));
	}

	@Test
	void theLastDayOfEachPeriod() {
		assertEquals(DayType.WORK, DEFAULTS.type(0));
		assertEquals(DayType.WORK, DEFAULTS.type(1));
		assertEquals(DayType.MARKET, DEFAULTS.type(2));
		assertEquals(DayType.MARKET, DEFAULTS.type(5));
		assertEquals(DayType.DAY_OFF, DEFAULTS.type(6));
		assertEquals(DayType.DAY_OFF, DEFAULTS.type(13));
	}

	@Test
	void aMarketWinsOverADayOff() {
		assertEquals(DayType.MARKET, DEFAULTS.type(20));
		assertEquals(27, DEFAULTS.next(20, DayType.DAY_OFF));
		assertEquals(DayType.DAY_OFF, DEFAULTS.type(27));
	}

	@Test
	void nextDays() {
		assertEquals(2, DEFAULTS.next(0, DayType.MARKET));
		assertEquals(5, DEFAULTS.next(2, DayType.MARKET));
		assertEquals(6, DEFAULTS.next(0, DayType.DAY_OFF));
		assertEquals(1, DEFAULTS.next(0, DayType.WORK));
	}

	@Test
	void zeroTurnsADayTypeOff() {
		VillageCalendar noMarket = new VillageCalendar(7, 30, 12, 0, 7);
		assertEquals(DayType.WORK, noMarket.type(2));
		assertEquals(DayType.DAY_OFF, noMarket.type(6));
		assertEquals(-1, noMarket.next(0, DayType.MARKET));
		VillageCalendar nothing = new VillageCalendar(7, 30, 12, 0, 0);
		for (int day = 0; day < 30; day++) {
			assertEquals(DayType.WORK, nothing.type(day));
		}
	}

	@Test
	void aMarketEveryDayLeavesNoDayOff() {
		VillageCalendar daily = new VillageCalendar(7, 30, 12, 1, 7);
		assertEquals(DayType.MARKET, daily.type(6));
		assertEquals(-1, daily.next(0, DayType.DAY_OFF));
	}
}
