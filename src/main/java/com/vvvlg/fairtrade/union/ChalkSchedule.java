package com.vvvlg.fairtrade.union;

import java.util.List;

/**
 * When what is drawn on the union tablet's board, by real time in milliseconds (not ticks, so it runs as smooth as
 * the frames): the board slides up from below, then the marks (strokes, words, little pictures) are drawn one after
 * another, each taking a share of the drawing time by how long it is.
 */
public final class ChalkSchedule {
	/** The board slides in this long. */
	public static final double SLIDE_MS = 300.0;
	/** All the marks of a page are drawn in this long. */
	public static final double DRAW_MS = 1500.0;
	/** The chalk's scratch is heard no more often than this. */
	public static final double SOUND_MS = 160.0;

	/** Where each mark starts and ends, as shares of the drawing time. */
	private final double[] starts;
	private final double[] ends;

	/** @param weights  how long each mark is (pixels of a stroke, letters of a word), in drawing order */
	public ChalkSchedule(List<Integer> weights) {
		this.starts = new double[weights.size()];
		this.ends = new double[weights.size()];
		double total = 0.0;
		for (int weight : weights) {
			total += Math.max(1, weight);
		}

		double at = 0.0;
		for (int i = 0; i < weights.size(); i++) {
			this.starts[i] = at / total;
			at += Math.max(1, weights.get(i));
			this.ends[i] = at / total;
		}
	}

	public int size() {
		return this.starts.length;
	}

	/** How much of the mark is drawn (0 to 1) a time into the drawing. */
	public double progress(int mark, double drawMs) {
		double t = drawMs / DRAW_MS;
		if (mark < 0 || mark >= this.starts.length || t >= this.ends[mark]) {
			return 1.0;
		}

		if (t <= this.starts[mark]) {
			return 0.0;
		}

		return (t - this.starts[mark]) / Math.max(1.0E-9, this.ends[mark] - this.starts[mark]);
	}

	/** Every mark is drawn. */
	public static boolean drawn(double drawMs) {
		return drawMs >= DRAW_MS;
	}

	/** Eases out: fast at first, slowing down to a stop at 1. */
	public static double easeOutCubic(double t) {
		double x = 1.0 - Math.clamp(t, 0.0, 1.0);
		return 1.0 - x * x * x;
	}

	/** How far below its place the board still is a time after opening: the whole distance at first, 0 once it is in. */
	public static int slideOffset(double ms, int distance) {
		return (int) Math.round((1.0 - easeOutCubic(ms / SLIDE_MS)) * distance);
	}

	/** Whether the board has slid into place. */
	public static boolean slidIn(double ms) {
		return ms >= SLIDE_MS;
	}

	/** Time into the drawing a time after opening: drawing starts once the board is in; never negative. */
	public static double drawTime(double ms) {
		return Math.max(0.0, ms - SLIDE_MS);
	}

	/** Whether the chalk's scratch may be heard again: drawing, and long enough since the last time. */
	public static boolean soundDue(double lastSoundMs, double drawMs) {
		return drawMs > 0.0 && !drawn(drawMs) && drawMs - lastSoundMs >= SOUND_MS;
	}
}
