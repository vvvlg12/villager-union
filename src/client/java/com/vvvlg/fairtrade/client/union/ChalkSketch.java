package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.union.ChalkIcons;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.chat.Component;

/**
 * Marks of chalk laid out on the union tablet's board, in drawing order, each with its own seed (so the picture is the
 * same every frame), and the places on the board that explain themselves on hover. The board draws them one after
 * another, each as far as its share of the drawing time has got (see {@link com.vvvlg.fairtrade.union.ChalkSchedule}).
 */
final class ChalkSketch {
	/** A letter takes as long to write as this many pixels of a stroke to draw. */
	static final int LETTER = 5;
	private static final long SEED = 0x7AB1E7C4A1L;

	private final long page;
	private final List<Mark> marks = new ArrayList<>();
	private final List<Hint> hints = new ArrayList<>();

	/** @param page  which page: the same page gets the same strokes */
	ChalkSketch(long page) {
		this.page = page;
	}

	@FunctionalInterface
	interface Draw {
		void draw(Chalk chalk, double progress);
	}

	/** One mark of chalk: how long it takes (pixels, or letters times {@link #LETTER}) and how it is drawn. */
	record Mark(int weight, Draw draw) {
	}

	/** A place on the board that explains itself on hover. */
	record Hint(int x, int y, int width, int height, List<Component> lines) {
		boolean over(double mouseX, double mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
		}
	}

	List<Mark> marks() {
		return List.copyOf(this.marks);
	}

	List<Hint> hints() {
		return List.copyOf(this.hints);
	}

	List<Integer> weights() {
		return this.marks.stream().map(Mark::weight).toList();
	}

	private long seed() {
		return SEED ^ this.page * 0x9E3779B97F4A7C15L ^ this.marks.size() * 0xC2B2AE3D27D4EB4FL;
	}

	void stroke(int x0, int y0, int x1, int y1, int rgb) {
		long seed = this.seed();
		List<int[]> pixels = Chalk.stroke(seed, x0, y0, x1, y1);
		this.marks.add(new Mark(pixels.size(), (chalk, progress) -> chalk.pixels(pixels, rgb, seed, progress, false)));
	}

	void dashed(int x0, int y0, int x1, int y1, int rgb) {
		long seed = this.seed();
		List<int[]> pixels = Chalk.steady(seed, x0, y0, x1, y1);
		this.marks.add(new Mark(pixels.size(), (chalk, progress) -> chalk.pixels(pixels, rgb, seed, progress, true)));
	}

	void hatch(int x, int y, int width, int height, double filled, int rgb) {
		long seed = this.seed();
		List<int[]> pixels = Chalk.hatch(seed, x, y, width, height, filled);
		if (!pixels.isEmpty()) {
			this.marks.add(new Mark(pixels.size() / 2, (chalk, progress) -> chalk.pixels(pixels, rgb, seed, progress, false)));
		}
	}

	void text(String text, int x, int y, int rgb) {
		if (!text.isEmpty()) {
			long seed = this.seed();
			this.marks.add(new Mark(Chalk.letters(text) * LETTER, (chalk, progress) -> chalk.text(text, x, y, rgb, seed, progress)));
		}
	}

	void picture(String[] rows, int x, int y, int rgb) {
		long seed = this.seed();
		this.marks.add(new Mark(Chalk.dots(rows), (chalk, progress) -> chalk.picture(rows, x, y, rgb, seed, progress)));
	}

	/**
	 * A sign ({@link ChalkIcons}) this many pixels across, its top left at x, y: stroke after stroke, each a steady
	 * line drawn from its start, as a hand draws a little picture.
	 */
	void icon(List<ChalkIcons.Stroke> strokes, int x, int y, int size, int rgb) {
		for (ChalkIcons.Stroke stroke : strokes) {
			this.line(x + ChalkIcons.scale(stroke.x0(), size), y + ChalkIcons.scale(stroke.y0(), size), x + ChalkIcons.scale(stroke.x1(), size),
				y + ChalkIcons.scale(stroke.y1(), size), rgb);
		}
	}

	/** A straighter stroke: a hand drawing a box takes more care. */
	void line(int x0, int y0, int x1, int y1, int rgb) {
		long seed = this.seed();
		List<int[]> pixels = Chalk.steady(seed, x0, y0, x1, y1);
		this.marks.add(new Mark(pixels.size(), (chalk, progress) -> chalk.pixels(pixels, rgb, seed, progress, false)));
	}

	/** A box drawn round, stroke by stroke, the corners a little open like a hand's. */
	void box(int x, int y, int width, int height, int rgb) {
		this.line(x + 1, y, x + width - 2, y, rgb);
		this.line(x + width - 1, y + 1, x + width - 1, y + height - 2, rgb);
		this.line(x + width - 2, y + height - 1, x + 1, y + height - 1, rgb);
		this.line(x, y + height - 2, x, y + 1, rgb);
	}

	/** A ring round a point, of eight strokes. */
	void ring(int x, int y, int radius, int rgb) {
		int[][] corners = new int[8][];
		for (int i = 0; i < 8; i++) {
			double angle = Math.PI * 2.0 * i / 8.0;
			corners[i] = new int[] {x + (int) Math.round(Math.cos(angle) * radius), y + (int) Math.round(Math.sin(angle) * radius)};
		}

		for (int i = 0; i < 8; i++) {
			int[] from = corners[i];
			int[] to = corners[(i + 1) % 8];
			this.stroke(from[0], from[1], to[0], to[1], rgb);
		}
	}

	void hint(int x, int y, int width, int height, List<Component> lines) {
		this.hints.add(new Hint(x, y, width, height, List.copyOf(lines)));
	}
}
