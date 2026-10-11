package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.union.AttitudeChart;
import com.vvvlg.fairtrade.union.ChalkIcons;
import com.vvvlg.fairtrade.union.ChalkMath;
import com.vvvlg.fairtrade.union.ChalkTally;
import com.vvvlg.fairtrade.union.JournalPage;
import com.vvvlg.fairtrade.union.JournalWords;
import com.vvvlg.fairtrade.union.UnionJournal;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet's detail page, laid out in chalk on the grown board: "The village's attitude", the last two weeks as
 * a line (down in red where things got worse, up in green where better), the grumbling and rally levels dashed in red
 * near the bottom, an arrow by the last point for the trend; under it the journal by day, the newest first. In survival
 * the vertical axis has marks only and points are counted in sticks; in creative the numbers are written. What is under
 * the mouse (a point, a line of the journal) the board asks it here.
 */
final class TabletDetail {
	private static final int PAD = 10;
	private static final int LINE = 10;
	/** The sign of a line of the journal: pixels across. */
	private static final int ENTRY_ICON = 9;
	/** Room right of the chart for the trend's arrow and word. */
	private static final int TREND_ROOM = 48;
	/** The mouse finds a point this near. */
	private static final double POINT_RADIUS = 5.0;
	/** A bubble's lines are at most this wide. */
	private static final int BUBBLE_TEXT = 150;
	private static final int TALLY_H = 7;

	private final Font font;
	private final UnionJournalPayload journal;
	private final List<UnionJournal.Entry> entries;
	private final AttitudeChart.Layout chart;
	private final List<JournalPage.Line> lines;
	private final int[] board;
	private final int listX;
	private final int listTop;
	private final int listWidth;
	private final int visible;
	private final int scroll;

	private TabletDetail(Font font, UnionJournalPayload journal, AttitudeChart.Layout chart, int[] board, int listTop, int listBottom, int scroll) {
		this.font = font;
		this.journal = journal;
		this.entries = journal.journal();
		this.chart = chart;
		this.lines = JournalPage.lines(this.entries);
		this.board = board;
		this.listX = board[0] + PAD;
		this.listTop = listTop;
		this.listWidth = board[2] - 2 * PAD - 8;
		this.visible = Math.max(1, (listBottom - listTop) / LINE);
		this.scroll = Math.clamp(scroll, 0, JournalPage.maxScroll(this.lines, this.visible));
	}

	private int width(String text) {
		return this.font.width(Component.literal(text));
	}

	private String fit(String text, int width) {
		return ChalkMath.fit(text, width, this::width);
	}

	private static int rgb(AttitudeChart.Change change) {
		return switch (change) {
			case WORSE -> Chalk.RED;
			case BETTER -> Chalk.GREEN;
			case LEVEL -> Chalk.WHITE;
		};
	}

	/**
	 * Lays the page out on the board ({x, y, width, height}) below its title, as marks of the sketch, the journal
	 * scrolled by lines; listBottom: where the buttons start.
	 */
	static TabletDetail layOut(ChalkSketch sketch, Font font, int[] board, UnionJournalPayload journal, int scroll, int listBottom) {
		boolean exact = journal.exact();
		int x = board[0];
		int top = board[1] + 30;
		int left = x + PAD + (exact ? 20 : 6);
		int right = x + board[2] - PAD - TREND_ROOM;
		int height = Math.clamp((board[3] - 30 - 30 - 16) / 2, 44, 160);
		AttitudeChart.Layout chart = AttitudeChart.layout(journal.journal(), journal.points(), journal.rally(), journal.today(), journal.tick(), left, top,
			right - left, height);
		TabletDetail page = new TabletDetail(font, journal, chart, board, chart.bottom() + 4 + LINE + 6, listBottom, scroll);
		page.chart(sketch);
		page.list(sketch);
		return page;
	}

