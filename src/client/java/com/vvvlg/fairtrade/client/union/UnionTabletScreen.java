package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.network.UnionTabletPayload.Known;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionJournalRequestPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload.Resident;
import com.vvvlg.fairtrade.union.ChalkIcons;
import com.vvvlg.fairtrade.union.ChalkMath;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.union.TabletChart;
import com.vvvlg.fairtrade.union.TabletWords;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.sounds.SoundEvents;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet: a slate board in a wooden frame, drawn in chalk. It slides up from below, then the page is drawn
 * stroke by stroke and word by word, with a quiet scratch; a click or a key shows it all at once. "My affairs": a week
 * of what the village held against the player as a line, the levels it grumbles and rallies from as red dashes, the
 * causes as little pictures with hatched bars, and the short lines (mood, the rally, the petition, ignored rallies, a
 * boycott). "Villagers": a head with a nose for each, its profession, how tired as a hatched bar, red bars over one
 * locked up or kept in a boat, a red cross over one on sick leave. In survival only words (see {@link TabletWords}); in
 * creative the numbers on the axes, by the bars and the fatigue in percent. "Villages": every village that knows the
 * player, the step there and a bar to the next one. Time is real time, not ticks, so the chalk
 * moves as smoothly as the frames.
 *
 * <p>"More", in chalk under the page, grows the board to nearly the whole screen (it doesn't slide in again) and draws
 * the detail page on it, the same way: the village's attitude over two weeks and the journal ({@link TabletDetail}).
 * "Back" shrinks it again.
 */
public class UnionTabletScreen extends Screen {
	private static final int BOARD_W = 300;
	private static final int BOARD_H = 210;
	/** The detail page's board: nearly the whole screen, up to this. */
	private static final int DETAIL_W = 560;
	private static final int DETAIL_H = 340;
	private static final int FRAME = 6;
	private static final int PAD = 10;
	private static final int LINE = 10;
	private static final int BUTTON_W = 80;
	private static final int BUTTON_H = 16;
	/** On the board: the title's line, where the page starts, where it ends (the buttons are under it). */
	private static final int TITLE_Y = 8;
	private static final int CONTENT_Y = 26;
	private static final int CONTENT_BOTTOM = BOARD_H - PAD - BUTTON_H - 4;
	/** "My affairs": the chart's column (the notes are right of it), the chart's height, a cause's bar. */
	private static final int CHART_COLUMN = 156;
	private static final int CHART_H = 52;
	private static final int CAUSE_LINE = 11;
	private static final int CAUSE_BAR = 64;
	/** A cause's sign, and a profession's by a villager's head: pixels across. */
	private static final int CAUSE_ICON = 9;
	private static final int PROFESSION_ICON = 12;
	/** "Villagers": two to a row (professions are long words), room for the scroll arrows on the right. */
	private static final int COLUMNS = 2;
	private static final int GRID_W = BOARD_W - 2 * PAD - 8;
	private static final int CELL_H = 30;
	private static final int FATIGUE_BAR = 64;
	/** "Villages": a village to a row of two lines; the step's column, then the bar to the next step. */
	private static final int VILLAGE_H = 25;
	private static final int STEP_W = 96;
	private static final int STEP_BAR = 56;
	/** The board grows to the detail page's size, or back, this long (milliseconds). */
	private static final double GROW_MS = 300.0;
	/** A bubble by a point is drawn this long. */
	private static final double BUBBLE_MS = 220.0;
	/** The tablet's item texture's colours. */
	private static final int WOOD = 0xFF6B4423;
	private static final int WOOD_LIGHT = 0xFF8E5F35;
	private static final int WOOD_DARK = 0xFF4A2E17;
	private static final int WOOD_GRAIN = 0xFF5A3A1C;
	private static final int SLATE = 0xFF1E3B33;
	private static final int SLATE_LIGHT = 0xFF2E5E4E;
	private static final int SHADOW = 0x66000000;
	/** Old chalk wiped off, faintly there. */
	private static final int DUST = 0x10FFFFFF;
	private static final long SEED = 0x7AB1E7C4A1L;

	private final UnionTabletPayload data;
	private final long opened = System.nanoTime();
	/** For tests: the time stands still at this many milliseconds after opening (negative: it runs). */
	private double frozen = -1.0;
	/** The board is in place for good: the drawing was skipped or a page changed (else it is where its slide has got). */
	private boolean placed;
	/** This page is drawn in full: skipped, or scrolled. */
	private boolean skipped;
	/** When this page's drawing started, in milliseconds after opening: the first once the board is in. */
	private double pageStart = ChalkSchedule.SLIDE_MS;
	/** When the chalk was last heard, in milliseconds into the page's drawing. */
	private double lastSound = -ChalkSchedule.SOUND_MS;
	/** The short page shown; the button under it turns to the next. */
	private Side side = Side.AFFAIRS;
	/** The detail page is shown, on the grown board. */
	private boolean detail;
	/** When the board last started to grow or shrink, in milliseconds after opening. */
	private double growStart = -GROW_MS;
	private int scroll;
	private int journalScroll;
	private @Nullable UnionJournalPayload journal;
	private boolean journalAsked;
	private @Nullable TabletDetail page;
	/** The entry of the journal clicked (its point ringed, its bubble shown); -1: none. */
	private int highlighted = -1;
	/** For tests: the entry whose point counts as under the mouse; -1: the mouse decides. */
	private int pinned = -1;
	private int bubbleEntry = -1;
	private double bubbleStart;
	private TabletDetail.@Nullable Bubble bubble;
	private ChalkSchedule bubbleSchedule = new ChalkSchedule(List.of());
	private List<ChalkSketch.Mark> marks = List.of();
	private ChalkSchedule schedule = new ChalkSchedule(List.of());
	private List<ChalkSketch.Hint> hints = List.of();
	/** The chalk button ("More" or "Back"): {x, y, width, height}. */
	private int[] chalkButton = new int[4];
	private @Nullable Button toggle;
	private @Nullable Button done;
	private int @Nullable [] grainSize;
	private List<int[]> grain = List.of();
	private List<int[]> smudges = List.of();

	/** The short pages, in the order the button turns them. */
	private enum Side {
		AFFAIRS("fairtrade.tablet.affairs", "fairtrade.tablet.show_affairs"),
		VILLAGERS("fairtrade.tablet.villagers", "fairtrade.tablet.show_villagers"),
		VILLAGES("fairtrade.tablet.villages", "fairtrade.tablet.show_villages");

		final String title;
		final String button;

		Side(String title, String button) {
			this.title = title;
			this.button = button;
		}
	}

	public UnionTabletScreen(UnionTabletPayload data) {
		super(Component.translatable("fairtrade.tablet.title"));
		this.data = data;
	}

	// ---- Time ----------------------------------------------------------------------------------------------------------

	/** Milliseconds since the tablet opened. */
	private double now() {
		return this.frozen >= 0.0 ? this.frozen : (System.nanoTime() - this.opened) / 1.0E6;
	}

	/** Milliseconds into this page's drawing. */
	private double drawTime() {
		return this.skipped ? ChalkSchedule.DRAW_MS : Math.max(0.0, this.now() - this.pageStart);
	}

	/** How far below its place the board still is. */
	private int slide() {
		return this.placed ? 0 : ChalkSchedule.slideOffset(this.now(), this.height - this.rect(false)[1] + FRAME);
	}

	/** Whether the board is still sliding in or growing, or the chalk still drawing. */
	public boolean animating() {
		return !this.skipped && !ChalkSchedule.drawn(this.drawTime());
	}

	private boolean growing() {
		return this.now() - this.growStart < GROW_MS;
	}

	/** Shows the page all at once, the board in place. */
	public void skipAnimation() {
		this.placed = true;
		this.skipped = true;
		this.growStart = Math.min(this.growStart, this.now() - GROW_MS);
	}

	/** For tests: stops the clock at this many milliseconds after opening, for a screenshot of the chalk half drawn. */
	public void freezeAt(double ms) {
		this.frozen = Math.max(0.0, ms);
	}

	/** Which page is shown, for tests. */
	public boolean showsVillagers() {
		return this.side == Side.VILLAGERS;
	}

	public boolean showsVillages() {
		return this.side == Side.VILLAGES;
	}

	public boolean showsDetail() {
		return this.detail;
	}

	/** What the board shows, for tests. */
	public UnionTabletPayload data() {
		return this.data;
	}

	/** For tests: whether the journal has come, and how many entries it has. */
	public int journalSize() {
		return this.journal != null ? this.journal.entries().size() : -1;
	}

	/** For tests: the journal, once it has come. */
	public @Nullable UnionJournalPayload journal() {
		return this.journal;
	}

	/** For tests: the bubble of the entry is shown as if the mouse were on its point, drawn at once; -1: the mouse decides. */
	public void hover(int entry) {
		this.pinned = entry;
		this.bubbleEntry = -2;
		this.bubbleStart = this.now() - BUBBLE_MS;
	}

	// ---- Layout --------------------------------------------------------------------------------------------------------

	/** The board's place on the screen, short or for the detail page: {x, y, width, height}. */
	private int[] rect(boolean detail) {
		if (!detail) {
			return new int[] {(this.width - BOARD_W) / 2, Math.max(FRAME + 2, (this.height - BOARD_H) / 2), BOARD_W, BOARD_H};
		}

		int width = Math.max(BOARD_W, Math.min(DETAIL_W, this.width - 2 * FRAME - 8));
		int height = Math.max(BOARD_H, Math.min(DETAIL_H, this.height - 2 * FRAME - 8));
		return new int[] {(this.width - width) / 2, Math.max(FRAME + 2, (this.height - height) / 2), width, height};
	}

	/** Where the board is now: growing from one size to the other, easing out. */
	private int[] board() {
		int[] to = this.rect(this.detail);
		double t = (this.now() - this.growStart) / GROW_MS;
		if (t >= 1.0) {
			return to;
		}

		int[] from = this.rect(!this.detail);
		double eased = ChalkSchedule.easeOutCubic(t);
		int[] now = new int[4];
		for (int i = 0; i < 4; i++) {
			now[i] = from[i] + (int) Math.round((to[i] - from[i]) * eased);
		}

		return now;
	}

	private int left() {
		return this.rect(this.detail)[0];
	}

	private int top() {
		return this.rect(this.detail)[1];
	}

	@Override
	protected void init() {
		int[] board = this.rect(this.detail);
		int y = board[1] + board[3] - PAD - BUTTON_H + 2;
		if (!this.detail) {
			this.toggle = this.addRenderableWidget(Button.builder(this.toggleLabel(), button -> this.flip())
				.bounds(board[0] + PAD, y, BUTTON_W, BUTTON_H).build());
		} else {
			this.toggle = null;
		}

		this.done = this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(board[0] + board[2] - PAD - BUTTON_W, y, BUTTON_W, BUTTON_H).build());
		this.scroll = Math.min(this.scroll, this.maxScroll());
		this.layOut();
		this.showButtons();
	}

	/** The button names the page it turns to. */
	private Component toggleLabel() {
		return Component.translatable(this.next().button);
	}

	/** The page after this one; "Villages" only with village trust on (the server sent some). */
	private Side next() {
		return switch (this.side) {
			case AFFAIRS -> Side.VILLAGERS;
			case VILLAGERS -> this.data.villages().isEmpty() ? Side.AFFAIRS : Side.VILLAGES;
			case VILLAGES -> Side.AFFAIRS;
		};
	}

	/** The buttons come with the board, once it is in and grown. */
	private void showButtons() {
		boolean in = (this.placed || ChalkSchedule.slidIn(this.now())) && !this.growing();
		if (this.toggle != null) {
			this.toggle.visible = in;
		}

		if (this.done != null) {
			this.done.visible = in;
		}
	}

	/** A page drawn anew, the board staying where it is. */
	private void newPage() {
		this.placed = true;
		this.skipped = false;
		this.pageStart = Math.max(this.now(), this.growStart + GROW_MS);
		this.lastSound = -ChalkSchedule.SOUND_MS;
	}

	/** Turns to the next short page; it is drawn in chalk, the board stays. */
	public void flip() {
		this.side = this.next();
		this.scroll = 0;
		this.newPage();
		if (this.toggle != null) {
			this.toggle.setMessage(this.toggleLabel());
		}

		this.layOut();
	}

	/** "More": the board grows to nearly the whole screen and the detail page is drawn on it, once its journal has come. */
	public void showDetail() {
		if (this.detail) {
			return;
		}

		if (!this.journalAsked && ClientPlatform.INSTANCE.canSend(UnionJournalRequestPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new UnionJournalRequestPayload(this.data.bell()));
			this.journalAsked = true;
		}

		this.switchTo(true);
	}

	/** "Back": the board shrinks again and the short page is drawn anew. */
	public void back() {
		if (this.detail) {
			this.switchTo(false);
		}
	}

	private void switchTo(boolean detail) {
		this.detail = detail;
		this.growStart = this.now();
		this.highlighted = -1;
		this.journalScroll = 0;
		this.bubbleEntry = -1;
		this.newPage();
		this.rebuildWidgets();
	}

	/** The journal came from the server: the detail page is drawn with it. */
	public void receive(UnionJournalPayload journal) {
		this.journal = journal;
		if (this.detail) {
			if (!this.skipped) {
				this.newPage();
			}

			this.layOut();
		}
	}

	/** Lays the page's marks out, in drawing order. */
	private void layOut() {
		int[] board = this.rect(this.detail);
		ChalkSketch sketch = new ChalkSketch(this.detail ? 3L : this.side == Side.VILLAGES ? 4L : this.side == Side.VILLAGERS ? 2L : 1L);
		this.title(sketch, board);
		this.page = null;
		if (this.detail) {
			if (this.journal != null) {
				this.page = TabletDetail.layOut(sketch, this.font, board, this.journal, this.journalScroll, board[1] + board[3] - PAD - BUTTON_H - 4);
				this.journalScroll = this.page.scroll();
			} else {
				sketch.text("...", board[0] + board[2] / 2 - 6, board[1] + board[3] / 2 - 4, Chalk.WHITE);
			}
		} else {
			switch (this.side) {
				case AFFAIRS -> this.affairsPage(sketch);
				case VILLAGERS -> this.villagerPage(sketch);
				case VILLAGES -> this.villagesPage(sketch);
			}
		}

		this.chalkButton(sketch, board);
		this.marks = sketch.marks();
		this.hints = sketch.hints();
		this.schedule = new ChalkSchedule(sketch.weights());
		this.bubbleEntry = this.pinned >= 0 ? -2 : -1;
	}

	/** "More" in the middle under a short page, "Back" at the left under the detail page: chalk in a chalk box. */
	private void chalkButton(ChalkSketch sketch, int[] board) {
		String label = Component.translatable(this.detail ? "fairtrade.tablet.back" : "fairtrade.tablet.more").getString();
		int width = this.width(label) + 12;
		int x = this.detail ? board[0] + PAD : board[0] + (board[2] - width) / 2;
		int y = board[1] + board[3] - PAD - BUTTON_H + 2;
		this.chalkButton = new int[] {x, y, width, BUTTON_H};
		sketch.box(x, y, width, BUTTON_H, Chalk.WHITE);
		sketch.text(label, x + 6, y + 4, Chalk.WHITE);
	}

	private boolean overChalkButton(double mouseX, double mouseY) {
		int[] b = this.chalkButton;
		return mouseX >= b[0] && mouseX < b[0] + b[2] && mouseY >= b[1] && mouseY < b[1] + b[3];
	}

	private int width(String text) {
		return this.font.width(Component.literal(text));
	}

	private String fit(String text, int width) {
		return ChalkMath.fit(text, width, this::width);
	}

	private static Component word(String key) {
		return Component.translatable("fairtrade.tablet.word." + key);
	}

	/** The page's name on the left, the village on the right, a line under them. */
	private void title(ChalkSketch sketch, int[] board) {
		int x = board[0] + PAD;
		int y = board[1] + TITLE_Y;
		int width = board[2] - 2 * PAD;
		String key = this.detail ? "fairtrade.tablet.detail.title" : this.side.title;
		String page = Component.translatable(key).getString();
		sketch.text(page, x, y, Chalk.WHITE);
		String village = this.fit(this.data.village().getString(), width - this.width(page) - 12);
		sketch.text(village, x + width - this.width(village), y, Chalk.WHITE);
		sketch.stroke(x - 2, y + 11, x + width + 2, y + 11, Chalk.WHITE);
	}

	// ---- My affairs ----------------------------------------------------------------------------------------------------

	private void affairsPage(ChalkSketch sketch) {
		int x = this.left() + PAD;
		int top = this.top() + CONTENT_Y;
		int bottom = this.top() + CONTENT_BOTTOM;
		int causesY = this.chart(sketch, x, top);
		this.causes(sketch, x, causesY);
		int column = x + CHART_COLUMN + 2;
		sketch.stroke(column, top, column, bottom - 2, Chalk.WHITE);
		this.notes(sketch, column + 6, top, BOARD_W - 2 * PAD - CHART_COLUMN - 8, bottom);
	}

	/** The week as a line, the two levels as red dashes; returns the y under it. */
	private int chart(ChalkSketch sketch, int x, int top) {
		boolean exact = this.data.exact();
		List<Integer> days = this.data.history();
		int murmur = this.data.murmur();
		int rally = this.data.rally();
		int left = x + (exact ? 18 : 4);
		int right = x + CHART_COLUMN - 8;
		TabletChart chart = TabletChart.of(days, murmur, rally, left, top + 4, right - left, CHART_H);
		int bottom = chart.bottom();

		// The axes, with little arrows.
		sketch.stroke(left, bottom, left, top, Chalk.WHITE);
		sketch.stroke(left - 2, top + 3, left, top, Chalk.WHITE);
		sketch.stroke(left + 2, top + 3, left, top, Chalk.WHITE);
		sketch.stroke(left, bottom, right + 4, bottom, Chalk.WHITE);
		sketch.stroke(right + 1, bottom - 3, right + 4, bottom, Chalk.WHITE);
		sketch.stroke(right + 1, bottom + 3, right + 4, bottom, Chalk.WHITE);

		// The days: numbers in creative (-6 to 0), "a week ago" and "today" in survival.
		int count = days.size();
		for (int i = 0; i < count; i++) {
			int dayX = chart.x(i, count);
			sketch.stroke(dayX, bottom, dayX, bottom + 2, Chalk.WHITE);
			if (exact) {
				String day = Integer.toString(i - (count - 1));
				sketch.text(day, dayX - this.width(day) / 2, bottom + 4, Chalk.WHITE);
			}
		}

		if (!exact) {
			String weekAgo = Component.translatable("fairtrade.tablet.chart.week_ago").getString();
			String today = Component.translatable("fairtrade.tablet.chart.today").getString();
			sketch.text(weekAgo, left, bottom + 4, Chalk.WHITE);
			sketch.text(today, right - this.width(today), bottom + 4, Chalk.WHITE);
		} else {
			for (int value : chart.ticks(days, murmur, rally, LINE)) {
				String number = Integer.toString(value);
				int y = chart.y(value);
				sketch.stroke(left - 2, y, left, y, Chalk.WHITE);
				sketch.text(number, left - 3 - this.width(number), y - 4, Chalk.WHITE);
			}
		}

		// The levels: grumbling, then the rally, in red; the grumbling's word under its line if the rally's is near.
		int rallyY = chart.y(rally);
		if (murmur < rally) {
			int murmurY = chart.y(murmur);
			sketch.dashed(left + 1, murmurY, right + 2, murmurY, Chalk.RED);
			int labelY = murmurY - 9 > rallyY + 1 ? murmurY - 9 : murmurY + 2;
			sketch.text(Component.translatable("fairtrade.tablet.chart.murmur").getString(), left + 3, labelY, Chalk.RED);
		}

		sketch.dashed(left + 1, rallyY, right + 2, rallyY, Chalk.RED);
		sketch.text(Component.translatable("fairtrade.tablet.chart.rally").getString(), left + 3, Math.max(top, rallyY - 9), Chalk.RED);

		// The week, and today as a dot.
		List<int[]> points = chart.points(days);
		for (int i = 1; i < points.size(); i++) {
			sketch.stroke(points.get(i - 1)[0], points.get(i - 1)[1], points.get(i)[0], points.get(i)[1], Chalk.WHITE);
		}

		if (!points.isEmpty()) {
			int[] today = points.getLast();
			sketch.picture(ChalkPictures.DOT, today[0] - 1, today[1] - 1, Chalk.WHITE);
		}

		return bottom + 4 + LINE + 4;
	}

	/** What the points are for: a picture and a hatched bar each, a word or a number by it, the name on hover. */
	private void causes(ChalkSketch sketch, int x, int y) {
		boolean exact = this.data.exact();
		List<Integer> causes = this.data.causes();
		int scale = Math.max(1, this.data.rally());
		boolean any = false;
		for (int points : causes) {
			scale = Math.max(scale, points);
			any |= points > 0;
		}

		if (!any) {
			return;
		}

		sketch.text(Component.translatable("fairtrade.tablet.chart.causes").getString(), x, y, Chalk.WHITE);
		int rowY = y + LINE + 1;
		UnionState.Cause[] kinds = UnionState.Cause.values();
		for (int i = 0; i < causes.size() && i < ChalkIcons.CAUSES.size(); i++) {
			int points = causes.get(i);
			if (points <= 0) {
				continue;
			}

			double share = points / (double) scale;
			int barX = x + 11;
			sketch.icon(ChalkIcons.CAUSES.get(i), x, rowY - 1, CAUSE_ICON, Chalk.WHITE);
			sketch.hatch(barX, rowY + 1, CAUSE_BAR, 6, share, Chalk.WHITE);
			Component amount = exact ? Component.literal(Integer.toString(points)) : word(TabletWords.amount(points, this.data.rally()).key());
			sketch.text(amount.getString(), barX + (int) Math.round(share * CAUSE_BAR) + 4, rowY, Chalk.WHITE);
			Component name = Component.translatable("fairtrade.tablet.cause." + (i < kinds.length ? kinds[i].key() : "earlier"));
			sketch.hint(x, rowY - 1, CHART_COLUMN - 4, CAUSE_LINE, List.of(exact ? Component.translatable("fairtrade.tablet.cause_exact", name, points)
				: Component.translatable("fairtrade.tablet.cause", name, amount)));
			rowY += CAUSE_LINE;
		}
	}

	/** The short lines, wrapped to the column; in red what is red (a rally on, a boycott). */
	private void notes(ChalkSketch sketch, int x, int top, int width, int bottom) {
		record Line(String text, int rgb, boolean first) {
		}

		List<Line> lines = new ArrayList<>();
		for (Component note : this.data.notes()) {
			int rgb = red(note) ? Chalk.RED : Chalk.WHITE;
			boolean first = true;
			for (String line : ChalkMath.wrap(note.getString(), width - 5, this::width)) {
				lines.add(new Line(line, rgb, first));
				first = false;
			}
		}

		boolean cut = false;
		int y = top;
		for (int i = 0; i < lines.size(); i++) {
			Line line = lines.get(i);
			if (line.first() && i > 0) {
				y += 2;
			}

			// No room for the line after this one: this one says there is more.
			if (i + 1 < lines.size() && y + 2 * LINE + 2 > bottom) {
				sketch.text("...", x + 5, y, Chalk.WHITE);
				cut = true;
				break;
			}

			if (line.first()) {
				sketch.picture(ChalkPictures.BULLET, x, y + 3, line.rgb());
			}

			sketch.text(line.text(), x + 5, y, line.rgb());
			y += LINE;
		}

		if (cut) {
			sketch.hint(x, top, width, bottom - top, this.data.notes());
		}
	}

	private static boolean red(Component note) {
		TextColor color = note.getStyle().getColor();
		return color != null && (color.getValue() == 0xFF5555 || color.getValue() == 0xAA0000);
	}

	// ---- Villagers -----------------------------------------------------------------------------------------------------

	/** How many rows of the page fit on the board: of villagers, or of villages. */
	private int rows() {
		return (CONTENT_BOTTOM - CONTENT_Y) / (this.side == Side.VILLAGES ? VILLAGE_H : CELL_H);
	}

	private int maxScroll() {
		int rows = this.side == Side.VILLAGES ? this.data.villages().size() : (this.data.villagers().size() + COLUMNS - 1) / COLUMNS;
		return Math.max(0, rows - this.rows());
	}

	private void villagerPage(ChalkSketch sketch) {
		int x = this.left() + PAD;
		int top = this.top() + CONTENT_Y;
		List<Resident> residents = this.data.villagers();
		if (residents.isEmpty()) {
			sketch.text(Component.translatable("fairtrade.tablet.no_villagers").getString(), x, top + 4, Chalk.WHITE);
			return;
		}

		int cellW = GRID_W / COLUMNS;
		int first = this.scroll * COLUMNS;
		int last = Math.min(residents.size(), first + this.rows() * COLUMNS);
		for (int i = first; i < last; i++) {
			int cell = i - first;
			this.resident(sketch, residents.get(i), x + cell % COLUMNS * cellW, top + cell / COLUMNS * CELL_H, cellW);
		}

		this.arrows(sketch, x, top, this.rows() * CELL_H);
	}

	/** The arrows at the right of a page with more rows above or below. */
	private void arrows(ChalkSketch sketch, int x, int top, int height) {
		int arrowX = x + GRID_W + 3;
		if (this.scroll > 0) {
			sketch.picture(ChalkPictures.UP, arrowX, top + 1, Chalk.WHITE);
		}

		if (this.scroll < this.maxScroll()) {
			sketch.picture(ChalkPictures.DOWN, arrowX, top + height - 6, Chalk.WHITE);
		}
	}

	// ---- Villages ------------------------------------------------------------------------------------------------------

	private void villagesPage(ChalkSketch sketch) {
		int x = this.left() + PAD;
		int top = this.top() + CONTENT_Y;
		List<Known> villages = this.data.villages();
		int last = Math.min(villages.size(), this.scroll + this.rows());
		for (int i = this.scroll; i < last; i++) {
			this.village(sketch, villages.get(i), x, top + (i - this.scroll) * VILLAGE_H);
		}

		this.arrows(sketch, x, top, this.rows() * VILLAGE_H);
	}

	/**
	 * A village that knows the player: which and how far off, then the step there, a hatched bar to the next one and its
	 * name; in creative the numbers instead of the name.
	 */
	private void village(ChalkSketch sketch, Known village, int x, int y) {
		boolean exact = this.data.exact();
		TrustMath.Step step = TrustMath.Step.byKey(village.step());
		boolean top = step == TrustMath.Step.KEEPER;
		int rgb = step == TrustMath.Step.OUTCAST ? Chalk.RED : top ? Chalk.GREEN : Chalk.WHITE;
		Component away = village.here() ? Component.translatable("fairtrade.tablet.villages.here")
			: village.distance() == Known.ELSEWHERE ? Component.translatable("fairtrade.tablet.villages.elsewhere")
			: Component.translatable("fairtrade.tablet.villages.blocks", village.distance());
		String distance = away.getString();
		sketch.text(this.fit(village.where().getString(), GRID_W - this.width(distance) - 8), x, y, Chalk.WHITE);
		sketch.text(distance, x + GRID_W - this.width(distance), y, Chalk.WHITE);
		Component name = Component.translatable("fairtrade.trust.step." + village.step());
		sketch.text(this.fit(name.getString(), STEP_W - 9), x + 5, y + 11, rgb);
		sketch.hatch(x + STEP_W, y + 12, STEP_BAR, 6, village.progress() / 100.0, rgb);
		sketch.stroke(x + STEP_W, y + 18, x + STEP_W + STEP_BAR, y + 18, Chalk.WHITE);
		Component next = top ? Component.translatable("fairtrade.tablet.villages.top")
			: Component.translatable("fairtrade.tablet.villages.next", Component.translatable("fairtrade.trust.step." + step.next().key()));
		int nextX = x + STEP_W + STEP_BAR + 6;
		String after = exact && !top ? village.trust() + " / " + village.nextAt() : next.getString();
		sketch.text(this.fit(after, x + GRID_W - nextX), nextX, y + 11, Chalk.WHITE);
		List<Component> hint = new ArrayList<>(List.of(village.where(), name, next));
		if (exact && !top) {
			hint.add(Component.translatable("fairtrade.tablet.villages.trust", village.trust(), village.nextAt()));
		}

		sketch.hint(x, y, GRID_W, VILLAGE_H - 2, hint);
	}

	/** A villager: its head, who it is, how tired; bars if locked up or in a boat, a red cross if on sick leave. */
	private void resident(ChalkSketch sketch, Resident resident, int x, int y, int width) {
		boolean exact = this.data.exact();
		boolean baby = resident.is(Resident.BABY);
		boolean sick = resident.is(Resident.SICK);
		boolean locked = resident.is(Resident.LOCKED_UP);
		boolean boat = resident.is(Resident.IN_BOAT);
		sketch.picture(baby ? ChalkPictures.CHILD_HEAD : ChalkPictures.HEAD, x + (baby ? 3 : 2), y + (baby ? 5 : 2), Chalk.WHITE);
		if (boat) {
			sketch.stroke(x, y + 15, x + 3, y + 18, Chalk.WHITE);
			sketch.stroke(x + 3, y + 18, x + 12, y + 18, Chalk.WHITE);
			sketch.stroke(x + 12, y + 18, x + 15, y + 15, Chalk.WHITE);
		}

		if (locked || boat) {
			sketch.stroke(x + 1, y, x + 14, y, Chalk.RED);
			for (int bar = 0; bar < 4; bar++) {
				int barX = x + 2 + bar * 11 / 3;
				sketch.stroke(barX, y, barX, y + 14, Chalk.RED);
			}

			sketch.stroke(x + 1, y + 14, x + 14, y + 14, Chalk.RED);
		}

		if (sick) {
			sketch.stroke(x + 10, y + 3, x + 16, y + 3, Chalk.RED);
			sketch.stroke(x + 13, y, x + 13, y + 6, Chalk.RED);
		}

		// The sign of its work by its head; a child has none yet.
		if (!baby) {
			sketch.icon(ChalkIcons.profession(resident.profession()), x + 17, y + 1, PROFESSION_ICON, Chalk.WHITE);
		}

		int textX = x + 32;
		int textW = width - 34;
		sketch.text(this.fit(resident.who().getString(), textW), textX, y + 1, Chalk.WHITE);
		List<Component> hint = new ArrayList<>();
		hint.add(resident.who());
		if (resident.tires()) {
			Component tiredness = word(resident.tiredness().key());
			String state = exact ? resident.fatigue() + "%" : tiredness.getString();
			sketch.text(this.fit(state, textW), textX, y + 11, sick ? Chalk.RED : Chalk.WHITE);
			sketch.hatch(textX, y + 21, FATIGUE_BAR, 5, resident.fatigue() / 100.0, Chalk.WHITE);
			sketch.stroke(textX, y + 27, textX + FATIGUE_BAR, y + 27, Chalk.WHITE);
			hint.add(exact ? Component.translatable("fairtrade.tablet.fatigue_exact", resident.fatigue()) : tiredness);
			if (exact && sick) {
				hint.add(tiredness);
			}
		}

		if (boat) {
			hint.add(Component.translatable("fairtrade.tablet.in_boat"));
		} else if (locked) {
			hint.add(Component.translatable("fairtrade.tablet.locked_up"));
		}

		sketch.hint(x, y, width - 2, CELL_H - 1, hint);
	}

	// ---- Input ---------------------------------------------------------------------------------------------------------

	/** Clicks the entry of the journal: its point ringed and its bubble shown, its line in sight; again: off. */
	public void highlight(int entry) {
		this.highlighted = this.highlighted == entry ? -1 : entry;
		if (this.page != null && this.highlighted >= 0) {
			int scroll = this.page.scrollTo(entry);
			if (scroll != this.journalScroll) {
				this.journalScroll = scroll;
				this.skipped = true;
				this.layOut();
			}
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.animating()) {
			this.skipAnimation();
			return true;
		}

		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.overChalkButton(event.x(), event.y())) {
			if (this.detail) {
				this.back();
			} else {
				this.showDetail();
			}

			return true;
		}

		if (this.page != null && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int entry = this.page.lineAt(event.x(), event.y());
			if (entry < 0) {
				entry = this.page.pointAt(event.x(), event.y());
			}

			if (entry >= 0) {
				this.highlight(entry);
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.animating() && event.key() != InputConstants.KEY_ESCAPE) {
			this.skipAnimation();
			return true;
		}

		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY == 0.0) {
			return super.mouseScrolled(x, y, scrollX, scrollY);
		}

		if (this.detail) {
			if (this.page != null) {
				int next = Math.clamp(this.journalScroll - (int) Math.signum(scrollY), 0, this.page.maxScroll());
				if (next != this.journalScroll) {
					// The lines scrolled in are there at once.
					this.journalScroll = next;
					this.skipAnimation();
					this.layOut();
				}
			}

			return true;
		}

		if (this.side == Side.AFFAIRS) {
			return super.mouseScrolled(x, y, scrollX, scrollY);
		}

		int next = Math.clamp(this.scroll - (int) Math.signum(scrollY), 0, this.maxScroll());
		if (next != this.scroll) {
			this.scroll = next;
			this.skipAnimation();
			this.layOut();
		}

		return true;
	}

	// ---- Drawing -------------------------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int[] board = this.board();
		int x = board[0];
		int y = board[1] + this.slide();
		int w = board[2];
		int h = board[3];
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

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.showButtons();
		super.extractRenderState(graphics, mouseX, mouseY, a);
		double drawMs = this.drawTime();
		Chalk chalk = new Chalk(graphics, this.font);
		if (!this.growing()) {
			for (int i = 0; i < this.marks.size(); i++) {
				double progress = this.schedule.progress(i, drawMs);
				if (progress <= 0.0) {
					// The marks come one after another: none after this one has started.
					break;
				}

				this.marks.get(i).draw().draw(chalk, progress);
			}
		}

		this.scratch(drawMs);
		if (this.animating() || this.growing()) {
			return;
		}

		if (this.overChalkButton(mouseX, mouseY)) {
			int[] b = this.chalkButton;
			graphics.fill(b[0] + 3, b[1] + b[3] - 3, b[0] + b[2] - 3, b[1] + b[3] - 2, ChalkMath.argb(Chalk.WHITE, 0x90));
		}

		if (this.page != null) {
			this.extractDetail(graphics, chalk, mouseX, mouseY);
		}

		for (ChalkSketch.Hint hint : this.hints) {
			if (hint.over(mouseX, mouseY)) {
				graphics.setComponentTooltipForNextFrame(this.font, hint.lines(), mouseX, mouseY);
				break;
			}
		}
	}

	/** Over the detail page: the entry clicked ringed, and a bubble by the point under the mouse (or the one clicked). */
	private void extractDetail(GuiGraphicsExtractor graphics, Chalk chalk, int mouseX, int mouseY) {
		TabletDetail page = this.page;
		if (page == null) {
			return;
		}

		if (this.highlighted >= 0 && this.highlighted < page.entries()) {
			for (ChalkSketch.Mark mark : page.highlight(this.highlighted).marks()) {
				mark.draw().draw(chalk, 1.0);
			}
		}

		int hovered = this.pinned >= 0 ? this.pinned : page.pointAt(mouseX, mouseY);
		int entry = hovered >= 0 ? hovered : this.highlighted;
		if (entry < 0 || entry >= page.entries()) {
			this.bubbleEntry = -1;
			return;
		}

		if (entry != this.bubbleEntry) {
			if (this.bubbleEntry != -2) {
				this.bubbleStart = this.now();
			}

			this.bubbleEntry = entry;
			this.bubble = page.bubble(entry);
			this.bubbleSchedule = new ChalkSchedule(this.bubble != null ? this.bubble.sketch().weights() : List.of());
		}

		TabletDetail.Bubble bubble = this.bubble;
		if (bubble == null) {
			return;
		}

		// The board wiped clean under the bubble, then the bubble drawn quickly.
		int[] box = bubble.box();
		graphics.fill(box[0], box[1], box[0] + box[2], box[1] + box[3], SLATE);
		double drawn = (this.now() - this.bubbleStart) / BUBBLE_MS * ChalkSchedule.DRAW_MS;
		List<ChalkSketch.Mark> marks = bubble.sketch().marks();
		for (int i = 0; i < marks.size(); i++) {
			double progress = this.bubbleSchedule.progress(i, drawn);
			if (progress <= 0.0) {
				break;
			}

			marks.get(i).draw().draw(chalk, progress);
		}
	}

	/** The chalk's quiet scratch while it draws, every few ticks at most, a little higher or lower each time. */
	private void scratch(double drawMs) {
		if (this.frozen >= 0.0 || this.skipped || this.growing() || !ChalkSchedule.soundDue(this.lastSound, drawMs)) {
			return;
		}

		this.lastSound = drawMs;
		float pitch = 1.3F + (float) (ChalkMath.noise(SEED, (long) drawMs) * 0.2);
		this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BRUSH_GENERIC, pitch, 0.15F));
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ---- The board's grain and smudges ----------------------------------------------------------------------------------

	/** The frame's grain and the slate's smudges for a board of this size, the same every time for the same size. */
	private void texture(int width, int height) {
		if (this.grainSize != null && this.grainSize[0] == width && this.grainSize[1] == height) {
			return;
		}

		this.grainSize = new int[] {width, height};
		this.grain = grain(width, height);
		this.smudges = smudges(width, height);
	}

	/** Darker streaks along the frame's four sides. */
	private static List<int[]> grain(int width, int height) {
		List<int[]> streaks = new ArrayList<>();
		long seed = SEED ^ 0x6A09E667L;
		for (int i = 0; i < 28 + (width + height - BOARD_W - BOARD_H) / 20; i++) {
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
		int count = 9 * boardWidth * boardHeight / (BOARD_W * BOARD_H);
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
