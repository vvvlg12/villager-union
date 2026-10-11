package com.vvvlg.fairtrade.speech;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * When a rally chants and who: no more often than once every few seconds (rallies.chant_seconds), mostly one villager,
 * now and then a chorus: a few of them the same line, one a moment after the other.
 */
public final class ChantSchedule {
	/** The fewest seconds between two chants of a rally, whatever the config says. */
	public static final int MIN_SECONDS = 2;
	/** One chant in this many is a chorus, when two or more villagers rally. */
	public static final int CHORUS_ONE_IN = 4;
	public static final int MAX_CHORUS = 4;
	/** Ticks between two voices of a chorus, and how much more it may be. */
	public static final int CHORUS_GAP = 6;
	public static final int CHORUS_JITTER = 3;

	private ChantSchedule() {
	}

	/** Ticks between two chants of a rally, the config's seconds kept to at least {@link #MIN_SECONDS}. */
	public static int interval(int seconds) {
		return Math.max(MIN_SECONDS, seconds) * 20;
	}

	/**
	 * Whether the rally chants now: it never did (last below 0), or the interval has passed. The game time set back
	 * (a command) starts the count anew rather than silencing the rally.
	 */
	public static boolean due(long now, long last, int seconds) {
		return last < 0L || now < last || now - last >= interval(seconds);
	}

	/**
	 * The voices of a chant, as the ticks each comes after the first: one voice ([0]), or a chorus of two to four (as
	 * many as rally, at most {@link #MAX_CHORUS}), each {@link #CHORUS_GAP} to {@link #CHORUS_GAP} + {@link #CHORUS_JITTER}
	 * ticks after the one before. None when nobody rallies.
	 */
	public static List<Integer> voices(int rallying, IntUnaryOperator random) {
		if (rallying <= 0) {
			return List.of();
		}

		boolean chorus = rallying >= 2 && random.applyAsInt(CHORUS_ONE_IN) == 0;
		int count = chorus ? 2 + random.applyAsInt(Math.min(MAX_CHORUS, rallying) - 1) : 1;
		List<Integer> delays = new ArrayList<>();
		int at = 0;
		for (int i = 0; i < count; i++) {
			delays.add(at);
			at += CHORUS_GAP + random.applyAsInt(CHORUS_JITTER + 1);
		}

		return delays;
	}
}
