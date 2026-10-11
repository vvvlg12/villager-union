package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload.Resident;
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
 * creative the numbers on the axes, by the bars and the fatigue in percent. Time is real time, not ticks, so the chalk
 * moves as smoothly as the frames.
 */
public class UnionTabletScreen extends Screen {
	private static final int BOARD_W = 300;
	private static final int BOARD_H = 210;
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
	/** "Villagers": two to a row (professions are long words), room for the scroll arrows on the right. */
	private static final int COLUMNS = 2;
	private static final int GRID_W = BOARD_W - 2 * PAD - 8;
	private static final int CELL_H = 30;
	private static final int FATIGUE_BAR = 64;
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
	/** A letter takes as long to write as this many pixels of a stroke to draw. */
	private static final int LETTER = 5;
	private static final long SEED = 0x7AB1E7C4A1L;
	/** The streaks of the frame's grain and the smudges on the slate, {x, y, width, height} on the board. */
	private static final List<int[]> GRAIN = grain();
	private static final List<int[]> SMUDGES = smudges();

	/** The causes' pictures, in {@link UnionState.Cause} order, then "from before". */
	private static final String[][] ICONS = {
		// A lock: villagers in cells.
		{"  ###  ", " #   # ", " #   # ", "#######", "### ###", "### ###", "#######"},
		// A boat with a sail.
		{"   #   ", "   ##  ", "   ### ", "   #   ", "#######", " ##### ", "  ###  "},
		// A clock: overwork.
		{"  ###  ", " #   # ", "#  #  #", "#  ## #", "#     #", " #   # ", "  ###  "},
		// A grave's cross: killings.
		{"   #   ", "   #   ", " ##### ", "   #   ", "   #   ", "   #   ", "   #   "},
		// A child.
		{"  ###  ", "  ###  ", "   #   ", " ##### ", "   #   ", "  # #  ", " #   # "},
		// An hourglass: from before.
		{"#######", " #   # ", "  # #  ", "   #   ", "  # #  ", " #   # ", "#######"}
	};
	/** A villager's head, its nose long: 11 by 11. A child's, smaller. */
	private static final String[] HEAD = {
		" ######### ", " #       # ", " #       # ", " # ##### # ", " # #   # # ", " #   #   # ", " #  # #  # ", " #  # #  # ",
		" #### #### ", "    # #    ", "    ###    "
	};
	private static final String[] CHILD_HEAD = {" ####### ", " #     # ", " # ### # ", " #  #  # ", " # # # # ", " ### ### ", "   ###   "};
	private static final String[] DOT = {"###", "###", "###"};
	private static final String[] BULLET = {"##", "##"};
	private static final String[] UP = {"  #  ", " ### ", "#####"};
	private static final String[] DOWN = {"#####", " ### ", "  #  "};

