package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * A villager's working day in clock hours (0-23, where 6 is sunrise, day time 0). In order around the clock:
 * wake up, idle until work starts, work, meet at the bell for up to two hours, idle, go to bed at bedtime and
 * sleep until wake up. Bedtime equal to wake up means the villagers never sleep.
 */
public record WorkSchedule(int wakeUp, int workStart, int workEnd, int bedtime) {
	/** Vanilla's villager timeline: idle 6:00, work 8:00-15:00, meet until 17:00, idle, rest from 18:00. */
	public static final WorkSchedule VANILLA = new WorkSchedule(6, 8, 15, 18);
	public static final int MEETING_HOURS = 2;
	public static final int HOURS_PER_DAY = 24;
	public static final int TICKS_PER_HOUR = 1000;
	/** Clock hour at day time 0. */
	public static final int SUNRISE_HOUR = 6;

	/** The schedule's fields, to embed in other records. */
	public static final MapCodec<WorkSchedule> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
		DataFormat.field(),
		Codec.intRange(0, 23).fieldOf("wake_up").forGetter(WorkSchedule::wakeUp),
		Codec.intRange(0, 23).fieldOf("work_start").forGetter(WorkSchedule::workStart),
		Codec.intRange(0, 23).fieldOf("work_end").forGetter(WorkSchedule::workEnd),
		Codec.intRange(0, 23).fieldOf("bedtime").forGetter(WorkSchedule::bedtime)
	).apply(i, (format, wakeUp, workStart, workEnd, bedtime) -> new WorkSchedule(wakeUp, workStart, workEnd, bedtime)));
	public static final Codec<WorkSchedule> CODEC = MAP_CODEC.codec();

	public enum Slot {
		IDLE,
		WORK,
		MEET,
		REST
	}

	/** All hours in range and in order around the clock, with at least one working hour. */
	public boolean isValid() {
		if (!inRange(this.wakeUp) || !inRange(this.workStart) || !inRange(this.workEnd) || !inRange(this.bedtime)) {
			return false;
		}

		int start = this.sinceWakeUp(this.workStart);
		int end = this.sinceWakeUp(this.workEnd);
		return end > start && this.awakeHours() >= end;
	}

	public int workHours() {
		return this.sinceWakeUp(this.workEnd) - this.sinceWakeUp(this.workStart);
	}

	/** Hours from wake up to bedtime; 24 when bedtime equals wake up. */
	public int awakeHours() {
		int awake = this.sinceWakeUp(this.bedtime);
		return awake == 0 ? HOURS_PER_DAY : awake;
	}

	public int sleepHours() {
		return HOURS_PER_DAY - this.awakeHours();
	}

	/** First and last hours of the night for night shifts: from 18:00 until 06:00. */
	public static final int NIGHT_FROM = 18;
	public static final int NIGHT_UNTIL = 6;

	/** Some of the working hours fall in the night (18:00 to 06:00): a night shift. */
	public boolean worksAtNight() {
		for (int hour = NIGHT_FROM; hour < NIGHT_UNTIL + HOURS_PER_DAY; hour++) {
			long dayTime = (long) Math.floorMod(hour - SUNRISE_HOUR, HOURS_PER_DAY) * TICKS_PER_HOUR;
			if (this.slotAt(dayTime) == Slot.WORK) {
				return true;
			}
		}

		return false;
	}

	/** What the schedule asks for at the given day time (ticks since sunrise, any value). */
	public Slot slotAt(long dayTime) {
		double hour = Math.floorMod(dayTime, (long) HOURS_PER_DAY * TICKS_PER_HOUR) / (double) TICKS_PER_HOUR + SUNRISE_HOUR;
		double sinceWakeUp = hour - this.wakeUp;
		sinceWakeUp = ((sinceWakeUp % HOURS_PER_DAY) + HOURS_PER_DAY) % HOURS_PER_DAY;
		int start = this.sinceWakeUp(this.workStart);
		int end = this.sinceWakeUp(this.workEnd);
		int awake = this.awakeHours();
		if (sinceWakeUp >= awake) {
			return Slot.REST;
		} else if (sinceWakeUp < start) {
			return Slot.IDLE;
		} else if (sinceWakeUp < end) {
			return Slot.WORK;
		} else if (sinceWakeUp < Math.min(end + MEETING_HOURS, awake)) {
			return Slot.MEET;
		}

		return Slot.IDLE;
	}

	/** Moves one of the four hours by the given amount, wrapping around the clock. */
	public WorkSchedule with(int field, int delta) {
		return switch (field) {
			case 0 -> new WorkSchedule(wrap(this.wakeUp + delta), this.workStart, this.workEnd, this.bedtime);
			case 1 -> new WorkSchedule(this.wakeUp, wrap(this.workStart + delta), this.workEnd, this.bedtime);
			case 2 -> new WorkSchedule(this.wakeUp, this.workStart, wrap(this.workEnd + delta), this.bedtime);
			case 3 -> new WorkSchedule(this.wakeUp, this.workStart, this.workEnd, wrap(this.bedtime + delta));
			default -> throw new IllegalArgumentException("field " + field);
		};
	}

	public int hour(int field) {
		return switch (field) {
			case 0 -> this.wakeUp;
			case 1 -> this.workStart;
			case 2 -> this.workEnd;
			case 3 -> this.bedtime;
			default -> throw new IllegalArgumentException("field " + field);
		};
	}

	private int sinceWakeUp(int hour) {
		return Math.floorMod(hour - this.wakeUp, HOURS_PER_DAY);
	}

	private static boolean inRange(int hour) {
		return hour >= 0 && hour < HOURS_PER_DAY;
	}

	private static int wrap(int hour) {
		return Math.floorMod(hour, HOURS_PER_DAY);
	}
}
