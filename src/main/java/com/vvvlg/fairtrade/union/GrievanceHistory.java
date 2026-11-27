package com.vvvlg.fairtrade.union;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * What a village held against one player at the end of each of the last {@link #DAYS} in-game days: a ring buffer, the
 * newest day overwriting the oldest. Kept at the bell (in {@link UnionState}) for the union tablet's chart; saved
 * oldest day first, with the newest day's number.
 */
public final class GrievanceHistory {
	/** Days kept: a week. */
	public static final int DAYS = 7;
	public static final GrievanceHistory EMPTY = new GrievanceHistory(-1L, new int[DAYS], 0);

	public static final Codec<GrievanceHistory> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.LONG.optionalFieldOf("last_day", -1L).forGetter(GrievanceHistory::lastDay),
		Codec.INT.listOf().optionalFieldOf("points", List.of()).forGetter(GrievanceHistory::oldestFirst)
	).apply(i, (format, lastDay, points) -> of(lastDay, points)));

	/** The newest day kept; -1 before the first. */
	private final long lastDay;
	/** Points by day: the slot of the newest day is {@link #head}, the older ones before it, round the ring. */
	private final int[] ring;
	private final int head;

	private GrievanceHistory(long lastDay, int[] ring, int head) {
		this.lastDay = lastDay;
		this.ring = ring;
		this.head = head;
	}

	/** From the days saved, oldest first, the last one being lastDay; more than a week keeps the newest. */
	public static GrievanceHistory of(long lastDay, List<Integer> oldestFirst) {
		if (lastDay < 0L || oldestFirst.isEmpty()) {
			return EMPTY;
		}

		int[] ring = new int[DAYS];
		int from = Math.max(0, oldestFirst.size() - DAYS);
		int count = oldestFirst.size() - from;
		// The newest at the last slot, the older ones before it; days before the first saved are 0.
		for (int i = 0; i < count; i++) {
			ring[DAYS - count + i] = Math.max(0, oldestFirst.get(from + i));
		}

		return new GrievanceHistory(lastDay, ring, DAYS - 1);
	}

	public long lastDay() {
		return this.lastDay;
	}

	private int slot(long day) {
		return Math.floorMod(this.head - (int) (this.lastDay - day), DAYS);
	}

	/** Whether the day is one of the days kept. */
	private boolean kept(long day) {
		return this.lastDay >= 0L && day <= this.lastDay && day > this.lastDay - DAYS;
	}

	/** Points at the end of the day: 0 before the days kept; the newest day's after it (nothing changed since). */
	public int at(long day) {
		if (this.lastDay < 0L || day <= this.lastDay - DAYS) {
			return 0;
		}

		return this.ring[this.slot(Math.min(day, this.lastDay))];
	}

	/**
	 * The points at the end of the day: a day after the newest moves the ring on, days in between keeping the newest
	 * day's points; a day kept is overwritten; a day older than the week is left out.
	 */
	public GrievanceHistory record(long day, int points) {
		int value = Math.max(0, points);
		if (this.lastDay < 0L) {
			int[] ring = new int[DAYS];
			ring[DAYS - 1] = value;
			return new GrievanceHistory(day, ring, DAYS - 1);
		}

		int[] ring = this.ring.clone();
		if (this.kept(day)) {
			ring[this.slot(day)] = value;
			return new GrievanceHistory(this.lastDay, ring, this.head);
		}

		if (day <= this.lastDay) {
			return this;
		}

		int last = ring[this.head];
		int head = this.head;
		long steps = Math.min(day - this.lastDay, DAYS);
		for (long step = 1; step <= steps; step++) {
			head = (head + 1) % DAYS;
			ring[head] = step == steps ? value : last;
		}

		return new GrievanceHistory(day, ring, head);
	}

	/** The days kept, oldest first (the last one is lastDay). */
	public List<Integer> oldestFirst() {
		if (this.lastDay < 0L) {
			return List.of();
		}

		List<Integer> days = new ArrayList<>(DAYS);
		for (int i = DAYS - 1; i >= 0; i--) {
			days.add(this.ring[Math.floorMod(this.head - i, DAYS)]);
		}

		return days;
	}

	/**
	 * The week up to today for the tablet's chart, oldest first: the end of each of the six days before, then today's
	 * points now.
	 */
	public List<Integer> week(long today, int now) {
		List<Integer> week = new ArrayList<>(DAYS);
		for (int i = DAYS - 1; i >= 1; i--) {
			week.add(this.at(today - i));
		}

		week.add(Math.max(0, now));
		return week;
	}

	/** The same week, its newest day moved by shift (see {@link UnionMath#setBack}); nothing if that falls before day 0. */
	public GrievanceHistory moved(long shift) {
		return this.lastDay < 0L || this.lastDay + shift < 0L ? EMPTY : of(this.lastDay + shift, this.oldestFirst());
	}

	/** Nothing held against the player all week: no need to keep it. */
	public boolean allZero() {
		return Arrays.stream(this.ring).allMatch(points -> points <= 0);
	}

	@Override
	public boolean equals(Object other) {
		return other instanceof GrievanceHistory history && history.lastDay == this.lastDay && history.oldestFirst().equals(this.oldestFirst());
	}

	@Override
	public int hashCode() {
		return Long.hashCode(this.lastDay) * 31 + this.oldestFirst().hashCode();
	}

	@Override
	public String toString() {
		return "GrievanceHistory[" + this.lastDay + ": " + this.oldestFirst() + "]";
	}
}
