package com.vvvlg.fairtrade.client.paper;

import com.vvvlg.fairtrade.network.Signature;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The mod's papers on screen (a petition, a special order's form): a sheet with a shadow, text in ink, signatures in
 * blue pen on a dashed line, and a rubber stamp across it.
 */
public final class PaperSheet {
	public static final int PAPER = 0xFFF1E4C3;
	public static final int PAPER_EDGE = 0xFFD8C392;
	public static final int SHADOW = 0x55000000;
	public static final int INK = 0xFF2E2418;
	public static final int FADED = 0xFF7A6A52;
	public static final int PEN = 0xFF1D2C78;
	public static final int STAMP = 0xFFB3261E;
	public static final int STAMP_DONE = 0xFF2E7D32;
	private static final int HINT = 0x807A6A52;
	/** A line of text. */
	public static final int LINE = 10;

	private PaperSheet() {
	}

	/** The sheet itself: paper with a darker edge and a shadow down and to the right. */
	public static void sheet(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
		graphics.fill(x + 3, y + 3, x + width + 3, y + height + 3, SHADOW);
		graphics.fill(x, y, x + width, y + height, PAPER_EDGE);
		graphics.fill(x + 1, y + 1, x + width - 1, y + height - 1, PAPER);
	}

	/** Word-wrapped text; returns the y under it. */
	public static int paragraph(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int width, int color) {
		for (FormattedCharSequence line : font.split(text, width)) {
			graphics.text(font, line, x, y, color, false);
			y += LINE;
		}

		return y;
	}

	/** How tall {@link #paragraph} writes the text. */
	public static int height(Font font, Component text, int width) {
		return font.split(text, width).size() * LINE;
	}

	/**
	 * A signature line ({@link Signature#WIDTH} x {@link Signature#HEIGHT}, its top left at x, y): the label above it,
	 * the dashed line, a faint hint while it is to be signed and empty, and the signature in pen.
	 */
	public static void signature(GuiGraphicsExtractor graphics, Font font, Component label, int x, int y, List<Integer> signature, boolean hint) {
		int w = Signature.WIDTH;
		int h = Signature.HEIGHT;
		graphics.text(font, label, x, y - LINE, FADED, false);
		for (int dash = 0; dash < w; dash += 4) {
			graphics.fill(x + dash, y + h - 6, x + Math.min(w, dash + 2), y + h - 5, FADED);
		}

		if (signature.isEmpty() && hint) {
			graphics.text(font, Component.translatable("fairtrade.petition.sign_hint"), x + 4, y + h - 16, HINT, false);
		}

		int last = -1;
		for (int point : signature) {
			int px = x + Signature.x(point);
			int py = y + Signature.y(point);
			if (last < 0 || Signature.startsStroke(point)) {
				graphics.fill(px, py, px + 1, py + 1, PEN);
			} else {
				line(graphics, x + Signature.x(last), y + Signature.y(last), px, py);
			}

			last = point;
		}
	}

	/** A pen stroke from one point to the next, a pixel at a time. */
	private static void line(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1) {
		int dx = Math.abs(x1 - x0);
		int dy = -Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int error = dx + dy;
		while (true) {
			graphics.fill(x0, y0, x0 + 1, y0 + 1, PEN);
			if (x0 == x1 && y0 == y1) {
				return;
			}

			int twice = error * 2;
			if (twice >= dy) {
				error += dy;
				x0 += sx;
			}

			if (twice <= dx) {
				error += dx;
				y0 += sy;
			}
		}
	}

	/** A word stamped across the sheet at a slant, twice the size of the text, like a rubber stamp: REFUSED, DONE. */
	public static void stamp(GuiGraphicsExtractor graphics, Font font, Component word, float centerX, float centerY, int color) {
		Component stamp = word.copy().withStyle(ChatFormatting.BOLD);
		int w = font.width(stamp);
		graphics.pose().pushMatrix();
		graphics.pose().translate(centerX, centerY);
		graphics.pose().rotate(-0.3F);
		graphics.pose().scale(2.0F, 2.0F);
		graphics.outline(-w / 2 - 4, -8, w + 8, 16, color);
		graphics.text(font, stamp, -w / 2, -4, color, false);
		graphics.pose().popMatrix();
	}
}
