package com.vvvlg.fairtrade.client.fish;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * The faces on the chess screen: the Stalefish (a dried cod in round glasses, facing the board) and the ginger cat, each
 * 24 by 24, drawn twice as large. They are worked out here from circles and lines, pixel by pixel: no texture, nothing
 * copied. Each comes with its mouth open or shut and its eyes open or closed, so it can talk and blink.
 */
public final class Portraits {
	public static final int SIZE = 24;
	public static final int SCALE = 2;
	private static final int[][] FISH = new int[4][];
	private static final int[][] CAT = new int[4][];

	private Portraits() {
	}

	/** Draws the fish at x, y; {@code talking} opens its mouth, {@code blink} shuts its eyes. */
	public static void fish(GuiGraphicsExtractor graphics, int x, int y, boolean talking, boolean blink) {
		int which = (talking ? 1 : 0) + (blink ? 2 : 0);
		if (FISH[which] == null) {
			FISH[which] = fish(talking, blink);
		}

		draw(graphics, FISH[which], x, y);
	}

	public static void cat(GuiGraphicsExtractor graphics, int x, int y, boolean talking, boolean blink) {
		int which = (talking ? 1 : 0) + (blink ? 2 : 0);
		if (CAT[which] == null) {
			CAT[which] = cat(talking, blink);
		}

		draw(graphics, CAT[which], x, y);
	}

	/** Each row in runs of one colour, so a face is a few dozen fills. */
	private static void draw(GuiGraphicsExtractor graphics, int[] pixels, int x, int y) {
		for (int row = 0; row < SIZE; row++) {
			int start = 0;
			for (int col = 1; col <= SIZE; col++) {
				if (col == SIZE || pixels[row * SIZE + col] != pixels[row * SIZE + start]) {
					int color = pixels[row * SIZE + start];
					if ((color >>> 24) != 0) {
						graphics.fill(x + start * SCALE, y + row * SCALE, x + col * SCALE, y + (row + 1) * SCALE, color);
					}

					start = col;
				}
			}
		}
	}

	// ---- The Stalefish -------------------------------------------------------------------------------------------------

