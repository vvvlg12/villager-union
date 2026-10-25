package com.vvvlg.fairtrade.client.calendar;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.network.CalendarMarkPayload;
import com.vvvlg.fairtrade.network.CalendarPayload;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * The wall calendar's page: one month as a grid, a week a row. Today framed, market days gold and days off blue (at a
 * bell that keeps the calendar), marked days with a red corner; a click on a day marks it or takes the mark off, when
 * there is a bell to keep the marks.
 */
public class CalendarScreen extends Screen {
	private static final int CELL_WIDTH = 26;
	private static final int CELL_HEIGHT = 18;
	private static final int GAP = 2;
	/** Weeks longer than this wrap onto the next row. */
	private static final int MAX_COLUMNS = 10;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int WORK = 0xFF3A3A3A;
	private static final int MARKET = 0xFFB8862A;
	private static final int DAY_OFF = 0xFF3A5FA0;
	private static final int MARK = 0xFFE04040;
	private static final int PAST = 0xFF262626;

	private final CalendarPayload data;
	private final VillageCalendar math;
	private final Set<Long> marks;
	/** The first day of the month shown. */
	private long monthStart;

	public CalendarScreen(CalendarPayload data) {
		super(Component.translatable("block.fairtrade.calendar"));
		this.data = data;
		this.math = data.math();
		this.marks = new HashSet<>(data.marks());
		this.monthStart = data.today() - (this.math.date(data.today()).dayOfMonth() - 1);
	}

	/** Keeps the month shown when the server sends the calendar again after a mark. */
	public CalendarScreen(CalendarPayload data, long monthStart) {
		this(data);
		this.monthStart = monthStart;
	}

	public long monthStart() {
		return this.monthStart;
	}

	/** Whether this screen shows the calendar at that block, so a refresh keeps its month. */
	public boolean shows(CalendarPayload payload) {
		return payload.calendar().equals(this.data.calendar());
	}

	@Override
	protected void init() {
		int left = this.gridLeft();
		int top = this.top();
		this.addRenderableWidget(Button.builder(Component.literal("<"), button -> this.turn(-1))
			.bounds(left - 24, top, 20, 20).build()).active = this.monthStart > 0;
		this.addRenderableWidget(Button.builder(Component.literal(">"), button -> this.turn(1))
			.bounds(left + this.gridWidth() + 4, top, 20, 20).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(this.width / 2 - 60, this.height - 28, 120, 20).build());
	}

	private void turn(int months) {
		if (months < 0) {
			long previous = this.monthStart - 1;
			this.monthStart = previous < 0 ? 0 : previous - (this.math.date(previous).dayOfMonth() - 1);
		} else {
			this.monthStart += this.math.daysPerMonth();
		}

		this.rebuildWidgets();
	}

	private int columns() {
		return Math.min(this.math.daysPerWeek(), MAX_COLUMNS);
	}

	private int gridWidth() {
		return this.columns() * (CELL_WIDTH + GAP) - GAP;
	}

	private int gridLeft() {
		return (this.width - this.gridWidth()) / 2;
	}

	private int top() {
		return Math.max(8, this.height / 2 - 110);
	}

	private int gridTop() {
		return this.top() + 40;
	}

