package com.vvvlg.fairtrade.client.laws;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.CouncilPayload;
import com.vvvlg.fairtrade.network.ElderAskPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

import org.jspecify.annotations.Nullable;

/**
 * The laws screen: the working day of a village (at its bell) or of one villager (with a work schedule). The day is
 * 24 cells, one an hour from sunrise: a click turns an hour into the next kind (work, free time, sleep, meeting), and
 * holding the button down and dragging paints more hours the same; a brush picked below paints its kind instead. The
 * fatigue the day will cause is shown below. A bell in a
 * world others can join also has a council page: who rules the village, adding and removing members, handing the
 * bell over or giving it up (the last two ask for a second click, no extra window).
 */
public class LawsScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int GREEN = 0xFF55FF55;
	private static final int YELLOW = 0xFFFFFF55;
	private static final int GOLD = 0xFFFFAA00;
	private static final int RED = 0xFFFF5555;
	private static final int CELL_WIDTH = 21;
	private static final int CELL_HEIGHT = 18;
	private static final int HOURS_PER_ROW = 12;
	/** From the top of the screen's content: the first row's hour labels, then a row of cells every ROW_STEP. */
	private static final int GRID_TOP = 32;
	private static final int ROW_STEP = 34;
	private static final int BUTTONS_TOP = 186;
	private static final WorkSchedule.Slot[] BRUSHES = {WorkSchedule.Slot.WORK, WorkSchedule.Slot.IDLE, WorkSchedule.Slot.REST, WorkSchedule.Slot.MEET};
	private static final int PANEL_WIDTH = 260;
	private static final int COUNCIL_ROWS = 8;

	private final LawsScreenPayload data;
	private WorkSchedule schedule;
	/** Bell screen: the village keeps the calendar. */
	private boolean calendar;
	private @Nullable Button calendarButton;
	/** Bell screen: singing fish are against the law at night. */
	private boolean quiet;
	private @Nullable Button quietButton;
	private boolean councilPage;
	/** Where the reason the bell can't be taken is cut short (its whole text on hover); null where it fits. */
	private int @Nullable [] locked;
	private final List<Button> brushes = new ArrayList<>();
	/** Days to fill the screen with, in turn: vanilla's, with lunch, two shifts, night; a villager also its village's. */
	/** A day copied with Ctrl+C, for Ctrl+V on another bell's or villager's screen (this game only). */
	private static @Nullable String copied;
	/** A line shown for a moment in place of the hint ("Copied"), and until when. */
	private @Nullable Component flash;
	private long flashUntil;
	private final List<Preset> presets = new ArrayList<>();
	private int preset = -1;
	private @Nullable Button presetButton;
	/** The kind a click paints; null: a click turns the hour into the next kind. */
	private WorkSchedule.@Nullable Slot brush;
	/** While the button is held down: the kind the dragged-over hours get. */
	private WorkSchedule.@Nullable Slot painting;
	private @Nullable Button save;
	private @Nullable EditBox nameBox;
	/** The action waiting for its second click, or null. */
	private CouncilPayload.@Nullable Action confirming;

	public LawsScreen(LawsScreenPayload data, boolean councilPage) {
		super(data.title());
		this.data = data;
		this.schedule = data.schedule();
		this.calendar = data.calendar();
		this.quiet = data.quiet();
		this.councilPage = councilPage && this.hasCouncil();
	}

	public LawsScreen(LawsScreenPayload data) {
		this(data, false);
	}

	/** Whether a refreshed payload belongs to this screen's bell and should keep the council page open. */
	public boolean showsCouncilOf(LawsScreenPayload payload) {
		return this.councilPage && payload.isBell() && payload.bell().equals(this.data.bell());
	}

	private boolean hasCouncil() {
		return this.data.isBell() && !this.data.rights().solo();
	}

	@Override
	protected void init() {
		this.brushes.clear();
		this.presetButton = null;
		this.painting = null;
		this.save = null;
		this.calendarButton = null;
		this.quietButton = null;
		this.nameBox = null;
		this.confirming = null;
		if (this.councilPage) {
			this.initCouncil();
		} else {
			this.initLaws();
		}
	}

	private void initLaws() {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = this.top();
		int brushY = top + GRID_TOP + 2 * ROW_STEP + 2;
		int brushWidth = (PANEL_WIDTH - 4 * (BRUSHES.length - 1)) / BRUSHES.length;
		for (int i = 0; i < BRUSHES.length; i++) {
			WorkSchedule.Slot slot = BRUSHES[i];
			this.brushes.add(this.addRenderableWidget(Button.builder(this.brushLabel(slot), button -> this.pickBrush(slot))
				.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.brush.tooltip")))
				.bounds(left + i * (brushWidth + 4), brushY, brushWidth, 20).build()));
		}

		int buttonsY = top + BUTTONS_TOP;
		if (this.data.isBell()) {
			// Days off and market days: a switch of the village laws, kept by Save.
			this.calendarButton = this.addRenderableWidget(Button.builder(this.calendarLabel(), button -> this.toggleCalendar())
				.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.calendar.tooltip")))
				.bounds(left, buttonsY, (PANEL_WIDTH - 8) / 3, 20).build());
			// Quiet nights: a singing fish that wakes the village at night breaks the law.
			this.quietButton = this.addRenderableWidget(Button.builder(this.quietLabel(), button -> this.toggleQuiet())
				.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.quiet.tooltip")))
				.bounds(left + (PANEL_WIDTH - 8) / 3 + 4, buttonsY, (PANEL_WIDTH - 8) / 3, 20).build());
		}

		this.presets.clear();
		this.presets.add(new Preset("vanilla", WorkSchedule.VANILLA));
		this.presets.add(new Preset("lunch", WorkSchedule.LUNCH));
		this.presets.add(new Preset("split", WorkSchedule.SPLIT));
		this.presets.add(new Preset("night", WorkSchedule.NIGHT));
		if (!this.data.isBell()) {
			this.presets.add(new Preset("village", this.data.villageSchedule()));
		}

		int presetLeft = this.data.isBell() ? left + 2 * ((PANEL_WIDTH - 8) / 3 + 4) : left;
		int presetWidth = this.data.isBell() ? PANEL_WIDTH - 2 * ((PANEL_WIDTH - 8) / 3 + 4) : PANEL_WIDTH;
		this.presetButton = this.addRenderableWidget(Button.builder(this.presetLabel(), button -> this.nextPreset())
			.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.preset.tooltip")))
			.bounds(presetLeft, buttonsY, presetWidth, 20).build());
		buttonsY += 24;

		boolean villagerWithOwn = !this.data.isBell() && this.data.lawSource() == Laws.Source.PERSONAL;
		// Save (on a free village bell only the elder can hand over: call it), what else there is here, and Cancel.
		boolean elder = this.data.isBell() && this.data.rights().slate();
		int count = 2 + (villagerWithOwn ? 1 : 0) + (this.hasCouncil() ? 1 : 0) + (elder ? 1 : 0);
		int buttonWidth = count == 2 ? 126 : (PANEL_WIDTH - 4 * (count - 1)) / count;
		if (this.data.isBell() && this.data.rights().call()) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.call"), button -> this.callElder())
				.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.call.tooltip")))
				.bounds(left, buttonsY, buttonWidth, 20).build());
		} else {
			this.save = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.save"), button -> this.send(false))
				.bounds(left, buttonsY, buttonWidth, 20).build());
		}

		int x = left + buttonWidth + 4;
		if (villagerWithOwn) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.reset"), button -> this.send(true))
				.bounds(x, buttonsY, buttonWidth, 20).build()).active = this.data.rights().canEdit();
		}

		if (this.hasCouncil()) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.council.button"), button -> this.showCouncil(true))
				.bounds(x, buttonsY, buttonWidth, 20).build());
			x += buttonWidth + 4;
		}

		if (elder) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.elder"), button -> this.elderSlate())
				.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.elder.tooltip")))
				.bounds(x, buttonsY, buttonWidth, 20).build());
		}

		this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
			.bounds(left + PANEL_WIDTH - buttonWidth, buttonsY, buttonWidth, 20).build());
		this.updateButtons();
	}

	private void initCouncil() {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = this.top();
		boolean manage = this.data.rights().canManage();
		List<String> council = this.data.rights().council();
		for (int i = 0; i < council.size() && i < 2 * COUNCIL_ROWS; i++) {
			String name = council.get(i);
			int x = left + (i / COUNCIL_ROWS) * (PANEL_WIDTH / 2);
			int y = top + 34 + (i % COUNCIL_ROWS) * 14;
			if (manage) {
				this.addRenderableWidget(Button.builder(Component.literal("x"), button -> this.council(CouncilPayload.Action.REMOVE, name))
					.bounds(x + PANEL_WIDTH / 2 - 16, y - 2, 12, 12).build());
			}
		}

		int controlsY = top + 34 + COUNCIL_ROWS * 14 + 6;
		if (manage) {
			this.nameBox = this.addRenderableWidget(new EditBox(this.font, left, controlsY, PANEL_WIDTH - 90, 20, Component.translatable("fairtrade.council.name")));
			this.nameBox.setMaxLength(16);
			this.nameBox.setHint(Component.translatable("fairtrade.council.name"));
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.council.add"), button -> this.council(CouncilPayload.Action.ADD, this.typedName()))
				.bounds(left + PANEL_WIDTH - 86, controlsY, 86, 20).build());
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.council.transfer"), this::confirmTransfer)
				.bounds(left, controlsY + 24, 128, 20).build());
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.council.release"), this::confirmRelease)
				.bounds(left + PANEL_WIDTH - 128, controlsY + 24, 128, 20).build());
		}

		this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> this.showCouncil(false))
			.bounds(left + PANEL_WIDTH / 2 - 60, controlsY + 52, 120, 20).build());
	}

	private int top() {
		return Math.max(8, (this.height - 250) / 2);
	}

	private void showCouncil(boolean council) {
		this.councilPage = council;
		this.rebuildWidgets();
	}

	private String typedName() {
		return this.nameBox != null ? this.nameBox.getValue().trim() : "";
	}

	private void confirmTransfer(Button button) {
		String name = this.typedName();
		if (name.isEmpty()) {
			return;
		}

		if (this.confirming != CouncilPayload.Action.TRANSFER) {
			this.confirming = CouncilPayload.Action.TRANSFER;
			button.setMessage(Component.translatable("fairtrade.council.confirm_transfer", name));
			return;
		}

		this.council(CouncilPayload.Action.TRANSFER, name);
	}

	private void confirmRelease(Button button) {
		if (this.confirming != CouncilPayload.Action.RELEASE) {
			this.confirming = CouncilPayload.Action.RELEASE;
			button.setMessage(Component.translatable("fairtrade.council.confirm_release"));
			return;
		}

		this.council(CouncilPayload.Action.RELEASE, "");
		this.onClose();
	}

	private void council(CouncilPayload.Action action, String name) {
		if ((action == CouncilPayload.Action.RELEASE || !name.isEmpty()) && ClientPlatform.INSTANCE.canSend(CouncilPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new CouncilPayload(this.data.bell(), action, name));
		}
	}

	/** Calls the elder to this free bell, as its button does. Public for tests. */
	public void callElder() {
		this.elder(ElderAskPayload.Action.CALL);
	}

	/** Asks for the elder's slate, as its button does. Public for tests. */
	public void elderSlate() {
		this.elder(ElderAskPayload.Action.SLATE);
	}

	private void elder(ElderAskPayload.Action action) {
		if (ClientPlatform.INSTANCE.canSend(ElderAskPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new ElderAskPayload(this.data.bell(), action));
		}

		this.onClose();
	}

	/** A day to fill the screen with: its name's key and the day. */
	private record Preset(String key, WorkSchedule schedule) {
	}

	/** The next template, as its button does. Public for tests. */
	public void nextPreset() {
		if (!this.data.rights().canEdit() || this.presets.isEmpty()) {
			return;
		}

		this.preset = (this.preset + 1) % this.presets.size();
		this.schedule = this.presets.get(this.preset).schedule();
		this.updateButtons();
	}

	private Component presetLabel() {
		return this.preset < 0 || this.preset >= this.presets.size() ? Component.translatable("fairtrade.laws.preset.none")
			: Component.translatable("fairtrade.laws.preset", Component.translatable("fairtrade.laws.preset." + this.presets.get(this.preset).key()));
	}

	/** GLFW's control and command (macOS) modifier bits. */
	private static final int CONTROL = 0x0002 | 0x0008;
	private static final long FLASH_MILLIS = 2000L;

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (!this.councilPage && (event.modifiers() & CONTROL) != 0) {
			if (event.key() == InputConstants.KEY_C) {
				this.copyDay();
				return true;
			} else if (event.key() == InputConstants.KEY_V) {
				this.pasteDay();
				return true;
			}
		}

		return super.keyPressed(event);
	}

	/** Copies the day on the screen, as Ctrl+C does. Public for tests. */
	public void copyDay() {
		copied = this.schedule.encode();
		this.flash(Component.translatable("fairtrade.laws.copied"));
	}

	/** Pastes the copied day, as Ctrl+V does; nothing copied or no right to change it, nothing happens. Public for tests. */
	public void pasteDay() {
		if (copied == null || !this.data.rights().canEdit()) {
			return;
		}

		this.schedule = WorkSchedule.decode(copied);
		this.preset = -1;
		this.updateButtons();
		this.flash(Component.translatable("fairtrade.laws.pasted"));
	}

	private void flash(Component line) {
		this.flash = line;
		this.flashUntil = System.currentTimeMillis() + FLASH_MILLIS;
	}

	private void pickBrush(WorkSchedule.Slot slot) {
		this.brush = this.brush == slot ? null : slot;
		this.updateButtons();
	}

	private Component brushLabel(WorkSchedule.Slot slot) {
		Component name = Component.translatable("fairtrade.laws.slot." + slot.name().toLowerCase(Locale.ROOT));
		return this.brush == slot ? Component.literal("[ ").append(name).append(" ]") : name;
	}

	/** The clock hour of the cell under the mouse, or -1. */
	private int hourAt(double mouseX, double mouseY) {
		int column = (int) Math.floor((mouseX - this.gridLeft()) / CELL_WIDTH);
		if (column < 0 || column >= HOURS_PER_ROW) {
			return -1;
		}

		for (int row = 0; row < 2; row++) {
			int y = this.cellTop(row);
			if (mouseY >= y && mouseY < y + CELL_HEIGHT) {
				return hourOf(row, column);
			}
		}

		return -1;
	}

	private int gridLeft() {
		return (this.width - HOURS_PER_ROW * CELL_WIDTH) / 2;
	}

	private int cellTop(int row) {
		return this.top() + GRID_TOP + row * ROW_STEP + 10;
	}

	/** Rows of twelve hours from sunrise: 6:00 to 17:00, then 18:00 to 5:00. */
	private static int hourOf(int row, int column) {
		return (WorkSchedule.SUNRISE_HOUR + row * HOURS_PER_ROW + column) % WorkSchedule.HOURS_PER_DAY;
	}

	/**
	 * A click on an hour, as the mouse does it: the hour gets the brush's kind, or the next kind without a brush, and
	 * the hours dragged over get the same until the button is let go. Public for tests.
	 */
	public void clickHour(int hour) {
		if (!this.data.rights().canEdit()) {
			return;
		}

		this.painting = this.brush != null ? this.brush : this.schedule.at(hour).next();
		this.paint(hour);
	}

	/** The mouse is let go: dragging paints no more. Public for tests. */
	public void letGo() {
		this.painting = null;
	}

	/** Drags the held button over an hour, as the mouse does it. Public for tests. */
	public void dragOver(int hour) {
		this.paint(hour);
	}

	private void paint(int hour) {
		if (this.painting != null && this.schedule.at(hour) != this.painting) {
			this.schedule = this.schedule.withHour(hour, this.painting);
			this.preset = -1;
			this.updateButtons();
		}
	}

	/** The middle of an hour's cell on the screen, for tests. */
	public int[] cellCenter(int hour) {
		int index = Math.floorMod(hour - WorkSchedule.SUNRISE_HOUR, WorkSchedule.HOURS_PER_DAY);
		return new int[] {this.gridLeft() + (index % HOURS_PER_ROW) * CELL_WIDTH + CELL_WIDTH / 2, this.cellTop(index / HOURS_PER_ROW) + CELL_HEIGHT / 2};
	}

	/** Picks the brush as its button would (null for none), for tests. */
	public void setBrush(WorkSchedule.@Nullable Slot slot) {
		this.brush = slot;
		this.updateButtons();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!this.councilPage && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int hour = this.hourAt(event.x(), event.y());
			if (hour >= 0) {
				this.clickHour(hour);
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (this.painting != null) {
			int hour = this.hourAt(event.x(), event.y());
			if (hour >= 0) {
				this.paint(hour);
			}

			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.painting != null) {
			this.painting = null;
			return true;
		}

		return super.mouseReleased(event);
	}

	private void updateButtons() {
		for (int i = 0; i < this.brushes.size(); i++) {
			Button button = this.brushes.get(i);
			button.active = this.data.rights().canEdit();
			button.setMessage(this.brushLabel(BRUSHES[i]));
		}

		if (this.save != null) {
			this.save.active = this.data.rights().canEdit() && this.schedule.isValid();
		}

		if (this.presetButton != null) {
			this.presetButton.active = this.data.rights().canEdit();
			this.presetButton.setMessage(this.presetLabel());
		}

		if (this.calendarButton != null) {
			this.calendarButton.active = this.data.rights().canEdit();
			this.calendarButton.setMessage(this.calendarLabel());
		}

		if (this.quietButton != null) {
			this.quietButton.active = this.data.rights().canEdit();
			this.quietButton.setMessage(this.quietLabel());
		}
	}

	private void send(boolean reset) {
		if (ClientPlatform.INSTANCE.canSend(SaveLawsPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new SaveLawsPayload(this.data.bell(), this.data.entityId(), this.schedule, reset, this.calendar, this.quiet));
		}

		this.onClose();
	}

	private void toggleQuiet() {
		this.quiet = !this.quiet;
		this.updateButtons();
	}

	private Component quietLabel() {
		return Component.translatable(this.quiet ? "fairtrade.laws.quiet.on" : "fairtrade.laws.quiet.off");
	}

	/** Whether the screen keeps the quiet nights, for tests. */
	public boolean quiet() {
		return this.quiet;
	}

	/** Turns the quiet nights on or off as its button would, for tests. */
	public void setQuiet(boolean on) {
		this.quiet = on;
		this.updateButtons();
	}

	private void toggleCalendar() {
		this.calendar = !this.calendar;
		this.updateButtons();
	}

	private Component calendarLabel() {
		return Component.translatable(this.calendar ? "fairtrade.laws.calendar.on" : "fairtrade.laws.calendar.off");
	}

	/** Whether the screen keeps the calendar, for tests. */
	public boolean calendar() {
		return this.calendar;
	}

	/** Turns the calendar on or off as its button would, for tests. */
	public void setCalendar(boolean on) {
		this.calendar = on;
		this.updateButtons();
	}

	/** The schedule currently shown, for tests. */
	public WorkSchedule schedule() {
		return this.schedule;
	}

	/** Changes the shown schedule as clicks would, for tests. */
	public void setSchedule(WorkSchedule schedule) {
		this.schedule = schedule;
		this.updateButtons();
	}

	/** Presses Save, for tests. */
	public void save() {
		this.send(false);
	}

	/** What the screen was opened with, for tests. */
	public LawsScreenPayload data() {
		return this.data;
	}

	/** Opens the council page as its button would, for tests. */
	public void showCouncilPage() {
		this.showCouncil(true);
	}

	public boolean isCouncilPage() {
		return this.councilPage;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		if (this.councilPage) {
			this.extractCouncil(graphics);
		} else {
			this.extractLaws(graphics, mouseX, mouseY);
		}
	}

	private void extractLaws(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = this.top();
		graphics.centeredText(this.font, this.title, this.width / 2, top, WHITE);
		graphics.centeredText(this.font, this.subtitle(), this.width / 2, top + 12, GRAY);

		this.grid(graphics, mouseX, mouseY);
		int infoY = top + GRID_TOP + 2 * ROW_STEP + 26;
		boolean flashing = this.flash != null && System.currentTimeMillis() < this.flashUntil;
		graphics.centeredText(this.font, flashing ? this.flash : Component.translatable("fairtrade.laws.paint_hint_copy"), this.width / 2, infoY,
			flashing ? GREEN : GRAY);
		infoY += 12;
		if (!this.schedule.isValid()) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.laws.no_work"), this.width / 2, infoY, RED);
		} else {
			Component hours = Component.translatable("fairtrade.laws.hours", this.schedule.workHours(), this.schedule.sleepHours());
			graphics.centeredText(this.font, hours, this.width / 2, infoY, this.schedule.sleepHours() < 8 ? GOLD : GRAY);
		}

		int daily = this.dailyChange();
		graphics.centeredText(this.font, Component.translatable("fairtrade.laws.daily", signed(daily)), this.width / 2, infoY + 12, daily > 0 ? GOLD : GREEN);
		LawsScreenPayload.Fatigue fatigue = this.data.fatigue();
		if (!this.data.isBell()) {
			Component line = fatigue.fatigueLevel() == FatigueMath.Level.COLLAPSED
				? Component.translatable(fatigue.cleric() ? "fairtrade.laws.sick_leave_cleric" : "fairtrade.laws.sick_leave", fatigue.sickHours())
				: Component.translatable("fairtrade.laws.fatigue", Component.translatable("fairtrade.fatigue." + fatigue.fatigueLevel().key()), fatigue.value());
			graphics.centeredText(this.font, line, this.width / 2, infoY + 24, this.fatigueColor());
		}

		if (!this.data.rights().canEdit()) {
			// A free village bell the player may not take yet says why; an owned one, who keeps it.
			// Wrapped to as many lines as fit above the buttons (a bell has no fatigue line, so a line more), the whole of it
			// on hover where even that is not enough: one long line ran off both sides of the screen.
			Component line = this.data.rights().locked().isEmpty() ? Component.translatable("fairtrade.laws.read_only", this.ruler())
				: Component.literal(this.data.rights().locked());
			int y = infoY + (this.data.isBell() ? 24 : 36);
			int room = Math.max(1, (this.top() + BUTTONS_TOP - 1 - y) / 10);
			int wide = Math.min(this.width - 16, PANEL_WIDTH + 80);
			List<String> lines = new ArrayList<>();
			this.font.getSplitter().splitLines(line, wide, Style.EMPTY).forEach(part -> lines.add(part.getString()));
			if (lines.size() > room) {
				String rest = String.join(" ", lines.subList(room - 1, lines.size()));
				lines.subList(room - 1, lines.size()).clear();
				lines.add(this.font.plainSubstrByWidth(rest, wide - this.font.width("...")) + "...");
				this.locked = new int[] {(this.width - wide) / 2, y, wide, room * 10};
			} else {
				this.locked = null;
			}

			for (int i = 0; i < lines.size(); i++) {
				graphics.centeredText(this.font, Component.literal(lines.get(i)), this.width / 2, y + i * 10, RED);
			}

			if (this.locked != null && mouseX >= this.locked[0] && mouseX < this.locked[0] + this.locked[2] && mouseY >= this.locked[1]
				&& mouseY < this.locked[1] + this.locked[3]) {
				graphics.setComponentTooltipForNextFrame(this.font, List.of(line), mouseX, mouseY);
			}
		}
	}

	private void extractCouncil(GuiGraphicsExtractor graphics) {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = this.top();
		graphics.centeredText(this.font, Component.translatable("fairtrade.council.title"), this.width / 2, top, WHITE);
		graphics.centeredText(this.font, this.subtitle(), this.width / 2, top + 12, GRAY);
		List<String> council = this.data.rights().council();
		if (council.isEmpty()) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.council.empty"), this.width / 2, top + 40, GRAY);
		}

		for (int i = 0; i < council.size() && i < 2 * COUNCIL_ROWS; i++) {
			int x = left + (i / COUNCIL_ROWS) * (PANEL_WIDTH / 2);
			int y = top + 34 + (i % COUNCIL_ROWS) * 14;
			graphics.text(this.font, Component.literal(council.get(i)), x, y, WHITE);
		}

		if (this.data.rights().canManage()) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.council.hint"), this.width / 2, top + 34 + COUNCIL_ROWS * 14 - 6, GRAY);
		}
	}

	private Component subtitle() {
		if (this.data.isBell()) {
			// "You set the laws" only where that is so: not over a village bell still to be earned.
			if (this.data.rights().solo() && this.data.rights().locked().isEmpty()) {
				return Component.translatable("fairtrade.laws.solo");
			}

			if (!this.data.rights().owner().isEmpty()) {
				return Component.translatable("fairtrade.laws.owner", this.data.rights().owner());
			}

			// "Save the laws to become its owner" only where saving does that.
			return Component.translatable(this.data.rights().locked().isEmpty() ? "fairtrade.laws.unclaimed" : "fairtrade.laws.free");
		}

		return Component.translatable("fairtrade.laws.source." + this.data.lawSource().key());
	}

	private String ruler() {
		return this.data.rights().owner().isEmpty() ? "?" : this.data.rights().owner();
	}

	/** Fatigue per day under the schedule on screen, sleeping in a bed. */
	private int dailyChange() {
		return this.schedule.isValid() ? (int) Math.round(this.data.fatigueMath().dailyChange(this.schedule, true)) : 0;
	}

	private int fatigueColor() {
		return switch (this.data.fatigue().fatigueLevel()) {
			case RESTED -> GREEN;
			case TIRED -> YELLOW;
			case EXHAUSTED -> GOLD;
			case COLLAPSED -> RED;
		};
	}

	/** The day in two rows of twelve hours from sunrise, each hour over its cell: work green, meeting yellow, free time gray, sleep dark blue. */
	private void grid(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		int gridLeft = this.gridLeft();
		int now = this.minecraft != null && this.minecraft.level != null ? clockHour(this.minecraft.level.getOverworldClockTime()) : -1;
		for (int row = 0; row < 2; row++) {
			int y = this.cellTop(row);
			for (int column = 0; column < HOURS_PER_ROW; column++) {
				int hour = hourOf(row, column);
				int x = gridLeft + column * CELL_WIDTH;
				graphics.centeredText(this.font, Component.literal(String.format(Locale.ROOT, "%02d", hour)), x + CELL_WIDTH / 2, y - 10, GRAY);
				graphics.fill(x, y, x + CELL_WIDTH - 1, y + CELL_HEIGHT, color(this.schedule.at(hour)));
				if (hour == now) {
					graphics.outline(x - 1, y - 1, CELL_WIDTH + 1, CELL_HEIGHT + 2, WHITE);
				}
			}
		}

		int hovered = this.hourAt(mouseX, mouseY);
		if (hovered >= 0) {
			WorkSchedule.Slot slot = this.schedule.at(hovered);
			Component name = Component.translatable("fairtrade.laws.slot." + slot.name().toLowerCase(Locale.ROOT));
			Component line = this.schedule.isBreak(hovered) ? Component.translatable("fairtrade.laws.cell_break", String.format(Locale.ROOT, "%02d:00", hovered), name)
				: Component.translatable("fairtrade.laws.cell", String.format(Locale.ROOT, "%02d:00", hovered), name);
			graphics.setComponentTooltipForNextFrame(this.font, List.of(line), mouseX, mouseY);
		}
	}

	/** The clock hour of a day time (ticks since sunrise). */
	private static int clockHour(long dayTime) {
		long ticks = Math.floorMod(dayTime, (long) WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR);
		return (int) ((ticks / WorkSchedule.TICKS_PER_HOUR + WorkSchedule.SUNRISE_HOUR) % WorkSchedule.HOURS_PER_DAY);
	}

	private static int color(WorkSchedule.Slot slot) {
		return switch (slot) {
			case WORK -> 0xFF3FA34D;
			case MEET -> 0xFFD8B84A;
			case IDLE -> 0xFF8A8A8A;
			case REST -> 0xFF2B3A6B;
		};
	}

	private static String signed(int value) {
		return (value > 0 ? "+" : "") + value;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
