package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The mod's own count of days. The world clock can stand still (advance_time off, /time pause), be set back (/time set
 * day puts the day count of 1.21.1 back to 0) or be pinned by a command block, and whatever counts days by it then
 * waits for ever: restocks, grievances fading, boycotts, orders. This count never goes back and never waits long:
 *
 * <ul>
 * <li>the clock passing a sunrise is a new day, as many as it passes (a night slept through, /time add);</li>
 * <li>the clock set back takes no day away, and is no new day by itself; but set back by a quarter of a day or more
 * after a quarter of a day went by is the night skipped the old way (/time set day in the evening): a new day;</li>
 * <li>every stuck-day ticks of the game without a new day, the clock is looked at: moved on by less than an eighth of
 * that (standing still, or put back a little again and again), it is stuck, and a new day comes anyway. A slow clock
 * (a long day) is not stuck.</li>
 * </ul>
 *
 * <p>The time of day is not kept here: working hours go by the world clock as ever.
 *
 * @param day       the day now
 * @param clock     the world clock when last looked at
 * @param game      the game time when last looked at
 * @param window    game ticks since the last new day, or since the clock was last found running
 * @param progress  how far the clock moved on in that window (less when it was set back)
 */
public record DayCounter(long day, long clock, long game, long window, long progress) {
	public static final long DAY = LeisureMath.TICKS_PER_DAY;
	/** A clock set back this far, after as much of the day went by, skipped the night. */
	public static final long QUARTER = DAY / 4;
	/** A clock that moved on by less than one in this many of the ticks gone by is stuck. */
	private static final long STUCK_SHARE = 8;

	public static final Codec<DayCounter> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.LONG.fieldOf("day").forGetter(DayCounter::day),
		Codec.LONG.optionalFieldOf("clock", 0L).forGetter(DayCounter::clock),
		Codec.LONG.optionalFieldOf("game", 0L).forGetter(DayCounter::game),
		Codec.LONG.optionalFieldOf("window", 0L).forGetter(DayCounter::window),
		Codec.LONG.optionalFieldOf("progress", 0L).forGetter(DayCounter::progress)
	).apply(i, (format, day, clock, game, window, progress) -> new DayCounter(day, clock, game, window, progress)));

	/** A count started now: the clock's own day, so what a world saved by the clock's days stays right. */
	public static DayCounter start(long clock, long game) {
		return new DayCounter(LeisureMath.day(clock), clock, game, 0L, 0L);
	}

	/**
	 * The count brought up to now.
	 *
	 * @param clock     the world clock
	 * @param game      the game time: it stands still while the game does (/tick freeze), and so does the count
	 * @param stuckDay  game ticks a day lasts while the clock is stuck; 0: no day comes then
	 */
	public DayCounter at(long clock, long game, long stuckDay) {
		long delta = clock - this.clock;
		long ticks = Math.max(0L, game - this.game);
		if (delta > 0L) {
			long sunrises = LeisureMath.day(clock) - LeisureMath.day(this.clock);
			if (sunrises > 0L) {
				return new DayCounter(this.day + sunrises, clock, game, 0L, 0L);
			}
		} else if (delta <= -QUARTER) {
			// Set back a long way: the night skipped, if enough of the day went by; else only the clock put right (the
			// sunrise it now runs up to is the next day, so the wait for it starts anew).
			return new DayCounter(this.progress >= QUARTER ? this.day + 1L : this.day, clock, game, 0L, 0L);
		}

		long window = this.window + ticks;
		long progress = this.progress + delta;
		if (stuckDay > 0L && window >= stuckDay) {
			// Looked at once a stuck day: stuck, a new day; running (slowly, perhaps), the next sunrise brings it.
			return new DayCounter(progress < stuckDay / STUCK_SHARE ? this.day + 1L : this.day, clock, game, 0L, 0L);
		}

		return new DayCounter(this.day, clock, game, window, progress);
	}
}
