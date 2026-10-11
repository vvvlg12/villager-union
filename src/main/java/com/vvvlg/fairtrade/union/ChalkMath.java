package com.vvvlg.fairtrade.union;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * Chalk on the union tablet's board, without the screen: lines laid pixel by pixel and moved a little off the straight
 * like a hand draws them, and chalk that doesn't cover evenly. Everything comes from a fixed seed, so the picture is the
 * same every frame and doesn't shiver.
 */
public final class ChalkMath {
	/** A wobble changes direction about this often, in pixels along the line. */
	public static final double WOBBLE_PERIOD = 9.0;
	/** Chalk leaves this share of a line's pixels out, at random. */
	private static final double GAPS = 0.07;
	/** Chalk's alpha: from this much to fully there. */
	private static final int MIN_ALPHA = 0x90;

	private ChalkMath() {
	}

	/** A number from -1 to 1 that depends only on the seed and the index (SplitMix64's finaliser). */
	public static double noise(long seed, long index) {
		long z = seed + index * 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		z ^= z >>> 31;
		return (z >>> 11) * 0x1.0p-53 * 2.0 - 1.0;
	}

	/** 0 to 1 eased at both ends: the smoothing between two random offsets. */
	public static double smoothstep(double t) {
		double x = Math.clamp(t, 0.0, 1.0);
		return x * x * (3.0 - 2.0 * x);
	}

	/**
	 * How far a hand drawn line is off the straight at a distance along it, from -1 to 1: random offsets every period
	 * pixels, smoothed in between, so the line bends gently instead of jittering pixel by pixel.
	 */
	public static double wobble(long seed, double along, double period) {
		double at = along / Math.max(1.0E-6, period);
		long knot = (long) Math.floor(at);
		double between = smoothstep(at - knot);
		double from = noise(seed, knot);
		double to = noise(seed, knot + 1);
		return from + (to - from) * between;
	}

	/** The pixels of a straight line from one point to the other, both ends included (Bresenham). */
	public static List<int[]> line(int x0, int y0, int x1, int y1) {
		List<int[]> pixels = new ArrayList<>();
		int dx = Math.abs(x1 - x0);
		int dy = -Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int error = dx + dy;
		int x = x0;
		int y = y0;
		while (true) {
			pixels.add(new int[] {x, y});
			if (x == x1 && y == y1) {
				return pixels;
			}

			int twice = error * 2;
			if (twice >= dy) {
				error += dy;
				x += sx;
			}

			if (twice <= dx) {
				error += dx;
				y += sy;
			}
		}
	}

	/**
	 * A chalk stroke from one point to the other: the line's pixels moved across it by up to amplitude pixels, a hand's
	 * wobble that is the same for the same seed. The ends stay where they are, so strokes meet.
	 */
	public static List<int[]> stroke(long seed, int x0, int y0, int x1, int y1, double amplitude) {
		List<int[]> straight = line(x0, y0, x1, y1);
		boolean flat = Math.abs(x1 - x0) >= Math.abs(y1 - y0);
		List<int[]> pixels = new ArrayList<>(straight.size());
		int last = straight.size() - 1;
		for (int i = 0; i <= last; i++) {
			// Fades to nothing at the ends.
			double ends = last == 0 ? 0.0 : Math.min(1.0, Math.min(i, last - i) / 3.0);
			int off = (int) Math.round(wobble(seed, i, WOBBLE_PERIOD) * amplitude * ends);
			int[] p = straight.get(i);
			pixels.add(flat ? new int[] {p[0], p[1] + off} : new int[] {p[0] + off, p[1]});
		}

		return pixels;
	}

	/** The chalk's alpha at a pixel of a stroke: uneven, and now and then nothing (0), where it skipped. */
	public static int alpha(long seed, long index) {
		double n = (noise(seed ^ 0x5DEECE66DL, index) + 1.0) / 2.0;
		if (n < GAPS) {
			return 0;
		}

		return MIN_ALPHA + (int) Math.round((n - GAPS) / (1.0 - GAPS) * (0xFF - MIN_ALPHA));
	}

	/** The colour (0xRRGGBB) with the alpha in front. */
	public static int argb(int rgb, int alpha) {
		return Math.clamp(alpha, 0, 0xFF) << 24 | rgb & 0xFFFFFF;
	}

	/** How many of the count come out at a share of the drawing (0 to 1): letters of a word, pixels of a stroke. */
	public static int shown(int count, double progress) {
		if (progress >= 1.0) {
			return count;
		}

		return progress <= 0.0 ? 0 : Math.min(count, (int) Math.ceil(count * progress));
	}

	/**
	 * Words laid in lines no wider than the width (measure: a text's width), a word too long for a line on its own
	 * line, cut to fit.
	 */
	public static List<String> wrap(String text, int width, ToIntFunction<String> measure) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		for (String word : text.trim().split("\\s+")) {
			if (word.isEmpty()) {
				continue;
			}

			String longer = line.isEmpty() ? word : line + " " + word;
			if (measure.applyAsInt(longer) <= width) {
				line.setLength(0);
				line.append(longer);
				continue;
			}

			if (!line.isEmpty()) {
				lines.add(line.toString());
			}

			line.setLength(0);
			line.append(fit(word, width, measure));
		}

		if (!line.isEmpty()) {
			lines.add(line.toString());
		}

		return lines;
	}

	/** The text cut short to the width, with ".." where it was cut. */
	public static String fit(String text, int width, ToIntFunction<String> measure) {
		if (measure.applyAsInt(text) <= width) {
			return text;
		}

		for (int end = text.length() - 1; end > 0; end--) {
			String cut = text.substring(0, end) + "..";
			if (measure.applyAsInt(cut) <= width) {
				return cut;
			}
		}

		return "";
	}

	/** Whether the pixel at the index along a dashed line is drawn: dashes of the length with gaps as long. */
	public static boolean dash(int index, int length) {
		return Math.floorMod(index, 2 * Math.max(1, length)) < Math.max(1, length);
	}
}