	private final UnionTabletPayload data;
	private final long opened = System.nanoTime();
	/** For tests: the time stands still at this many milliseconds after opening (negative: it runs). */
	private double frozen = -1.0;
	/** The board is in place for good: the drawing was skipped or a page flipped (else it is where its slide has got). */
	private boolean placed;
	/** This page is drawn in full: skipped, or scrolled. */
	private boolean skipped;
	/** When this page's drawing started, in milliseconds after opening: the first once the board is in. */
	private double pageStart = ChalkSchedule.SLIDE_MS;
	/** When the chalk was last heard, in milliseconds into the page's drawing. */
	private double lastSound = -ChalkSchedule.SOUND_MS;
	private boolean villagers;
	private int scroll;
	private List<Mark> marks = List.of();
	private ChalkSchedule schedule = new ChalkSchedule(List.of());
	private List<Hint> hints = List.of();
	private @Nullable Button toggle;
	private @Nullable Button done;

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
		return this.placed ? 0 : ChalkSchedule.slideOffset(this.now(), this.height - this.top() + FRAME);
	}

	/** Whether the board is still sliding in or the chalk still drawing. */
	public boolean animating() {
		return !this.skipped && !ChalkSchedule.drawn(this.drawTime());
	}

	/** Shows the page all at once, the board in place. */
	public void skipAnimation() {
		this.placed = true;
		this.skipped = true;
	}

	/** For tests: stops the clock at this many milliseconds after opening, for a screenshot of the chalk half drawn. */
	public void freezeAt(double ms) {
		this.frozen = Math.max(0.0, ms);
	}

	/** Which page is shown, for tests. */
	public boolean showsVillagers() {
		return this.villagers;
	}

	/** What the board shows, for tests. */
	public UnionTabletPayload data() {
		return this.data;
	}

	// ---- Layout --------------------------------------------------------------------------------------------------------

	private int left() {
		return (this.width - BOARD_W) / 2;
	}

	private int top() {
		return Math.max(FRAME + 2, (this.height - BOARD_H) / 2);
	}

	@Override
	protected void init() {
		int y = this.top() + BOARD_H - PAD - BUTTON_H + 2;
		this.toggle = this.addRenderableWidget(Button.builder(this.toggleLabel(), button -> this.flip())
			.bounds(this.left() + PAD, y, BUTTON_W, BUTTON_H).build());
		this.done = this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(this.left() + BOARD_W - PAD - BUTTON_W, y, BUTTON_W, BUTTON_H).build());
		this.scroll = Math.min(this.scroll, this.maxScroll());
		this.layOut();
		this.showButtons();
	}

	private Component toggleLabel() {
		return Component.translatable(this.villagers ? "fairtrade.tablet.show_affairs" : "fairtrade.tablet.show_villagers");
	}

	/** The buttons come with the board, once it is in. */
	private void showButtons() {
		boolean in = this.placed || ChalkSchedule.slidIn(this.now());
		if (this.toggle != null) {
			this.toggle.visible = in;
		}

		if (this.done != null) {
			this.done.visible = in;
		}
	}

	/** Switches between the two pages; the new one is drawn in chalk, the board stays. */
	public void flip() {
		this.villagers = !this.villagers;
		this.scroll = 0;
		this.placed = true;
		this.skipped = false;
		this.pageStart = this.now();
		this.lastSound = -ChalkSchedule.SOUND_MS;
		if (this.toggle != null) {
			this.toggle.setMessage(this.toggleLabel());
		}

		this.layOut();
	}

	/** Lays the page's marks out, in drawing order. */
	private void layOut() {
		Sketch sketch = new Sketch(this.villagers ? 2L : 1L);
		this.title(sketch);
		if (this.villagers) {
			this.villagerPage(sketch);
		} else {
			this.affairsPage(sketch);
		}

		if (this.data.exact()) {
			String exact = Component.translatable("fairtrade.tablet.exact").getString();
			sketch.text(exact, this.left() + (BOARD_W - this.width(exact)) / 2, this.top() + BOARD_H - PAD - BUTTON_H + 6, Chalk.WHITE);
		}

		this.marks = List.copyOf(sketch.marks);
		this.hints = List.copyOf(sketch.hints);
		this.schedule = new ChalkSchedule(this.marks.stream().map(Mark::weight).toList());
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
	private void title(Sketch sketch) {
		int x = this.left() + PAD;
		int y = this.top() + TITLE_Y;
		int width = BOARD_W - 2 * PAD;
		String page = Component.translatable(this.villagers ? "fairtrade.tablet.villagers" : "fairtrade.tablet.affairs").getString();
		sketch.text(page, x, y, Chalk.WHITE);
		String village = this.fit(this.data.village().getString(), width - this.width(page) - 12);
		sketch.text(village, x + width - this.width(village), y, Chalk.WHITE);
		sketch.stroke(x - 2, y + 11, x + width + 2, y + 11, Chalk.WHITE);
	}

	// ---- My affairs ----------------------------------------------------------------------------------------------------

	private void affairsPage(Sketch sketch) {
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
	private int chart(Sketch sketch, int x, int top) {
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
			sketch.picture(DOT, today[0] - 1, today[1] - 1, Chalk.WHITE);
		}

		return bottom + 4 + LINE + 4;
	}

	/** What the points are for: a picture and a hatched bar each, a word or a number by it, the name on hover. */
	private void causes(Sketch sketch, int x, int y) {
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
		for (int i = 0; i < causes.size() && i < ICONS.length; i++) {
			int points = causes.get(i);
			if (points <= 0) {
				continue;
			}

			double share = points / (double) scale;
			int barX = x + 11;
			sketch.picture(ICONS[i], x, rowY, Chalk.WHITE);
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
	private void notes(Sketch sketch, int x, int top, int width, int bottom) {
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
				sketch.picture(BULLET, x, y + 3, line.rgb());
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

	private int rows() {
		return (CONTENT_BOTTOM - CONTENT_Y) / CELL_H;
	}

	private int maxScroll() {
		int rows = (this.data.villagers().size() + COLUMNS - 1) / COLUMNS;
		return Math.max(0, rows - this.rows());
	}

	private void villagerPage(Sketch sketch) {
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

		int arrowX = x + GRID_W + 3;
		if (this.scroll > 0) {
			sketch.picture(UP, arrowX, top + 1, Chalk.WHITE);
		}

		if (this.scroll < this.maxScroll()) {
			sketch.picture(DOWN, arrowX, top + this.rows() * CELL_H - 6, Chalk.WHITE);
		}
	}

	/** A villager: its head, who it is, how tired; bars if locked up or in a boat, a red cross if on sick leave. */
	private void resident(Sketch sketch, Resident resident, int x, int y, int width) {
		boolean exact = this.data.exact();
		boolean baby = resident.is(Resident.BABY);
		boolean sick = resident.is(Resident.SICK);
		boolean locked = resident.is(Resident.LOCKED_UP);
		boolean boat = resident.is(Resident.IN_BOAT);
		sketch.picture(baby ? CHILD_HEAD : HEAD, x + (baby ? 3 : 2), y + (baby ? 5 : 2), Chalk.WHITE);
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

		int textX = x + 18;
		int textW = width - 20;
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

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.animating()) {
			this.skipAnimation();
			return true;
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
		if (!this.villagers || scrollY == 0.0) {
			return super.mouseScrolled(x, y, scrollX, scrollY);
		}

		int next = Math.clamp(this.scroll - (int) Math.signum(scrollY), 0, this.maxScroll());
		if (next != this.scroll) {
			// The rows scrolled in are there at once.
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
		int x = this.left();
		int y = this.top() + this.slide();
		graphics.fill(x - FRAME + 3, y - FRAME + 3, x + BOARD_W + FRAME + 3, y + BOARD_H + FRAME + 3, SHADOW);
		graphics.fill(x - FRAME, y - FRAME, x + BOARD_W + FRAME, y + BOARD_H + FRAME, WOOD_DARK);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x + BOARD_W + FRAME - 1, y + BOARD_H + FRAME - 1, WOOD);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x + BOARD_W + FRAME - 1, y - FRAME + 2, WOOD_LIGHT);
		graphics.fill(x - FRAME + 1, y - FRAME + 1, x - FRAME + 2, y + BOARD_H + FRAME - 1, WOOD_LIGHT);
		for (int[] streak : GRAIN) {
			graphics.fill(x + streak[0], y + streak[1], x + streak[0] + streak[2], y + streak[1] + streak[3], WOOD_GRAIN);
		}

		graphics.fill(x - 1, y - 1, x + BOARD_W + 1, y + BOARD_H + 1, WOOD_DARK);
		graphics.fill(x, y, x + BOARD_W, y + BOARD_H, SLATE);
		graphics.fill(x, y, x + BOARD_W, y + 1, SLATE_LIGHT);
		for (int[] smudge : SMUDGES) {
			graphics.fill(x + smudge[0], y + smudge[1], x + smudge[0] + smudge[2], y + smudge[1] + smudge[3], DUST);
		}

		// Two sticks of chalk on the frame's ledge.
		graphics.fill(x + BOARD_W - 52, y + BOARD_H + 2, x + BOARD_W - 38, y + BOARD_H + 4, 0xFF000000 | Chalk.WHITE);
		graphics.fill(x + BOARD_W - 32, y + BOARD_H + 2, x + BOARD_W - 22, y + BOARD_H + 4, 0xFF000000 | Chalk.RED);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		this.showButtons();
		super.extractRenderState(graphics, mouseX, mouseY, a);
		double drawMs = this.drawTime();
		Chalk chalk = new Chalk(graphics, this.font);
		for (int i = 0; i < this.marks.size(); i++) {
			double progress = this.schedule.progress(i, drawMs);
			if (progress <= 0.0) {
				// The marks come one after another: none after this one has started.
				break;
			}

			this.marks.get(i).draw().draw(chalk, progress);
		}

		this.scratch(drawMs);
		if (!this.animating()) {
			for (Hint hint : this.hints) {
				if (hint.over(mouseX, mouseY)) {
					graphics.setComponentTooltipForNextFrame(this.font, hint.lines(), mouseX, mouseY);
					break;
				}
			}
		}
	}

	/** The chalk's quiet scratch while it draws, every few ticks at most, a little higher or lower each time. */
	private void scratch(double drawMs) {
		if (this.frozen >= 0.0 || this.skipped || !ChalkSchedule.soundDue(this.lastSound, drawMs)) {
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

	/** Darker streaks along the frame's four sides, the same every time. */
	private static List<int[]> grain() {
		List<int[]> streaks = new ArrayList<>();
		long seed = SEED ^ 0x6A09E667L;
		for (int i = 0; i < 28; i++) {
			double along = (ChalkMath.noise(seed, i * 3L) + 1.0) / 2.0;
			int length = 8 + (int) Math.round((ChalkMath.noise(seed, i * 3L + 1) + 1.0) * 14.0);
			int across = (int) Math.round((ChalkMath.noise(seed, i * 3L + 2) + 1.0) * 1.0);
			switch (i % 4) {
				case 0 -> streaks.add(new int[] {-FRAME + 2 + (int) (along * (BOARD_W + 2 * FRAME - 4 - length)), -FRAME + 2 + across, length, 1});
				case 1 -> streaks.add(new int[] {-FRAME + 2 + (int) (along * (BOARD_W + 2 * FRAME - 4 - length)), BOARD_H + 1 + across, length, 1});
				case 2 -> streaks.add(new int[] {-FRAME + 2 + across, (int) (along * (BOARD_H - length)), 1, length});
				default -> streaks.add(new int[] {BOARD_W + 1 + across, (int) (along * (BOARD_H - length)), 1, length});
			}
		}

		return List.copyOf(streaks);
	}

	/** Old chalk wiped off with a cloth: faint smears of streaks, each a little longer or shorter, ragged at the ends. */
	private static List<int[]> smudges() {
		List<int[]> streaks = new ArrayList<>();
		long seed = SEED ^ 0xBB67AE85L;
		for (int i = 0; i < 9; i++) {
			int width = 24 + (int) Math.round((ChalkMath.noise(seed, i * 4L) + 1.0) * 20.0);
			int height = 4 + (int) Math.round((ChalkMath.noise(seed, i * 4L + 1) + 1.0) * 3.0);
			int x = 6 + (int) ((ChalkMath.noise(seed, i * 4L + 2) + 1.0) / 2.0 * (BOARD_W - 24 - width));
			int y = 6 + (int) ((ChalkMath.noise(seed, i * 4L + 3) + 1.0) / 2.0 * (BOARD_H - 12 - height));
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

	// ---- Marks ---------------------------------------------------------------------------------------------------------

	@FunctionalInterface
	private interface Draw {
		void draw(Chalk chalk, double progress);
	}

	/** One mark of chalk: how long it takes (pixels, or letters times {@link #LETTER}) and how it is drawn. */
	private record Mark(int weight, Draw draw) {
	}

	/** A place on the board that explains itself on hover. */
	private record Hint(int x, int y, int width, int height, List<Component> lines) {
		boolean over(double mouseX, double mouseY) {
			return mouseX >= this.x && mouseX < this.x + this.width && mouseY >= this.y && mouseY < this.y + this.height;
		}
	}

	/** A page's marks being laid out, in drawing order, each with its own seed, and the places with hints. */
	private static final class Sketch {
		private final long page;
		private final List<Mark> marks = new ArrayList<>();
		private final List<Hint> hints = new ArrayList<>();

		Sketch(long page) {
			this.page = page;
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

		void hint(int x, int y, int width, int height, List<Component> lines) {
			this.hints.add(new Hint(x, y, width, height, List.copyOf(lines)));
		}
	}
}