	private void chart(ChalkSketch sketch) {
		boolean exact = this.journal.exact();
		AttitudeChart.Layout chart = this.chart;
		int left = chart.left();
		int right = chart.right();
		int bottom = chart.bottom();
		int top = chart.top();

		// The axes: up is better.
		sketch.stroke(left, bottom, left, top - 4, Chalk.WHITE);
		sketch.stroke(left - 2, top - 1, left, top - 4, Chalk.WHITE);
		sketch.stroke(left + 2, top - 1, left, top - 4, Chalk.WHITE);
		sketch.stroke(left, bottom, right + 4, bottom, Chalk.WHITE);
		sketch.stroke(right + 1, bottom - 3, right + 4, bottom, Chalk.WHITE);
		sketch.stroke(right + 1, bottom + 3, right + 4, bottom, Chalk.WHITE);

		// Marks on the vertical axis; numbers in creative only.
		for (int value : AttitudeChart.ticks(chart, this.journal.murmur(), this.journal.rally(), LINE)) {
			int y = chart.y(value);
			sketch.stroke(left - 3, y, left, y, Chalk.WHITE);
			if (exact) {
				String number = Integer.toString(value);
				sketch.text(number, left - 4 - this.width(number), y - 4, Chalk.WHITE);
			}
		}

		// The days, a mark each; "two weeks ago" and "today" in survival, the days back in creative.
		long today = this.journal.today();
		long first = UnionJournal.firstDay(today);
		for (long day = first; day <= today + 1; day++) {
			int dayX = chart.dayX(day);
			sketch.stroke(dayX, bottom, dayX, bottom + 2, Chalk.WHITE);
		}

		if (exact) {
			int last = Integer.MIN_VALUE;
			for (long day = first; day <= today; day++) {
				String label = Long.toString(day - today);
				int center = (chart.dayX(day) + chart.dayX(day + 1)) / 2;
				int labelX = center - this.width(label) / 2;
				if (labelX > last + 3) {
					sketch.text(label, labelX, bottom + 4, Chalk.WHITE);
					last = labelX + this.width(label);
				}
			}
		} else {
			String ago = Component.translatable("fairtrade.tablet.chart.two_weeks_ago").getString();
			String now = Component.translatable("fairtrade.tablet.chart.today").getString();
			sketch.text(ago, left, bottom + 4, Chalk.WHITE);
			int center = (chart.dayX(today) + chart.dayX(today + 1)) / 2;
			sketch.text(now, Math.min(center - this.width(now) / 2, right - this.width(now)), bottom + 4, Chalk.WHITE);
		}

		// Near the bottom, dashed in red: where the villagers grumble and where they rally.
		int rallyY = chart.y(0);
		if (this.journal.murmur() < this.journal.rally()) {
			int murmurY = chart.y(AttitudeChart.attitude(this.journal.rally(), this.journal.murmur()));
			sketch.dashed(left + 1, murmurY, right + 2, murmurY, Chalk.RED);
			int labelY = murmurY - 9 > top ? murmurY - 9 : murmurY + 2;
			sketch.text(Component.translatable("fairtrade.tablet.chart.murmur").getString(), left + 3, labelY, Chalk.RED);
		}

		sketch.dashed(left + 1, rallyY, right + 2, rallyY, Chalk.RED);
		sketch.text(Component.translatable("fairtrade.tablet.chart.rally").getString(), left + 3, rallyY + 2, Chalk.RED);

		// The line: down in red, up in green; a dot for each entry.
		List<AttitudeChart.Point> points = chart.points();
		List<AttitudeChart.Change> segments = chart.segments();
		for (int i = 1; i < points.size(); i++) {
			AttitudeChart.Point from = points.get(i - 1);
			AttitudeChart.Point to = points.get(i);
			sketch.stroke(from.x(), from.y(), to.x(), to.y(), rgb(segments.get(i - 1)));
			if (to.event()) {
				sketch.picture(ChalkPictures.DOT, to.x() - 1, to.y() - 1, Chalk.WHITE);
			}
		}

		this.trend(sketch, points.getLast());
	}

