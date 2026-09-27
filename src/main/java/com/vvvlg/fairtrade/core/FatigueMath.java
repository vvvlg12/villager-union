package com.vvvlg.fairtrade.core;

/**
 * Villager fatigue, 0 (rested) to {@link #MAX}. Work and being awake add to it, rest and sleep take it away. The
 * rates are per in-game hour; with the defaults vanilla's schedule (7 h work, 5 h awake, 12 h asleep) never tires
 * anyone, while a villager kept at work 18 hours a day collapses in under a week.
 *
 * @param workRate      fatigue per hour of work
 * @param awakeRate     fatigue per hour awake without work
 * @param restRate      recovery per hour of rest time spent awake (no bed)
 * @param sleepRate     recovery per hour of sleep in a bed
 * @param tiredAt       fatigue from which the villager is tired
 * @param exhaustedAt   fatigue from which the villager is exhausted
 * @param recoveredAt   a collapsed villager goes back to work once fatigue falls to this value
 */
public record FatigueMath(double workRate, double awakeRate, double restRate, double sleepRate, double tiredAt, double exhaustedAt, double recoveredAt) {
	public static final double MAX = 100.0;

	public enum Level {
		RESTED("rested"),
		TIRED("tired"),
		EXHAUSTED("exhausted"),
		COLLAPSED("collapsed");

		private final String key;

		Level(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	public enum Condition {
		WORKING,
		AWAKE,
		RESTING,
		SLEEPING
	}

	/** Fatigue after spending the given number of in-game hours in the given condition, within 0 and {@link #MAX}. */
	public double step(double fatigue, Condition condition, double hours) {
		double change = switch (condition) {
			case WORKING -> this.workRate;
			case AWAKE -> this.awakeRate;
			case RESTING -> -this.restRate;
			case SLEEPING -> -this.sleepRate;
		};
		return Math.clamp(fatigue + change * hours, 0.0, MAX);
	}

	/**
	 * @param collapsed the villager already collapsed and has not recovered yet
	 */
	public Level level(double fatigue, boolean collapsed) {
		if (collapsed || fatigue >= MAX) {
			return Level.COLLAPSED;
		} else if (fatigue >= this.exhaustedAt) {
			return Level.EXHAUSTED;
		}

		return fatigue >= this.tiredAt ? Level.TIRED : Level.RESTED;
	}

	/** Whether a collapsed villager with this much fatigue may go back to work. */
	public boolean recovered(double fatigue) {
		return fatigue <= this.recoveredAt;
	}

	/** Fatigue change over one full day of the schedule, sleeping in a bed or not. */
	public double dailyChange(WorkSchedule schedule, boolean hasBed) {
		int work = schedule.workHours();
		int awake = schedule.awakeHours() - work;
		int rest = schedule.sleepHours();
		return work * this.workRate + awake * this.awakeRate - rest * (hasBed ? this.sleepRate : this.restRate);
	}
}
