package com.vvvlg.fairtrade.union;

/**
 * What the union tablet tells a player in survival: words, not numbers. "The villagers grumble a little", "a rally
 * soon", "very tired", "a rally in a few days". In creative the tablet shows the numbers instead. Each word is a
 * lang key's last part (fairtrade.tablet.word.*).
 */
public final class TabletWords {
	/** Under this share of the threshold the villagers only grumble a little. */
	private static final double LITTLE = 0.34;
	/** From this share of the threshold a rally is close. */
	private static final double SOON = 0.75;
	/** Up to this many more offences of the usual size is "a few". */
	private static final int FEW = 3;

	private TabletWords() {
	}

	/** How the village feels about the player. */
	public enum Mood {
		CALM("calm"),
		GRUMBLING_A_LITTLE("grumbling_a_little"),
		GRUMBLING("grumbling"),
		RALLY_SOON("rally_soon"),
		RALLY_PLANNED("rally_planned"),
		RALLYING("rallying"),
		BOYCOTT("boycott");

		private final String key;

		Mood(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** The points from which the villagers grumble (not only a little): the tablet's "grumbling" line. */
	public static int murmurAt(int threshold) {
		return Math.max(1, (int) Math.ceil(Math.max(1, threshold) * LITTLE));
	}

	/** How much a cause weighs. */
	public enum Amount {
		A_LITTLE("a_little"),
		A_LOT("a_lot");

		private final String key;

		Amount(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** A lot from half the threshold, else a little. */
	public static Amount amount(int points, int threshold) {
		return points * 2 >= threshold ? Amount.A_LOT : Amount.A_LITTLE;
	}

	/** The village's mood: by the points held against the player, out of the threshold that plans a rally. */
	public static Mood mood(int points, int threshold, boolean planned, boolean active, boolean boycott) {
		if (boycott) {
			return Mood.BOYCOTT;
		}

		if (active) {
			return Mood.RALLYING;
		}

		if (planned) {
			return Mood.RALLY_PLANNED;
		}

		if (points <= 0) {
			return Mood.CALM;
		}

		double share = points / (double) Math.max(1, threshold);
		return share < LITTLE ? Mood.GRUMBLING_A_LITTLE : share < SOON ? Mood.GRUMBLING : Mood.RALLY_SOON;
	}

	/** How many more offences until the villagers plan a rally (they start to grumble openly). */
	public enum Left {
		/** Planned already. */
		NONE("left_none"),
		ONE("left_one"),
		FEW("left_few"),
		MANY("left_many");

		private final String key;

		Left(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** Offences of the usual size (offence points) still to go before the threshold. */
	public static Left left(int points, int threshold, int offence) {
		int need = threshold - points;
		if (need <= 0) {
			return Left.NONE;
		}

		int offences = (need + Math.max(1, offence) - 1) / Math.max(1, offence);
		return offences <= 1 ? Left.ONE : offences <= FEW ? Left.FEW : Left.MANY;
	}

	/** Offences to go, as a number, for creative. */
	public static int offencesLeft(int points, int threshold, int offence) {
		int need = threshold - points;
		return need <= 0 ? 0 : (need + Math.max(1, offence) - 1) / Math.max(1, offence);
	}

	/** When the rally comes. */
	public enum When {
		/** None planned. */
		NOT_PLANNED("when_not_planned"),
		NOW("when_now"),
		TODAY("when_today"),
		TOMORROW("when_tomorrow"),
		FEW_DAYS("when_few_days");

		private final String key;

		When(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** When the planned rally comes: its day (or a signed petition's deadline) against today. */
	public static When when(boolean planned, boolean active, long today, long day) {
		if (active) {
			return When.NOW;
		}

		if (!planned) {
			return When.NOT_PLANNED;
		}

		long days = day - today;
		return days <= 0 ? When.TODAY : days == 1 ? When.TOMORROW : When.FEW_DAYS;
	}

	/** How tired a villager is. */
	public enum Tiredness {
		FRESH("fresh"),
		A_LITTLE_TIRED("a_little_tired"),
		TIRED("tired"),
		VERY_TIRED("very_tired"),
		SICK("sick");

		private final String key;

		Tiredness(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** The villager's fatigue in words: from half the way to tired a little tired, then tired, exhausted, sick. */
	public static Tiredness tiredness(double fatigue, double tiredAt, double exhaustedAt, boolean sick) {
		if (sick) {
			return Tiredness.SICK;
		}

		if (fatigue >= exhaustedAt) {
			return Tiredness.VERY_TIRED;
		}

		if (fatigue >= tiredAt) {
			return Tiredness.TIRED;
		}

		return fatigue >= tiredAt / 2.0 && fatigue > 0.0 ? Tiredness.A_LITTLE_TIRED : Tiredness.FRESH;
	}

	/** Fatigue as a percentage of exhaustion, for creative: 100% is exhausted. */
	public static int fatiguePercent(double fatigue, double exhaustedAt) {
		return (int) Math.round(Math.max(0.0, fatigue) * 100.0 / Math.max(1.0E-6, exhaustedAt));
	}

	/** How long a boycott still lasts. */
	public enum Days {
		/** It ends with today. */
		TODAY("days_today"),
		TOMORROW("days_tomorrow"),
		FEW("days_few");

		private final String key;

		Days(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** Days left, counting today (1: it ends with today). */
	public static Days days(long left) {
		return left <= 1 ? Days.TODAY : left == 2 ? Days.TOMORROW : Days.FEW;
	}
}
