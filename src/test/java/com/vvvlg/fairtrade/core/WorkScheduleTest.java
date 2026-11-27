package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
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
	void aDayWithoutWorkIsInvalid() {
		assertFalse(WorkSchedule.allDay(Slot.IDLE).isValid());
		assertFalse(new WorkSchedule(6, 8, 8, 20).isValid());
		// Work ending before it starts, counted from wake up: no work at all.
		assertFalse(new WorkSchedule(6, 12, 8, 20).isValid());
		assertTrue(WorkSchedule.allDay(Slot.IDLE).withHour(10, Slot.WORK).isValid());
	}

	@Test
	void fourHoursOfOldStopWorkAtBedtime() {
		// Until 0.4.0 such a day was refused; as hours it is work from 8:00 and sleep from 18:00.
		WorkSchedule cut = new WorkSchedule(6, 8, 20, 18);
		assertEquals(Slot.WORK, cut.at(17));
		assertEquals(Slot.REST, cut.at(18));
		assertEquals(10, cut.workHours());
	}

	@Test
	void theFourHoursOfAPaintedDay() {
		WorkSchedule vanilla = WorkSchedule.VANILLA;
		assertEquals(6, vanilla.wakeUp());
		assertEquals(8, vanilla.workStart());
		assertEquals(15, vanilla.workEnd());
		assertEquals(18, vanilla.bedtime());
		// A lunch break: one hour less of work, the day starts and ends as before.
		WorkSchedule lunch = vanilla.withHour(12, Slot.IDLE);
		assertEquals(6, lunch.workHours());
		assertEquals(Slot.IDLE, lunch.slotAt(at(12.5)));
		assertEquals(Slot.WORK, lunch.slotAt(at(13.5)));
		assertEquals(8, lunch.workStart());
		assertEquals(15, lunch.workEnd());
		// Two shifts, the second past midnight.
		WorkSchedule shifts = WorkSchedule.allDay(Slot.IDLE).withHour(9, Slot.WORK).withHour(23, Slot.WORK).withHour(0, Slot.WORK);
		assertEquals(3, shifts.workHours());
		assertTrue(shifts.worksAtNight());
		assertEquals(0, shifts.sleepHours());
	}

	@Test
	void aClickTurnsAnHourIntoTheNextKind() {
		assertEquals(Slot.IDLE, Slot.WORK.next());
		assertEquals(Slot.REST, Slot.IDLE.next());
		assertEquals(Slot.MEET, Slot.REST.next());
		assertEquals(Slot.WORK, Slot.MEET.next());
	}

	@Test
	void savedAsLettersAndReadFromTheOldFourHours() {
		WorkSchedule lunch = WorkSchedule.VANILLA.withHour(12, Slot.IDLE);
		assertEquals(lunch, WorkSchedule.decode(lunch.encode()));
		JsonElement saved = WorkSchedule.CODEC.encodeStart(JsonOps.INSTANCE, lunch).getOrThrow();
		assertEquals(lunch, WorkSchedule.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow());
		assertFalse(saved.getAsJsonObject().has("wake_up"));

		JsonObject old = new JsonObject();
		old.addProperty("wake_up", 7);
		old.addProperty("work_start", 9);
		old.addProperty("work_end", 13);
		old.addProperty("bedtime", 21);
		assertEquals(new WorkSchedule(7, 9, 13, 21), WorkSchedule.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow());
		// Broken letters: a day without work, which the server refuses.
		assertFalse(WorkSchedule.decode("WWW").isValid());
		assertFalse(WorkSchedule.decode("XXXXXXXXXXXXXXXXXXXXXXXX").isValid());
	}

	@Test
	void nightShifts() {
		assertFalse(WorkSchedule.VANILLA.worksAtNight());
		assertFalse(new WorkSchedule(6, 6, 18, 22).worksAtNight());
		assertTrue(new WorkSchedule(6, 6, 19, 22).worksAtNight());
		assertTrue(new WorkSchedule(16, 20, 4, 8).worksAtNight());
		assertTrue(new WorkSchedule(3, 5, 9, 20).worksAtNight());
	}

	@Test
	void aBreakIsFreeTimeBetweenWork() {
		WorkSchedule lunch = WorkSchedule.LUNCH;
		assertTrue(lunch.isBreak(12));
		assertFalse(lunch.isBreak(7), "free time before work is no break");
		assertFalse(lunch.isBreak(18), "free time after work is no break");
		assertFalse(lunch.isBreak(17), "a meeting is no break");
		assertEquals(1, lunch.breakHours());
		assertTrue(lunch.isBreakAt(at(12.5)));
		assertEquals(0, WorkSchedule.VANILLA.breakHours());
		// Free time between two shifts with a meeting in it: the meeting ends the break.
		assertEquals(0, WorkSchedule.SPLIT.breakHours());
		assertEquals(2, WorkSchedule.VANILLA.withHours(10, 12, Slot.IDLE).breakHours());
	}

	@Test
	void aDayWithoutSleepHasNoBreaks() {
		// Found in the 0.4.2 review: work 6-18, free the rest, no sleep. The free night has work on both sides round the
		// clock and read as a lunch break.
		WorkSchedule sleepless = WorkSchedule.allDay(Slot.IDLE).withHours(6, 18, Slot.WORK);
		assertEquals(0, sleepless.sleepHours());
		assertFalse(sleepless.isBreak(22));
		assertFalse(sleepless.isBreak(2));
		assertEquals(0, sleepless.breakHours());
		// Its lunch is no break either: nothing tells its day from its night.
		assertEquals(0, sleepless.withHour(12, Slot.IDLE).breakHours());
		// With sleep the lunch is a break again, the evening is not.
		WorkSchedule slept = sleepless.withHour(12, Slot.IDLE).withHours(22, 6, Slot.REST);
		assertEquals(1, slept.breakHours());
		assertTrue(slept.isBreak(12));
	}

	@Test
	void templatesAreFairDays() {
		for (WorkSchedule day : new WorkSchedule[] {WorkSchedule.LUNCH, WorkSchedule.SPLIT, WorkSchedule.NIGHT}) {
			assertTrue(day.isValid());
			assertTrue(day.workHours() <= 8, day.encode());
			assertTrue(day.sleepHours() >= 8, day.encode());
		}

		assertTrue(WorkSchedule.NIGHT.worksAtNight());
		assertFalse(WorkSchedule.LUNCH.worksAtNight());
	}

	@Test
	void workSpansReadFromWakeUp() {
		assertEquals("8-15", WorkSchedule.VANILLA.workSpans());
		assertEquals("8-12, 13-17", WorkSchedule.LUNCH.workSpans());
		assertEquals("18-2", WorkSchedule.NIGHT.workSpans());
		assertEquals("-", WorkSchedule.allDay(Slot.IDLE).workSpans());
	}
}
