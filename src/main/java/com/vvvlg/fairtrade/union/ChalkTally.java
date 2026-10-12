package com.vvvlg.fairtrade.union;

import java.util.ArrayList;
import java.util.List;

/**
 * Points counted in chalk the way a tally is kept, for survival (the tablet shows no numbers there): sticks in groups of
 * five, the fifth across the other four.
 */
public final class ChalkTally {
	/** Sticks drawn at most; more are shown as these and a sign that there are more. */
	public static final int MAX = 30;
	/** Pixels from one stick to the next, and from one group of five to the next. */
	private static final int STICK = 2;
	private static final int GROUP = 11;

	private ChalkTally() {
	}

	/** The strokes ({x0, y0, x1, y1}) of the tally, from the top left corner, the sticks this high; at most {@link #MAX}. */
	public static List<int[]> strokes(int count, int x, int y, int height) {
		List<int[]> strokes = new ArrayList<>();
		int shown = Math.clamp(count, 0, MAX);
		for (int group = 0; group * 5 < shown; group++) {
			int left = x + group * GROUP;
			int sticks = Math.min(5, shown - group * 5);
			for (int i = 0; i < Math.min(4, sticks); i++) {
				strokes.add(new int[] {left + i * STICK, y, left + i * STICK, y + height - 1});
			}

			if (sticks == 5) {
				strokes.add(new int[] {left - 1, y + height - 2, left + 3 * STICK + 1, y + 1});
			}
		}

		return strokes;
	}

	/** How wide the tally is, in pixels; 0 for none. */
	public static int width(int count) {
		int right = 0;
		for (int[] stroke : strokes(count, 0, 0, 2)) {
			right = Math.max(right, Math.max(stroke[0], stroke[2]) + 1);
		}

		return right;
	}

	/** Whether there are more than the tally shows. */
	public static boolean more(int count) {
		return count > MAX;
	}
}
