package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.union.ChalkMath;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import org.jspecify.annotations.Nullable;

/**
 * A slate board in a wooden frame, as the union tablet and the elder's slate draw it: a shadow, the frame with its
 * grain, the slate with faint smears of old chalk wiped off, two sticks of chalk on the ledge. The grain and the smears
 * are the same every time for the same size.
 */
final class ChalkBoard {
	static final int FRAME = 6;
	/** The size the grain's and smears' counts are reckoned against. */
	private static final int BASE_W = 300;
	private static final int BASE_H = 210;
	/** The tablet's item texture's colours. */
	private static final int WOOD = 0xFF6B4423;
	private static final int WOOD_LIGHT = 0xFF8E5F35;
	private static final int WOOD_DARK = 0xFF4A2E17;
	private static final int WOOD_GRAIN = 0xFF5A3A1C;
	static final int SLATE = 0xFF1E3B33;
	private static final int SLATE_LIGHT = 0xFF2E5E4E;
	private static final int SHADOW = 0x66000000;
	/** Old chalk wiped off, faintly there. */
	private static final int DUST = 0x10FFFFFF;
	static final long SEED = 0x7AB1E7C4A1L;

	private int @Nullable [] size;
	private List<int[]> grain = List.of();
	private List<int[]> smudges = List.of();

	/** Draws the board with its slate at x, y, w by h. */
	void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
		graphics.fill(x - FRAME + 3, y - FRAME + 3, x + w + FRAME + 3, y + h + FRAME + 3, SHADOW);
		graphics.fill(x - FRAME, y - FRAME, x + w + FRAME, y + h + FRAME, WOOD_DARK);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x + w + FRAME - 1, y + h + FRAME - 1, WOOD);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x + w + FRAME - 1, y - FRAME + 2, WOOD_LIGHT);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x - FRAME + 2, y + h + FRAME - 1, WOOD_LIGHT);
		this.texture(w, h);
		for (int[] streak : this.grain) {
			graphics.fill(x + streak[0], y + streak[1], x + streak[0] + streak[2], y + streak[1] + streak[3], WOOD_GRAIN);
		}

		graphics.fill(x - 1, y - 1, x + w + 1, y + h + 1, WOOD_DARK);
		graphics.fill(x, y, x + w, y + h, SLATE);
		graphics.fill(x, y, x + w, y + 1, SLATE_LIGHT);
		for (int[] smudge : this.smudges) {
			graphics.fill(x + smudge[0], y + smudge[1], x + smudge[0] + smudge[2], y + smudge[1] + smudge[3], DUST);
		}

		// Two sticks of chalk on the frame's ledge.
		graphics.fill(x + w - 52, y + h + 2, x + w - 38, y + h + 4, 0xFF000000 | Chalk.WHITE);
		graphics.fill(x + w - 32, y + h + 2, x + w - 22, y + h + 4, 0xFF000000 | Chalk.RED);
	}

	/** The frame's grain and the slate's smudges for a board of this size. */
	private void texture(int width, int height) {
		if (this.size != null && this.size[0] == width && this.size[1] == height) {
			return;
		}

		this.size = new int[] {width, height};
		this.grain = grain(width, height);
		this.smudges = smudges(width, height);
	}

	/** Darker streaks along the frame's four sides. */
	private static List<int[]> grain(int width, int height) {
		List<int[]> streaks = new ArrayList<>();
		long seed = SEED ^ 0x6A09E667L;
		for (int i = 0; i < 28 + (width + height - BASE_W - BASE_H) / 20; i++) {
			double along = (ChalkMath.noise(seed, i * 3L) + 1.0) / 2.0;
			int length = 8 + (int) Math.round((ChalkMath.noise(seed, i * 3L + 1) + 1.0) * 14.0);
			int across = (int) Math.round(ChalkMath.noise(seed, i * 3L + 2) + 1.0);
			switch (i % 4) {
				case 0 -> streaks.add(new int[] {-FRAME + 2 + (int) (along * (width + 2 * FRAME - 4 - length)), -FRAME + 2 + across, length, 1});
				case 1 -> streaks.add(new int[] {-FRAME + 2 + (int) (along * (width + 2 * FRAME - 4 - length)), height + 1 + across, length, 1});
				case 2 -> streaks.add(new int[] {-FRAME + 2 + across, (int) (along * (height - length)), 1, length});
				default -> streaks.add(new int[] {width + 1 + across, (int) (along * (height - length)), 1, length});
			}
		}

		return List.copyOf(streaks);
	}

	/** Old chalk wiped off with a cloth: faint smears of streaks, each a little longer or shorter, ragged at the ends. */
	private static List<int[]> smudges(int boardWidth, int boardHeight) {
		List<int[]> streaks = new ArrayList<>();
		long seed = SEED ^ 0xBB67AE85L;
		int count = 9 * boardWidth * boardHeight / (BASE_W * BASE_H);
		for (int i = 0; i < count; i++) {
			int width = 24 + (int) Math.round((ChalkMath.noise(seed, i * 4L) + 1.0) * 20.0);
			int height = 4 + (int) Math.round((ChalkMath.noise(seed, i * 4L + 1) + 1.0) * 3.0);
			int x = 6 + (int) ((ChalkMath.noise(seed, i * 4L + 2) + 1.0) / 2.0 * (boardWidth - 24 - width));
			int y = 6 + (int) ((ChalkMath.noise(seed, i * 4L + 3) + 1.0) / 2.0 * (boardHeight - 12 - height));
			for (int row = 0; row < height; row++) {
				long at = i * 64L + row;
				int start = (int) Math.round((ChalkMath.noise(seed ^ 0x3C6EF372L, at) + 1.0) * 5.0);
				int end = width - (int) Math.round((ChalkMath.noise(seed ^ 0xA54FF53AL, at) + 1.0) * 7.0);
				// The smear slants a little, as the cloth went.
				int shift = row * 2;
				if (end > start) {
					streaks.add(new int[] {x + start + shift, y + row, end - start, 1});
				}
			}
		}

		return List.copyOf(streaks);
	}
}
