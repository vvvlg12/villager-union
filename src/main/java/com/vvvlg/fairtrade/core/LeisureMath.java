package com.vvvlg.fairtrade.core;

/**
 * Days a villager spends without going out: to the bell, or far from its shop and home, in its free time. A day
 * counts only if the villager was awake and loaded long enough in it to have had the chance; days it spent
 * unloaded, or skipped with {@code /time add}, don't count. Going out puts the count back to zero at once.
 *
 * @param gloomyAfterDays  days without going out from which the villager is gloomy rather than bored
 */
public record LeisureMath(int gloomyAfterDays) {
	/** Awake ticks a day needs to count: three in-game hours of the villager being loaded and not asleep. */
	public static final int MIN_AWAKE_TICKS = 3 * WorkSchedule.TICKS_PER_HOUR;
	public static final long TICKS_PER_DAY = (long) WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR;

	public enum Mood {
		/** Went out recently. */
		FINE("fine"),
		/** A day or two without going out. */
		BORED("bored"),
		/** gloomy_after_days or more without going out. */
		GLOOMY("gloomy");

		private final String key;

		Mood(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	public Mood mood(int days) {
		if (days <= 0) {
			return Mood.FINE;
		}

		return days < this.gloomyAfterDays ? Mood.BORED : Mood.GLOOMY;
	}

	/** The in-game day a clock time falls in; days start at sunrise. */
	public static long day(long clock) {
		return Math.floorDiv(clock, TICKS_PER_DAY);
	}

	/**
	 * Days without going out once a day is over.
	 *
	 * @param awakeTicks  ticks the villager was loaded and awake in that day
	 * @param wentOut     it went out that day
	 */
	public static int closeDay(int days, int awakeTicks, boolean wentOut) {
		if (wentOut) {
			return 0;
		}

		return awakeTicks >= MIN_AWAKE_TICKS ? days + 1 : days;
	}
}
