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

	/** The same fatigue with rest and sleep working the given share as well: 0.5 recovers half as fast. */
	public FatigueMath withRecovery(double factor) {
		return factor == 1.0 ? this
			: new FatigueMath(this.workRate, this.awakeRate, this.restRate * factor, this.sleepRate * factor, this.tiredAt, this.exhaustedAt, this.recoveredAt);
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

	/**
	 * Fatigue after time the villager skipped rather than lived through: players sleeping through the night or
	 * {@code /time add}. It is assumed to have followed its schedule meanwhile.
	 *
	 * @param from    day time at the start of the skipped span
	 * @param ticks   length of the span; at most one day counts
	 * @param hasBed  it sleeps in a bed when the schedule says rest
	 * @param hasJob  it works when the schedule says work (otherwise it is just awake)
	 */
	public double skip(double fatigue, WorkSchedule schedule, long from, long ticks, boolean hasBed, boolean hasJob) {
		long remaining = Math.min(ticks, (long) WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR);
		long time = from;
		double value = fatigue;
		while (remaining > 0) {
			// Walk the span in pieces that end on the next full hour, where the schedule may change.
			long toNextHour = WorkSchedule.TICKS_PER_HOUR - Math.floorMod(time, (long) WorkSchedule.TICKS_PER_HOUR);
			long piece = Math.min(remaining, toNextHour);
			Condition condition = switch (schedule.slotAt(time)) {
				case REST -> hasBed ? Condition.SLEEPING : Condition.RESTING;
				case WORK -> hasJob ? Condition.WORKING : Condition.AWAKE;
				// A break between working hours rests, awake.
				case IDLE -> schedule.isBreakAt(time) ? Condition.RESTING : Condition.AWAKE;
				case MEET -> Condition.AWAKE;
			};
			value = this.step(value, condition, piece / (double) WorkSchedule.TICKS_PER_HOUR);
			time += piece;
			remaining -= piece;
		}

		return value;
	}

	/** Fatigue change over one full day of the schedule, sleeping in a bed or not. */
	public double dailyChange(WorkSchedule schedule, boolean hasBed) {
		int work = schedule.workHours();
		int breaks = schedule.breakHours();
		int awake = schedule.awakeHours() - work - breaks;
		int rest = schedule.sleepHours();
		return work * this.workRate + awake * this.awakeRate - breaks * this.restRate - rest * (hasBed ? this.sleepRate : this.restRate);
	}
}
