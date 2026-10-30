package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BellPhaseTest {
	@Test
	void eachPartOfTheDayHasItsSignal() {
		assertEquals(BellPhase.FREE_TIME, BellPhase.signal(WorkSchedule.Slot.IDLE, VillageCalendar.DayType.WORK));
		assertEquals(BellPhase.WORK, BellPhase.signal(WorkSchedule.Slot.WORK, VillageCalendar.DayType.WORK));
		assertEquals(BellPhase.GATHERING, BellPhase.signal(WorkSchedule.Slot.MEET, VillageCalendar.DayType.WORK));
		assertEquals(BellPhase.SLEEP, BellPhase.signal(WorkSchedule.Slot.REST, VillageCalendar.DayType.WORK));
	}

	@Test
	void theCalendarHasItsOwn() {
		// A day off is a day off all day, a market day only in the working hours.
		for (WorkSchedule.Slot slot : WorkSchedule.Slot.values()) {
			assertEquals(BellPhase.DAY_OFF, BellPhase.signal(slot, VillageCalendar.DayType.DAY_OFF));
		}

		assertEquals(BellPhase.MARKET, BellPhase.signal(WorkSchedule.Slot.WORK, VillageCalendar.DayType.MARKET));
		assertEquals(BellPhase.SLEEP, BellPhase.signal(WorkSchedule.Slot.REST, VillageCalendar.DayType.MARKET));
	}
}