	/** Column and row of a day of the month shown, from its weekday (a month can start mid-week). */
	private int[] cell(long day) {
		int offset = this.math.date(this.monthStart).weekday() - 1;
		int index = (int) (day - this.monthStart) + offset;
		return new int[] {index % this.columns(), index / this.columns()};
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		VillageCalendar.Date first = this.math.date(this.monthStart);
		long last = this.monthStart + this.math.daysPerMonth() - 1;
		Component title = Component.translatable("fairtrade.calendar.month_title", first.dayOfMonth(), this.math.daysPerMonth(),
			this.monthName(first.month()), first.year());
		graphics.centeredText(this.font, title, this.width / 2, this.top() + 6, WHITE);
		graphics.centeredText(this.font, this.dateLine(this.math.date(this.data.today())), this.width / 2, this.top() + 22, GRAY);

		for (long day = this.monthStart; day <= last; day++) {
			int[] cell = this.cell(day);
			int x = this.gridLeft() + cell[0] * (CELL_WIDTH + GAP);
			int y = this.gridTop() + cell[1] * (CELL_HEIGHT + GAP);
			graphics.fill(x, y, x + CELL_WIDTH, y + CELL_HEIGHT, this.color(day));
			if (day == this.data.today()) {
				graphics.fill(x - 1, y - 1, x + CELL_WIDTH + 1, y, WHITE);
				graphics.fill(x - 1, y + CELL_HEIGHT, x + CELL_WIDTH + 1, y + CELL_HEIGHT + 1, WHITE);
				graphics.fill(x - 1, y, x, y + CELL_HEIGHT, WHITE);
				graphics.fill(x + CELL_WIDTH, y, x + CELL_WIDTH + 1, y + CELL_HEIGHT, WHITE);
			}

			if (this.marks.contains(day)) {
				graphics.fill(x + CELL_WIDTH - 6, y, x + CELL_WIDTH, y + 6, MARK);
			}

			graphics.centeredText(this.font, Component.literal(Integer.toString(this.math.date(day).dayOfMonth())), x + CELL_WIDTH / 2, y + 5,
				day < this.data.today() ? GRAY : WHITE);
		}

		int legendY = this.gridTop() + (this.cell(last)[1] + 1) * (CELL_HEIGHT + GAP) + 8;
		if (this.data.village()) {
			this.legend(graphics, this.width / 2 - 100, legendY, MARKET, Component.translatable("fairtrade.calendar.day_type.market"));
			this.legend(graphics, this.width / 2 + 10, legendY, DAY_OFF, Component.translatable("fairtrade.calendar.day_type.day_off"));
			legendY += 14;
		}

		Component hint = !this.data.bell() ? Component.translatable("fairtrade.calendar.screen.no_bell")
			: Component.translatable(this.data.village() ? "fairtrade.calendar.screen.hint" : "fairtrade.calendar.screen.hint_no_calendar");
		graphics.centeredText(this.font, hint, this.width / 2, legendY, GRAY);
	}

	private void legend(GuiGraphicsExtractor graphics, int x, int y, int color, Component label) {
		graphics.fill(x, y, x + 9, y + 9, color);
		graphics.text(this.font, label, x + 13, y + 1, GRAY);
	}

	private int color(long day) {
		if (!this.data.village()) {
			return day < this.data.today() ? PAST : WORK;
		}

		return switch (this.math.type(day)) {
			case MARKET -> MARKET;
			case DAY_OFF -> DAY_OFF;
			case WORK -> day < this.data.today() ? PAST : WORK;
		};
	}

	private Component monthName(int month) {
		return month <= 12 ? Component.translatable("fairtrade.calendar.month." + month) : Component.translatable("fairtrade.calendar.month.other", month);
	}

	private Component dateLine(VillageCalendar.Date date) {
		Component weekday = date.weekday() <= 7 ? Component.translatable("fairtrade.calendar.weekday." + date.weekday())
			: Component.translatable("fairtrade.calendar.weekday.other", date.weekday());
		return Component.translatable("fairtrade.calendar.date", weekday, this.monthName(date.month()), date.dayOfMonth(), date.year());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.data.bell()) {
			long last = this.monthStart + this.math.daysPerMonth() - 1;
			for (long day = this.monthStart; day <= last; day++) {
				int[] cell = this.cell(day);
				int x = this.gridLeft() + cell[0] * (CELL_WIDTH + GAP);
				int y = this.gridTop() + cell[1] * (CELL_HEIGHT + GAP);
				if (event.x() >= x && event.x() < x + CELL_WIDTH && event.y() >= y && event.y() < y + CELL_HEIGHT) {
					this.mark(day);
					return true;
				}
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	/** Marks the day, or takes the mark off; the server sends the calendar back. */
	public void mark(long day) {
		if (ClientPlatform.INSTANCE.canSend(CalendarMarkPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new CalendarMarkPayload(this.data.calendar(), day));
		}
	}

	/** What the screen was opened with, for tests. */
	public CalendarPayload data() {
		return this.data;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
