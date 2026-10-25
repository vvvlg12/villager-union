package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.core.WorkSchedule.Slot;

import org.junit.jupiter.api.Test;

class WorkScheduleTest {
	/** Day time of a clock hour, e.g. 8 -> 2000. */
	private static long at(double hour) {
		return Math.round((hour - WorkSchedule.SUNRISE_HOUR) * WorkSchedule.TICKS_PER_HOUR);
	}

	@Test
	void vanillaMatchesTheVillagerTimeline() {
		WorkSchedule vanilla = WorkSchedule.VANILLA;
		// Vanilla keyframes: 10 idle, 2000 work, 9000 meet, 11000 idle, 12000 rest.
		assertEquals(Slot.IDLE, vanilla.slotAt(10));
		assertEquals(Slot.WORK, vanilla.slotAt(2000));
		assertEquals(Slot.WORK, vanilla.slotAt(8999));
		assertEquals(Slot.MEET, vanilla.slotAt(9000));
		assertEquals(Slot.IDLE, vanilla.slotAt(11000));
		assertEquals(Slot.REST, vanilla.slotAt(12000));
		assertEquals(Slot.REST, vanilla.slotAt(23999));
		assertEquals(7, vanilla.workHours());
		assertEquals(12, vanilla.sleepHours());
		assertTrue(vanilla.isValid());
	}

	@Test
	void dayTimeWrapsAroundDays() {
		assertEquals(Slot.WORK, WorkSchedule.VANILLA.slotAt(24000L * 57 + 3000));
		assertEquals(Slot.REST, WorkSchedule.VANILLA.slotAt(-1));
	}

	@Test
	void nightShiftCrossesMidnight() {
		WorkSchedule night = new WorkSchedule(16, 20, 4, 8);
		assertTrue(night.isValid());
		assertEquals(8, night.workHours());
		assertEquals(8, night.sleepHours());
		assertEquals(Slot.IDLE, night.slotAt(at(18)));
		assertEquals(Slot.WORK, night.slotAt(at(23)));
		assertEquals(Slot.WORK, night.slotAt(at(3.5)));
		assertEquals(Slot.MEET, night.slotAt(at(5)));
		assertEquals(Slot.IDLE, night.slotAt(at(7)));
		assertEquals(Slot.REST, night.slotAt(at(12)));
	}

	@Test
	void meetingIsCutShortByBedtime() {
		WorkSchedule late = new WorkSchedule(6, 8, 21, 22);
		assertEquals(Slot.MEET, late.slotAt(at(21.5)));
		assertEquals(Slot.REST, late.slotAt(at(22.5)));
	}

	@Test
	void neverSleeping() {
		WorkSchedule slavery = new WorkSchedule(6, 6, 4, 6);
		assertTrue(slavery.isValid());
		assertEquals(22, slavery.workHours());
		assertEquals(0, slavery.sleepHours());
		for (int hour = 0; hour < 24; hour++) {
			assertFalse(slavery.slotAt(hour * 1000L) == Slot.REST, "rests at " + hour);
		}
	}

	@Test
	void invalidSchedules() {
		// Work ends before it starts (counting from wake up).
		assertFalse(new WorkSchedule(6, 12, 8, 20).isValid());
		// No work at all.
		assertFalse(new WorkSchedule(6, 8, 8, 20).isValid());
		// Work goes on after bedtime.
		assertFalse(new WorkSchedule(6, 8, 20, 18).isValid());
		assertFalse(new WorkSchedule(6, 8, 15, 24).isValid());
	}

	@Test
	void arrowsWrapAroundTheClock() {
		WorkSchedule moved = WorkSchedule.VANILLA.with(3, 7);
		assertEquals(1, moved.bedtime());
		assertEquals(23, moved.with(0, -7).wakeUp());
		assertEquals(18, moved.with(3, -7).bedtime());
	}

	@Test
	void nightShifts() {
		assertFalse(WorkSchedule.VANILLA.worksAtNight());
		assertFalse(new WorkSchedule(6, 6, 18, 22).worksAtNight());
		assertTrue(new WorkSchedule(6, 6, 19, 22).worksAtNight());
		assertTrue(new WorkSchedule(16, 20, 4, 8).worksAtNight());
		assertTrue(new WorkSchedule(3, 5, 9, 20).worksAtNight());
	}
}