	private static int[] fish(boolean talking, boolean blink) {
		int[] p = frame(0xFF4E3524, 0xFF2A1C12);
		double cx = 12.5;
		double cy = 13.0;
		// The body, back darker and belly paler, dried in spots.
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				if (inEllipse(x, y, cx, cy, 9.0, 5.5)) {
					double v = y + 0.5;
					set(p, x, y, v < cy - 1.5 ? 0xFFA9824C : v > cy + 2.0 ? 0xFFE6CF98 : 0xFFC9A46A);
				}
			}
		}

		// The dorsal fin, and the tail beyond the body.
		for (int x = 11; x <= 15; x++) {
			set(p, x, 7, 0xFF8C6A3A);
		}

		for (int x = 12; x <= 14; x++) {
			set(p, x, 6, 0xFF8C6A3A);
		}

		for (int x = 20; x <= 22; x++) {
			int half = (int) Math.round((x - 19) * 1.4);
			for (int y = (int) cy - half; y <= (int) cy + half; y++) {
				set(p, x, y, 0xFFB48E55);
			}
		}

		outline(p, c -> c == 0xFFA9824C || c == 0xFFE6CF98 || c == 0xFFC9A46A || c == 0xFFB48E55 || c == 0xFF8C6A3A, 0xFF5A3F22);
		// The gill, and the dried spots.
		for (int y = 11; y <= 15; y++) {
			set(p, y == 11 || y == 15 ? 11 : 10, y, 0xFF8C6A3A);
		}

		int[][] spots = {{14, 12}, {17, 14}, {12, 15}, {16, 11}, {18, 12}};
		for (int[] spot : spots) {
			set(p, spot[0], spot[1], 0xFF9A7442);
		}

		// The mouth, at the front.
		if (talking) {
			set(p, 3, 14, 0xFF7A2E24);
			set(p, 4, 14, 0xFF7A2E24);
			set(p, 3, 15, 0xFF7A2E24);
			set(p, 4, 15, 0xFF5A2A1E);
			set(p, 3, 16, 0xFF5A3F22);
		} else {
			for (int x = 3; x <= 5; x++) {
				set(p, x, 14, 0xFF5A2A1E);
			}
		}

		// The round glasses, an arm going back over the head.
		for (int x = 10; x <= 13; x++) {
			set(p, x, 11, 0xFF151515);
		}

		for (int y = 8; y <= 15; y++) {
			for (int x = 4; x <= 11; x++) {
				double d = Math.hypot(x + 0.5 - 7.5, y + 0.5 - 11.5);
				if (d <= 2.7 && d > 1.7) {
					set(p, x, y, 0xFF151515);
				} else if (d <= 1.7) {
					set(p, x, y, 0xFFD7EEF5);
				}
			}
		}

		if (blink) {
			set(p, 6, 11, 0xFFC9A46A);
			set(p, 7, 11, 0xFFC9A46A);
			set(p, 8, 11, 0xFFC9A46A);
			set(p, 6, 12, 0xFF3A2A1A);
			set(p, 7, 12, 0xFF3A2A1A);
			set(p, 8, 12, 0xFF3A2A1A);
		} else {
			set(p, 6, 11, 0xFF101010);
			set(p, 6, 12, 0xFF101010);
			set(p, 8, 10, 0xFFFFFFFF);
		}

		return p;
	}

	// ---- The ginger cat ------------------------------------------------------------------------------------------------

	private static int[] cat(boolean talking, boolean blink) {
		int[] p = frame(0xFF2E3B4A, 0xFF1A2430);
		int orange = 0xFFE38B3D;
		// The ears first, the head over them.
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				if (inTriangle(x + 0.5, y + 0.5, 4.0, 3.0, 3.5, 11.0, 10.5, 8.0) || inTriangle(23.0 - x + 0.5, y + 0.5, 4.0, 3.0, 3.5, 11.0, 10.5, 8.0)) {
					set(p, x, y, orange);
				}

				if (inEllipse(x, y, 11.5, 14.5, 8.5, 7.0)) {
					set(p, x, y, orange);
				}
			}
		}

		outline(p, c -> c == orange, 0xFF7A3E14);
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				if (inTriangle(x + 0.5, y + 0.5, 5.0, 5.5, 5.0, 10.0, 8.5, 8.5) || inTriangle(23.0 - x + 0.5, y + 0.5, 5.0, 5.5, 5.0, 10.0, 8.5, 8.5)) {
					set(p, x, y, 0xFFF0A3A0);
				}

				if (inEllipse(x, y, 11.5, 17.5, 4.0, 2.6)) {
					set(p, x, y, 0xFFF7E3BE);
				}
			}
		}

		// The stripes on the forehead and the cheeks.
		int stripe = 0xFFB45A22;
		int[][] stripes = {{9, 9}, {9, 10}, {11, 8}, {11, 9}, {11, 10}, {12, 8}, {12, 9}, {12, 10}, {14, 9}, {14, 10}, {4, 14}, {5, 14}, {18, 14}, {19, 14}};
		for (int[] s : stripes) {
			set(p, s[0], s[1], stripe);
		}

		// The eyes, half shut and pleased with themselves.
		for (int side = 0; side < 2; side++) {
			int ex = side == 0 ? 7 : 14;
			for (int x = ex; x <= ex + 2; x++) {
				if (blink) {
					set(p, x, 12, 0xFFC9722F);
					set(p, x, 13, 0xFF3A2010);
				} else {
					set(p, x, 12, 0xFFC9722F);
					set(p, x, 13, x == ex + 1 ? 0xFF1A1A1A : 0xFF8EDC5A);
				}
			}
		}

		// The nose, the mouth and the whiskers.
		set(p, 11, 16, 0xFFE87C8A);
		set(p, 12, 16, 0xFFE87C8A);
		set(p, 11, 17, 0xFF5A2A1E);
		set(p, 12, 17, 0xFF5A2A1E);
		if (talking) {
			set(p, 11, 18, 0xFF8A2E2E);
			set(p, 12, 18, 0xFF8A2E2E);
			set(p, 11, 19, 0xFF5A2A1E);
			set(p, 12, 19, 0xFF5A2A1E);
		} else {
			set(p, 10, 18, 0xFF5A2A1E);
			set(p, 13, 18, 0xFF5A2A1E);
		}

		int whisker = 0xFFF5F0E6;
		for (int x = 1; x <= 5; x++) {
			set(p, x, 16, whisker);
			set(p, x, x <= 2 ? 19 : 18, whisker);
			set(p, 23 - x, 16, whisker);
			set(p, 23 - x, x <= 2 ? 19 : 18, whisker);
		}

		return p;
	}

	// ---- Drawing helpers -----------------------------------------------------------------------------------------------

	/** A plaque: a border and the inside. */
	private static int[] frame(int inside, int border) {
		int[] p = new int[SIZE * SIZE];
		for (int y = 0; y < SIZE; y++) {
			for (int x = 0; x < SIZE; x++) {
				boolean edge = x == 0 || y == 0 || x == SIZE - 1 || y == SIZE - 1;
				boolean corner = (x == 0 || x == SIZE - 1) && (y == 0 || y == SIZE - 1);
				p[y * SIZE + x] = corner ? 0 : edge ? border : inside;
			}
		}

		return p;
	}

	private static void set(int[] p, int x, int y, int color) {
		if (x > 0 && y > 0 && x < SIZE - 1 && y < SIZE - 1) {
			p[y * SIZE + x] = color;
		}
	}

	private static boolean inEllipse(int x, int y, double cx, double cy, double rx, double ry) {
		double dx = (x + 0.5 - cx) / rx;
		double dy = (y + 0.5 - cy) / ry;
		return dx * dx + dy * dy <= 1.0;
	}

	private static boolean inTriangle(double px, double py, double ax, double ay, double bx, double by, double cx, double cy) {
		double d1 = (px - bx) * (ay - by) - (ax - bx) * (py - by);
		double d2 = (px - cx) * (by - cy) - (bx - cx) * (py - cy);
		double d3 = (px - ax) * (cy - ay) - (cx - ax) * (py - ay);
		boolean negative = d1 < 0 || d2 < 0 || d3 < 0;
		boolean positive = d1 > 0 || d2 > 0 || d3 > 0;
		return !(negative && positive);
	}

	/** Pixels of the shape next to one outside it become its outline. */
	private static void outline(int[] p, java.util.function.IntPredicate shape, int color) {
		int[] copy = p.clone();
		for (int y = 1; y < SIZE - 1; y++) {
			for (int x = 1; x < SIZE - 1; x++) {
				if (!shape.test(copy[y * SIZE + x])) {
					continue;
				}

				boolean edge = !shape.test(copy[(y - 1) * SIZE + x]) || !shape.test(copy[(y + 1) * SIZE + x])
					|| !shape.test(copy[y * SIZE + x - 1]) || !shape.test(copy[y * SIZE + x + 1]);
				if (edge) {
					p[y * SIZE + x] = color;
				}
			}
		}
	}
}