	/** The arrow by the last point: up and green if things got better, down and red if worse, level and white; its word. */
	private void trend(ChalkSketch sketch, AttitudeChart.Point last) {
		AttitudeChart.Change trend = AttitudeChart.trend(this.entries, this.journal.points(), this.journal.today(), this.journal.tick());
		int rgb = rgb(trend);
		int x0 = last.x() + 4;
		int y0 = last.y();
		int x1 = x0 + 11;
		int y1 = y0 + switch (trend) {
			case BETTER -> -7;
			case WORSE -> 7;
			case LEVEL -> 0;
		};
		sketch.stroke(x0, y0, x1, y1, rgb);
		double angle = Math.atan2(y1 - y0, x1 - x0);
		for (double side : new double[] {-0.6, 0.6}) {
			sketch.stroke(x1 - (int) Math.round(Math.cos(angle + side) * 4.0), y1 - (int) Math.round(Math.sin(angle + side) * 4.0), x1, y1, rgb);
		}

		sketch.text(Component.translatable("fairtrade.tablet.trend." + trend.key()).getString(), x1 + 3, y1 - 4, rgb);
	}

	private void list(ChalkSketch sketch) {
		int right = this.listX + this.listWidth;
		if (this.lines.isEmpty()) {
			sketch.text(Component.translatable("fairtrade.tablet.detail.empty").getString(), this.listX, this.listTop, Chalk.WHITE);
			return;
		}

		List<UnionJournalPayload.Line> texts = this.journal.entries();
		for (int i = this.scroll; i < Math.min(this.lines.size(), this.scroll + this.visible); i++) {
			JournalPage.Line line = this.lines.get(i);
			int y = this.listTop + (i - this.scroll) * LINE;
			if (line.heading()) {
				String day = Component.translatable("fairtrade.journal.day", line.day()).getString();
				sketch.text(day, this.listX, y, Chalk.WHITE);
				sketch.dashed(this.listX + this.width(day) + 4, y + 4, right, y + 4, Chalk.WHITE);
				continue;
			}

			UnionJournal.Entry entry = this.entries.get(line.entry());
			sketch.icon(ChalkIcons.of(entry.kind()), this.listX + 4, y, ENTRY_ICON, rgb(AttitudeChart.of(entry)));
			String text = texts.get(line.entry()).text().getString() + JournalWords.times(entry.count());
			String shown = this.fit(text, right - this.listX - 14);
			sketch.text(shown, this.listX + 14, y, Chalk.WHITE);
			if (!shown.equals(text)) {
				sketch.hint(this.listX, y, this.listWidth, LINE, List.of(Component.literal(text)));
			}
		}

		int arrowX = right + 3;
		if (this.scroll > 0) {
			sketch.picture(ChalkPictures.UP, arrowX, this.listTop + 1, Chalk.WHITE);
		}

		if (this.scroll < JournalPage.maxScroll(this.lines, this.visible)) {
			sketch.picture(ChalkPictures.DOWN, arrowX, this.listTop + this.visible * LINE - 5, Chalk.WHITE);
		}
	}

	// ---- What the mouse is over ----------------------------------------------------------------------------------------

	int maxScroll() {
		return JournalPage.maxScroll(this.lines, this.visible);
	}

	int scroll() {
		return this.scroll;
	}

	/** The scroll that shows the entry's line, as near the present one as will do. */
	int scrollTo(int entry) {
		int line = JournalPage.lineOf(this.lines, entry);
		if (line < 0) {
			return this.scroll;
		}

		return Math.clamp(line < this.scroll ? line - 1 : line >= this.scroll + this.visible ? line - this.visible + 1 : this.scroll, 0, this.maxScroll());
	}

	int entries() {
		return this.entries.size();
	}

	/** The entry whose point is under the mouse, or -1. */
	int pointAt(double mouseX, double mouseY) {
		int point = AttitudeChart.pointAt(this.chart.points(), mouseX, mouseY, POINT_RADIUS);
		return point < 0 ? -1 : this.chart.points().get(point).entry();
	}

	/** The entry whose line of the journal is under the mouse, or -1 (a day's heading is none). */
	int lineAt(double mouseX, double mouseY) {
		if (mouseX < this.listX || mouseX >= this.listX + this.listWidth || mouseY < this.listTop) {
			return -1;
		}

		int index = this.scroll + (int) ((mouseY - this.listTop) / LINE);
		return index < this.lines.size() && index < this.scroll + this.visible ? this.lines.get(index).entry() : -1;
	}

