package com.vvvlg.fairtrade.speech;

/**
 * A speech bubble over a villager's head, without the game: how long it stays, how opaque it is over its life, how a
 * chant shakes, how far off it is seen.
 */
public final class BubbleMath {
	/** Fading in and out, milliseconds. */
	public static final long FADE_IN = 250L;
	public static final long FADE_OUT = 500L;
	/** A bubble is seen this far off, blocks. */
	public static final double HEAR = 16.0;
	/** A chant shakes this many pixels, this fast (cycles per second, a little different on each axis). */
	public static final double SHAKE = 1.5;
	private static final double SHAKE_X = 13.0;
	private static final double SHAKE_Y = 17.0;
	/** A line stays over the head this many ticks at least, and at most. */
	public static final int MIN_TICKS = 60;
	public static final int MAX_TICKS = 120;

	private BubbleMath() {
	}

	/** Ticks a line stays over the head: about three seconds, a little longer for a long one. */
	public static int ticks(int characters) {
		return Math.clamp(40 + characters, MIN_TICKS, MAX_TICKS);
	}

	/** How opaque a bubble of this life is at this age (ms): 0 to 1, fading in at first and out at the end. */
	public static double alpha(long age, long life) {
		if (age < 0L || age >= life) {
			return 0.0;
		}

		double in = Math.min(1.0, age / (double) FADE_IN);
		double out = Math.min(1.0, (life - age) / (double) FADE_OUT);
		return Math.min(in, out);
	}

	/** How far a chant's bubble is shaken now (ms of its life): x, then y, in pixels. */
	public static double[] shake(long age) {
		double seconds = age / 1000.0;
		return new double[] {SHAKE * Math.sin(seconds * SHAKE_X * 2.0 * Math.PI), SHAKE * Math.sin(seconds * SHAKE_Y * 2.0 * Math.PI + 1.0)};
	}

	/** Whether a bubble this far off is seen. */
	public static boolean heard(double distance) {
		return distance <= HEAR;
	}
}
