package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * A villager's day, hour by hour (0.4.1): for each clock hour (0-23, where 6 is sunrise, day time 0) what the villager
 * does then: works, has free time, meets at the bell, or sleeps. Any hour can be anything, so a day can have a break
 * in the middle of the work, two shifts, or no sleep at all.
 *
 * <p>Until 0.4.0 a day was four hours in order (wake up, work start, work end, bedtime, with up to two hours of meeting
 * after work); a day saved like that still loads, and {@link #WorkSchedule(int, int, int, int)} still builds one.
 */
public record WorkSchedule(List<Slot> hours) {
	public static final int MEETING_HOURS = 2;
	public static final int HOURS_PER_DAY = 24;
	public static final int TICKS_PER_HOUR = 1000;
	/** Clock hour at day time 0. */
	public static final int SUNRISE_HOUR = 6;
	/** Vanilla's villager timeline: idle 6:00, work 8:00-15:00, meet until 17:00, idle, rest from 18:00. */
	public static final WorkSchedule VANILLA = new WorkSchedule(6, 8, 15, 18);

	public enum Slot {
		IDLE('I'),
		WORK('W'),
		MEET('M'),
		REST('R');

		private final char letter;

		Slot(char letter) {
			this.letter = letter;
		}

		/** The next on the schedule screen's round: work, free time, sleep, meeting, work again. */
		public Slot next() {
			return switch (this) {
				case WORK -> IDLE;
				case IDLE -> REST;
				case REST -> MEET;
				case MEET -> WORK;
			};
		}

		static Optional<Slot> of(char letter) {
			for (Slot slot : values()) {
				if (slot.letter == letter) {
					return Optional.of(slot);
				}
			}

			return Optional.empty();
		}
	}

	/**
	 * The schedule's fields, to embed in other records: "hours", one letter an hour from 0:00 (I free, W work, M meeting,
	 * R sleep). Reads the four hours a schedule was saved with until 0.4.0 too.
	 */
	public static final MapCodec<WorkSchedule> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		DataFormat.field(),
		Codec.STRING.optionalFieldOf("hours").forGetter(schedule -> Optional.of(schedule.encode())),
		Codec.intRange(0, 23).optionalFieldOf("wake_up").forGetter(schedule -> Optional.empty()),
		Codec.intRange(0, 23).optionalFieldOf("work_start").forGetter(schedule -> Optional.empty()),
		Codec.intRange(0, 23).optionalFieldOf("work_end").forGetter(schedule -> Optional.empty()),
		Codec.intRange(0, 23).optionalFieldOf("bedtime").forGetter(schedule -> Optional.empty())
	).apply(i, (format, hours, wakeUp, workStart, workEnd, bedtime) -> {
		if (hours.isPresent()) {
			return decode(hours.get());
		}

		if (wakeUp.isPresent() && workStart.isPresent() && workEnd.isPresent() && bedtime.isPresent()) {
			return new WorkSchedule(wakeUp.get(), workStart.get(), workEnd.get(), bedtime.get());
		}

		return VANILLA;
	}));
	public static final Codec<WorkSchedule> CODEC = MAP_CODEC.codec();

	public WorkSchedule {
		if (hours.size() != HOURS_PER_DAY || hours.contains(null)) {
			throw new IllegalArgumentException("a day has " + HOURS_PER_DAY + " hours: " + hours);
		}

		hours = List.copyOf(hours);
	}

	/** A day as it was set until 0.4.0: wake up, work, up to two hours of meeting, free time, and sleep from bedtime. */
	public WorkSchedule(int wakeUp, int workStart, int workEnd, int bedtime) {
		this(fourHours(wrap(wakeUp), wrap(workStart), wrap(workEnd), wrap(bedtime)));
	}

	/** The same slot all day: a start for a schedule painted by hand. */
	public static WorkSchedule allDay(Slot slot) {
		return new WorkSchedule(Collections.nCopies(HOURS_PER_DAY, slot));
	}

	/** One letter an hour from 0:00, as saved. */
	public String encode() {
		StringBuilder text = new StringBuilder(HOURS_PER_DAY);
		for (Slot slot : this.hours) {
			text.append(slot.letter);
		}

		return text.toString();
	}

	/** The schedule saved as letters; a broken text gives a day without work, which {@link #isValid} refuses. */
	public static WorkSchedule decode(String text) {
		List<Slot> hours = new ArrayList<>(HOURS_PER_DAY);
		for (int hour = 0; hour < HOURS_PER_DAY; hour++) {
			Optional<Slot> slot = hour < text.length() ? Slot.of(text.charAt(hour)) : Optional.empty();
			if (slot.isEmpty() || text.length() != HOURS_PER_DAY) {
				return allDay(Slot.IDLE);
			}

			hours.add(slot.get());
		}

		return new WorkSchedule(hours);
	}

	/** What the villager does at this clock hour (0-23). */
	public Slot at(int clockHour) {
		return this.hours.get(wrap(clockHour));
	}

	/** The same day with this clock hour set to the slot. */
	public WorkSchedule withHour(int clockHour, Slot slot) {
		List<Slot> hours = new ArrayList<>(this.hours);
		hours.set(wrap(clockHour), slot);
		return new WorkSchedule(hours);
	}

	/** At least one working hour. */
	public boolean isValid() {
		return this.hours.contains(Slot.WORK);
	}

	public int workHours() {
		return this.count(Slot.WORK);
	}

	/** Hours not asleep. */
	public int awakeHours() {
		return HOURS_PER_DAY - this.sleepHours();
	}

	public int sleepHours() {
		return this.count(Slot.REST);
	}

	private int count(Slot slot) {
		return (int) this.hours.stream().filter(s -> s == slot).count();
	}

	/**
	 * The hour the villager gets up: the first awake hour after its sleep. With no sleep, or no waking, sunrise (6:00).
	 */
	public int wakeUp() {
		for (int i = 0; i < HOURS_PER_DAY; i++) {
			int hour = wrap(SUNRISE_HOUR + i);
			if (this.at(hour) != Slot.REST && this.at(hour - 1) == Slot.REST) {
				return hour;
			}
		}

		return SUNRISE_HOUR;
	}

	/** The first working hour of the villager's day (from {@link #wakeUp}); its wake up without work. */
	public int workStart() {
		int wakeUp = this.wakeUp();
		for (int i = 0; i < HOURS_PER_DAY; i++) {
			if (this.at(wakeUp + i) == Slot.WORK) {
				return wrap(wakeUp + i);
			}
		}

		return wakeUp;
	}

	/** The hour after the last working hour of the villager's day (from {@link #wakeUp}). */
	public int workEnd() {
		int wakeUp = this.wakeUp();
		for (int i = HOURS_PER_DAY - 1; i >= 0; i--) {
			if (this.at(wakeUp + i) == Slot.WORK) {
				return wrap(wakeUp + i + 1);
			}
		}

		return wakeUp;
	}

	/** The first hour of sleep after the villager's day starts; its wake up if it never sleeps. */
	public int bedtime() {
		int wakeUp = this.wakeUp();
		for (int i = 0; i < HOURS_PER_DAY; i++) {
			if (this.at(wakeUp + i) == Slot.REST) {
				return wrap(wakeUp + i);
			}
		}

		return wakeUp;
	}

	/**
	 * A break: free time (not a meeting) with work on both sides before sleep, such as a lunch hour. A break rests the
	 * villager, and with laws.lunch it goes to eat. Only in its day, between {@link #wakeUp} and {@link #bedtime}: a day
	 * without sleep has no breaks (its free night between two shifts is no lunch).
	 */
	public boolean isBreak(int clockHour) {
		if (this.at(clockHour) != Slot.IDLE || this.sleepHours() == 0) {
			return false;
		}

		int wakeUp = this.wakeUp();
		if (Math.floorMod(clockHour - wakeUp, HOURS_PER_DAY) >= Math.floorMod(this.bedtime() - wakeUp, HOURS_PER_DAY)) {
			return false;
		}

		return this.nextNotIdle(clockHour, -1) == Slot.WORK && this.nextNotIdle(clockHour, 1) == Slot.WORK;
	}

	/** Hours of breaks in the day. */
	public int breakHours() {
		int breaks = 0;
		for (int hour = 0; hour < HOURS_PER_DAY; hour++) {
			if (this.isBreak(hour)) {
				breaks++;
			}
		}

		return breaks;
	}

	/** Whether the given day time (ticks since sunrise) falls in a break. */
	public boolean isBreakAt(long dayTime) {
		long ticks = Math.floorMod(dayTime, (long) HOURS_PER_DAY * TICKS_PER_HOUR);
		return this.isBreak((int) (ticks / TICKS_PER_HOUR) + SUNRISE_HOUR);
	}

	/** The first slot other than free time from the hour on, going the given way round the clock. */
	private Slot nextNotIdle(int clockHour, int step) {
		for (int i = 1; i < HOURS_PER_DAY; i++) {
			Slot slot = this.at(clockHour + i * step);
			if (slot != Slot.IDLE) {
				return slot;
			}
		}

		return Slot.IDLE;
	}

	/** The same day with the clock hours from (inclusive) to (exclusive, round the clock) set to the slot. */
	public WorkSchedule withHours(int from, int to, Slot slot) {
		WorkSchedule day = this;
		for (int hour = from; Math.floorMod(hour, HOURS_PER_DAY) != Math.floorMod(to, HOURS_PER_DAY); hour++) {
			day = day.withHour(hour, slot);
		}

		return day;
	}

	/** Eight hours of work with a lunch hour at noon, a meeting after work, bed at 20:00. */
	public static final WorkSchedule LUNCH = allDay(Slot.REST).withHours(6, 8, Slot.IDLE).withHours(8, 12, Slot.WORK).withHour(12, Slot.IDLE)
		.withHours(13, 17, Slot.WORK).withHour(17, Slot.MEET).withHours(18, 20, Slot.IDLE);
	/** Two shifts of four hours, morning and evening, with the day free between them. */
	public static final WorkSchedule SPLIT = allDay(Slot.REST).withHours(6, 10, Slot.WORK).withHours(10, 18, Slot.IDLE).withHours(14, 16, Slot.MEET)
		.withHours(18, 22, Slot.WORK);
	/** Eight hours of night work from 18:00, a meeting after it, sleep through the morning. */
	public static final WorkSchedule NIGHT = allDay(Slot.IDLE).withHours(18, 2, Slot.WORK).withHours(2, 4, Slot.MEET).withHours(7, 15, Slot.REST);

	/** The working hours as spans of the clock from wake up: "8-12, 13-17" (end hour exclusive); "-" without work. */
	public String workSpans() {
		StringBuilder spans = new StringBuilder();
		int wakeUp = this.wakeUp();
		int start = -1;
		for (int i = 0; i <= HOURS_PER_DAY; i++) {
			boolean work = i < HOURS_PER_DAY && this.at(wakeUp + i) == Slot.WORK;
			if (work && start < 0) {
				start = i;
			} else if (!work && start >= 0) {
				if (!spans.isEmpty()) {
					spans.append(", ");
				}

				spans.append(wrap(wakeUp + start)).append('-').append(wrap(wakeUp + i));
				start = -1;
			}
		}

		return spans.isEmpty() ? "-" : spans.toString();
	}

	/** First and last hours of the night for night shifts: from 18:00 until 06:00. */
	public static final int NIGHT_FROM = 18;
	public static final int NIGHT_UNTIL = 6;

	/** Some of the working hours fall in the night (18:00 to 06:00): a night shift. */
	public boolean worksAtNight() {
		for (int hour = NIGHT_FROM; hour < NIGHT_UNTIL + HOURS_PER_DAY; hour++) {
			if (this.at(hour) == Slot.WORK) {
				return true;
			}
		}

		return false;
	}

	/** What the schedule asks for at the given day time (ticks since sunrise, any value). */
	public Slot slotAt(long dayTime) {
		long ticks = Math.floorMod(dayTime, (long) HOURS_PER_DAY * TICKS_PER_HOUR);
		return this.at((int) (ticks / TICKS_PER_HOUR) + SUNRISE_HOUR);
	}

	/** The four hours of a day before 0.4.1, hour by hour. */
	private static List<Slot> fourHours(int wakeUp, int workStart, int workEnd, int bedtime) {
		int start = Math.floorMod(workStart - wakeUp, HOURS_PER_DAY);
		int end = Math.floorMod(workEnd - wakeUp, HOURS_PER_DAY);
		int awake = Math.floorMod(bedtime - wakeUp, HOURS_PER_DAY);
		awake = awake == 0 ? HOURS_PER_DAY : awake;
		List<Slot> hours = new ArrayList<>(Collections.nCopies(HOURS_PER_DAY, Slot.IDLE));
		for (int sinceWakeUp = 0; sinceWakeUp < HOURS_PER_DAY; sinceWakeUp++) {
			Slot slot;
			if (sinceWakeUp >= awake) {
				slot = Slot.REST;
			} else if (sinceWakeUp < start) {
				slot = Slot.IDLE;
			} else if (sinceWakeUp < end) {
				slot = Slot.WORK;
			} else if (sinceWakeUp < Math.min(end + MEETING_HOURS, awake)) {
				slot = Slot.MEET;
			} else {
				slot = Slot.IDLE;
			}

			hours.set(wrap(wakeUp + sinceWakeUp), slot);
		}

		return hours;
	}

	private static int wrap(int hour) {
		return Math.floorMod(hour, HOURS_PER_DAY);
	}
}
