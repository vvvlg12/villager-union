package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.List;

/**
 * The fish world's calendar (no Minecraft here, so it is tested on its own): which song is the hit of the week, and when
 * Fish Day falls.
 */
public final class FishCraze {
	private static final long DAY = 24000L;

	private FishCraze() {
	}

	/**
	 * The song that is the craze on a day: one for {@code days} days, then another. Every song gets its turn once in each
	 * round of {@code count} crazes, in an order of that round's own, and never the same twice in a row.
	 *
	 * @param clock the world's clock in ticks
	 * @param days  how many days one craze lasts
	 * @param count how many songs it picks from
	 * @param seed  the world's, so each world has its own tune of crazes
	 * @return the song's place in the list, or -1 with no songs
	 */
	public static int hit(long clock, int days, int count, long seed) {
		if (count <= 0) {
			return -1;
		}

		if (count == 1) {
			return 0;
		}

		long period = Math.floorDiv(Math.floorDiv(clock, DAY), Math.max(1, days));
		if (count == 2) {
			return (int) Math.floorMod(period + (seed & 1L), 2L);
		}

		// A round walks the songs in steps of a number that shares no factor with their count, from a place of its own;
		// the step is picked so the round's last song is not the next round's first.
		long round = Math.floorDiv(period, count);
		int place = (int) Math.floorMod(period, (long) count);
		int start = pick(round, count, seed);
		return (start + place * step(round, count, seed)) % count;
	}

	private static int step(long round, int count, long seed) {
		List<Integer> steps = new ArrayList<>();
		for (int step = 1; step < count; step++) {
			if (gcd(step, count) == 1) {
				steps.add(step);
			}
		}

		int start = pick(round, count, seed);
		int nextStart = pick(round + 1, count, seed);
		int index = pick(round + 0x5555L, steps.size(), seed);
		int step = steps.get(index);
		if ((start + (count - 1) * step) % count == nextStart) {
			step = steps.get((index + 1) % steps.size());
		}

		return step;
	}

	private static int gcd(int a, int b) {
		return b == 0 ? a : gcd(b, a % b);
	}

	private static int pick(long period, int count, long seed) {
		long x = period * 0x9E3779B97F4A7C15L + seed;
		x ^= x >>> 30;
		x *= 0xBF58476D1CE4E5B9L;
		x ^= x >>> 27;
		x *= 0x94D049BB133111EBL;
		x ^= x >>> 31;
		return (int) Math.floorMod(x, (long) count);
	}

	/** The world's day count at a clock time. */
	public static long day(long clock) {
		return Math.floorDiv(clock, DAY);
	}

	/**
	 * Whether it is Fish Day at this clock time: every {@code every}th day, from {@code hour} (ticks into the day) for
	 * {@code length} ticks.
	 */
	public static boolean fishDay(long clock, int every, int hour, int length) {
		if (every <= 0 || length <= 0) {
			return false;
		}

		long tick = Math.floorMod(clock, DAY);
		return day(clock) % every == 0 && tick >= hour && tick < hour + length;
	}
}
