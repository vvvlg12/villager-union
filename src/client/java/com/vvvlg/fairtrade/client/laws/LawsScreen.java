package com.vvvlg.fairtrade.client.laws;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.CouncilPayload;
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
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * The laws screen: the working day of a village (at its bell) or of one villager (with a work schedule). Four
 * hours can be moved with arrows; a bar shows the day, and the fatigue it will cause is shown below. A bell in a
 * world others can join also has a council page: who rules the village, adding and removing members, handing the
 * bell over or giving it up (the last two ask for a second click, no extra window).
 */
public class LawsScreen extends Screen {
	private static final String[] FIELDS = {"wake_up", "work_start", "work_end", "bedtime"};
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int GREEN = 0xFF55FF55;
	private static final int YELLOW = 0xFFFFFF55;
	private static final int GOLD = 0xFFFFAA00;
	private static final int RED = 0xFFFF5555;
	private static final int ROW_HEIGHT = 22;
	private static final int PANEL_WIDTH = 260;
	private static final int COUNCIL_ROWS = 8;

	private final LawsScreenPayload data;
	private WorkSchedule schedule;
	/** Bell screen: the village keeps the calendar. */
	private boolean calendar;
	private @Nullable Button calendarButton;
	private boolean councilPage;
	private final List<Button> arrows = new ArrayList<>();
	private @Nullable Button save;
	private @Nullable EditBox nameBox;
	/** The action waiting for its second click, or null. */
	private CouncilPayload.@Nullable Action confirming;

	public LawsScreen(LawsScreenPayload data, boolean councilPage) {
		super(data.title());
		this.data = data;
		this.schedule = data.schedule();
		this.calendar = data.calendar();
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
		this.arrows.clear();
		this.save = null;
		this.calendarButton = null;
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
		for (int field = 0; field < FIELDS.length; field++) {
			int y = top + 34 + field * ROW_HEIGHT;
			int f = field;
			this.arrows.add(this.addRenderableWidget(Button.builder(Component.literal("<"), button -> this.move(f, -1))
				.bounds(left + PANEL_WIDTH - 90, y, 20, 20).build()));
			this.arrows.add(this.addRenderableWidget(Button.builder(Component.literal(">"), button -> this.move(f, 1))
				.bounds(left + PANEL_WIDTH - 20, y, 20, 20).build()));
		}

		int buttonsY = top + 34 + FIELDS.length * ROW_HEIGHT + 74;
		if (this.data.isBell()) {
			// Days off and market days: a switch of the village laws, kept by Save.
			this.calendarButton = this.addRenderableWidget(Button.builder(this.calendarLabel(), button -> this.toggleCalendar())
				.tooltip(Tooltip.create(Component.translatable("fairtrade.laws.calendar.tooltip")))
				.bounds(left, buttonsY, PANEL_WIDTH, 20).build());
			buttonsY += 24;
		}

		boolean villagerWithOwn = !this.data.isBell() && this.data.lawSource() == Laws.Source.PERSONAL;
		boolean third = villagerWithOwn || this.hasCouncil();
		int buttonWidth = third ? 84 : 126;
		this.save = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.save"), button -> this.send(false))
			.bounds(left, buttonsY, buttonWidth, 20).build());
		if (villagerWithOwn) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.reset"), button -> this.send(true))
				.bounds(left + buttonWidth + 4, buttonsY, buttonWidth, 20).build()).active = this.data.rights().canEdit();
		} else if (this.hasCouncil()) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.council.title"), button -> this.showCouncil(true))
				.bounds(left + buttonWidth + 4, buttonsY, buttonWidth, 20).build());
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

	private void move(int field, int delta) {
		this.schedule = this.schedule.with(field, delta);
		this.updateButtons();
	}

	private void updateButtons() {
		for (Button arrow : this.arrows) {
			arrow.active = this.data.rights().canEdit();
		}

		if (this.save != null) {
			this.save.active = this.data.rights().canEdit() && this.schedule.isValid();
		}

		if (this.calendarButton != null) {
			this.calendarButton.active = this.data.rights().canEdit();
			this.calendarButton.setMessage(this.calendarLabel());
		}
	}

	private void send(boolean reset) {
		if (ClientPlatform.INSTANCE.canSend(SaveLawsPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new SaveLawsPayload(this.data.bell(), this.data.entityId(), this.schedule, reset, this.calendar));
		}

		this.onClose();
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

	/** Changes the shown schedule as the arrows would, for tests. */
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
			this.extractLaws(graphics);
		}
	}

	private void extractLaws(GuiGraphicsExtractor graphics) {
		int left = (this.width - PANEL_WIDTH) / 2;
		int top = this.top();
		graphics.centeredText(this.font, this.title, this.width / 2, top, WHITE);
		graphics.centeredText(this.font, this.subtitle(), this.width / 2, top + 12, GRAY);

		for (int field = 0; field < FIELDS.length; field++) {
			int y = top + 34 + field * ROW_HEIGHT;
			graphics.text(this.font, Component.translatable("fairtrade.laws.field." + FIELDS[field]), left, y + 6, WHITE);
			graphics.centeredText(this.font, Component.literal(clock(this.schedule.hour(field))), left + PANEL_WIDTH - 45, y + 6, YELLOW);
		}

		int barY = top + 34 + FIELDS.length * ROW_HEIGHT + 4;
		this.bar(graphics, left, barY);
		int infoY = barY + 16;
		if (!this.schedule.isValid()) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.laws.invalid"), this.width / 2, infoY, RED);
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
			graphics.centeredText(this.font, Component.translatable("fairtrade.laws.read_only", this.ruler()), this.width / 2, infoY + 36, RED);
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
			if (this.data.rights().solo()) {
				return Component.translatable("fairtrade.laws.solo");
			}

			return this.data.rights().owner().isEmpty()
				? Component.translatable("fairtrade.laws.unclaimed")
				: Component.translatable("fairtrade.laws.owner", this.data.rights().owner());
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

	/** One day from 6:00 to 6:00: work green, meeting yellow, idle gray, sleep dark blue. */
	private void bar(GuiGraphicsExtractor graphics, int left, int y) {
		int hours = WorkSchedule.HOURS_PER_DAY;
		int cell = PANEL_WIDTH / hours;
		int x0 = left + (PANEL_WIDTH - cell * hours) / 2;
		for (int hour = 0; hour < hours; hour++) {
			long dayTime = (long) hour * WorkSchedule.TICKS_PER_HOUR + WorkSchedule.TICKS_PER_HOUR / 2;
			int color = switch (this.schedule.slotAt(dayTime)) {
				case WORK -> 0xFF3FA34D;
				case MEET -> 0xFFD8B84A;
				case IDLE -> 0xFF8A8A8A;
				case REST -> 0xFF2B3A6B;
			};
			graphics.fill(x0 + hour * cell, y, x0 + (hour + 1) * cell - 1, y + 8, color);
		}
	}

	private static String clock(int hour) {
		return String.format(Locale.ROOT, "%02d:00", hour);
	}

	private static String signed(int value) {
		return (value > 0 ? "+" : "") + value;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
