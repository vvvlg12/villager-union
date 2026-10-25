package com.vvvlg.fairtrade.core;

/**
 * The village calendar: which day of the week, of the month and of the year an in-game day is, and what kind of day
 * it is at a bell that keeps the calendar. Days are counted from the overworld clock and start at sunrise (06:00), as
 * fatigue and leisure count them. Only the week matters for the villagers; months and years are for the calendar
 * on the wall.
 *
 * @param daysPerWeek    days in a week; the last one is the day off when {@code dayOffEvery} equals it
 * @param daysPerMonth   days in a month
 * @param monthsPerYear  months in a year
 * @param marketEvery    every this many days is a market day (its last one), 0 for none
 * @param dayOffEvery    every this many days is a day off (its last one), 0 for none
 */
public record VillageCalendar(int daysPerWeek, int daysPerMonth, int monthsPerYear, int marketEvery, int dayOffEvery) {
	public enum DayType {
		/** An ordinary day: the laws' schedule. */
		WORK("work"),
		/** The villagers trade at the bell in their working hours. A market day wins over a day off. */
		MARKET("market"),
		/** No work and no trading: the working hours are free time. */
		DAY_OFF("day_off");

		private final String key;

		DayType(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/**
	 * A day's place in the calendar, every field counted from 1.
	 *
	 * @param weekday  1 to days_per_week
	 */
	public record Date(long day, int weekday, int dayOfMonth, int month, long year) {
	}

	public VillageCalendar {
		daysPerWeek = Math.max(1, daysPerWeek);
		daysPerMonth = Math.max(1, daysPerMonth);
		monthsPerYear = Math.max(1, monthsPerYear);
		marketEvery = Math.max(0, marketEvery);
		dayOffEvery = Math.max(0, dayOffEvery);
	}

	/** The in-game day a clock time falls in (0 is the world's first); days start at sunrise. */
	public static long day(long clock) {
		return LeisureMath.day(clock);
	}

	public Date date(long day) {
		long days = Math.max(0, day);
		int weekday = (int) (days % this.daysPerWeek) + 1;
		int dayOfMonth = (int) (days % this.daysPerMonth) + 1;
		long months = days / this.daysPerMonth;
		int month = (int) (months % this.monthsPerYear) + 1;
		long year = months / this.monthsPerYear + 1;
		return new Date(days, weekday, dayOfMonth, month, year);
	}

	public DayType type(long day) {
		long days = Math.max(0, day);
		if (isLast(days, this.marketEvery)) {
			return DayType.MARKET;
		}

		return isLast(days, this.dayOffEvery) ? DayType.DAY_OFF : DayType.WORK;
	}

	/** The first day after {@code day} (not counting it) that is of this type, or -1 if there is none. */
	public long next(long day, DayType type) {
		long period = switch (type) {
			case MARKET -> this.marketEvery;
			case DAY_OFF -> this.dayOffEvery;
			case WORK -> 1;
		};
		if (period <= 0) {
			return -1;
		}

		// A day off can fall on a market day and lose to it: look a few periods ahead.
		long limit = Math.max(0, day) + period * Math.max(2, this.marketEvery + 1L);
		for (long candidate = Math.max(0, day) + 1; candidate <= limit; candidate++) {
			if (type(candidate) == type) {
				return candidate;
			}
		}

		return -1;
	}

	private static boolean isLast(long day, int every) {
		return every > 0 && day % every == every - 1;
	}
}