	/** Where the entry's point is: {x, y}; null if it isn't on the chart. */
	int @Nullable [] point(int entry) {
		int index = this.chart.pointOf(entry);
		return index < 0 ? null : new int[] {this.chart.points().get(index).x(), this.chart.points().get(index).y()};
	}

	/** The entry's point ringed, and its line marked. */
	ChalkSketch highlight(int entry) {
		ChalkSketch sketch = new ChalkSketch(4L + entry);
		int[] point = this.point(entry);
		if (point != null) {
			sketch.ring(point[0], point[1], 5, Chalk.WHITE);
		}

		int line = JournalPage.lineOf(this.lines, entry);
		if (line >= this.scroll && line < this.scroll + this.visible) {
			int y = this.listTop + (line - this.scroll) * LINE;
			sketch.picture(new String[] {"#  ", "## ", "###", "## ", "#  "}, this.listX - 6, y + 1, Chalk.WHITE);
		}

		return sketch;
	}

	/**
	 * A chalk bubble by the entry's point: what happened, and the points it cost or forgave (sticks in survival, minus
	 * in red; the number in creative). Its box ({x, y, width, height}), to clear the board under it first.
	 */
	record Bubble(int[] box, ChalkSketch sketch) {
	}

	@Nullable Bubble bubble(int entry) {
		int[] point = this.point(entry);
		if (point == null) {
			return null;
		}

		UnionJournal.Entry journalEntry = this.entries.get(entry);
		String text = this.journal.entries().get(entry).text().getString() + JournalWords.times(journalEntry.count());
		List<String> lines = ChalkMath.wrap(text, BUBBLE_TEXT, this::width);
		int textWidth = 0;
		for (String line : lines) {
			textWidth = Math.max(textWidth, this.width(line));
		}

		int delta = journalEntry.delta();
		boolean exact = this.journal.exact();
		String number = JournalWords.signed(delta);
		int count = Math.abs(delta);
		int pointsWidth = delta == 0 ? 0 : exact ? this.width(number) : (delta < 0 ? 6 : 0) + ChalkTally.width(count) + (ChalkTally.more(count) ? 10 : 0);
		int width = Math.max(textWidth, pointsWidth) + 10;
		int height = lines.size() * LINE + (delta != 0 ? TALLY_H + 5 : 0) + 6;
		int[] board = this.board;
		// Under the title's line, inside the board.
		AttitudeChart.Bubble place = AttitudeChart.bubble(point[0], point[1], width, height, board[0] + 2, board[1] + 22, board[0] + board[2] - 2,
			board[1] + board[3] - 2);

		ChalkSketch sketch = new ChalkSketch(8L + entry);
		sketch.box(place.x(), place.y(), place.width(), place.height(), Chalk.WHITE);
		sketch.stroke(place.baseX() - 3, place.baseY(), place.tipX(), place.tipY(), Chalk.WHITE);
		sketch.stroke(place.baseX() + 3, place.baseY(), place.tipX(), place.tipY(), Chalk.WHITE);
		int y = place.y() + 4;
		for (String line : lines) {
			sketch.text(line, place.x() + 5, y, Chalk.WHITE);
			y += LINE;
		}

		if (delta != 0) {
			int x = place.x() + 5;
			int rgb = delta > 0 ? Chalk.RED : Chalk.GREEN;
			if (exact) {
				sketch.text(number, x, y, rgb);
			} else {
				if (delta < 0) {
					sketch.stroke(x, y + TALLY_H / 2, x + 3, y + TALLY_H / 2, Chalk.RED);
					x += 6;
				}

				for (int[] stroke : ChalkTally.strokes(count, x, y, TALLY_H)) {
					sketch.stroke(stroke[0], stroke[1], stroke[2], stroke[3], Chalk.WHITE);
				}

				if (ChalkTally.more(count)) {
					sketch.text("..", x + ChalkTally.width(count) + 2, y, Chalk.WHITE);
				}
			}
		}

		return new Bubble(new int[] {place.x(), place.y(), place.width(), place.height()}, sketch);
	}
}
