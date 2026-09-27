package com.vvvlg.fairtrade.client.laws;

import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * The laws screen: the working day of a village (at its bell) or of one villager (with a work schedule). Four
 * hours can be moved with arrows; a bar shows the day, and the fatigue it will cause is shown below.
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

	private final LawsScreenPayload data;
	private WorkSchedule schedule;
	private final List<Button> arrows = new ArrayList<>();
	private @Nullable Button save;

	public LawsScreen(LawsScreenPayload data) {
		super(data.title());
		this.data = data;
		this.schedule = data.schedule();
	}

	@Override
	protected void init() {
		this.arrows.clear();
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
		boolean villagerWithOwn = !this.data.isBell() && this.data.lawSource() == Laws.Source.PERSONAL;
		int buttonWidth = villagerWithOwn ? 84 : 126;
		this.save = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.save"), button -> this.send(false))
			.bounds(left, buttonsY, buttonWidth, 20).build());
		if (villagerWithOwn) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.laws.reset"), button -> this.send(true))
				.bounds(left + buttonWidth + 4, buttonsY, buttonWidth, 20).build()).active = this.data.canEdit();
		}

		this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
			.bounds(left + PANEL_WIDTH - buttonWidth, buttonsY, buttonWidth, 20).build());
		this.updateButtons();
	}

	private int top() {
		return Math.max(8, (this.height - 250) / 2);
	}

	private void move(int field, int delta) {
		this.schedule = this.schedule.with(field, delta);
		this.updateButtons();
	}

	private void updateButtons() {
		for (Button arrow : this.arrows) {
			arrow.active = this.data.canEdit();
		}

		if (this.save != null) {
			this.save.active = this.data.canEdit() && this.schedule.isValid();
		}
	}

	private void send(boolean reset) {
		if (ClientPlayNetworking.canSend(SaveLawsPayload.TYPE)) {
			ClientPlayNetworking.send(new SaveLawsPayload(this.data.bell(), this.data.entityId(), this.schedule, reset));
		}

		this.onClose();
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

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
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
		if (!this.data.isBell()) {
			Component fatigue = Component.translatable("fairtrade.laws.fatigue", Component.translatable("fairtrade.fatigue." + this.data.level().key()), this.data.fatigue());
			graphics.centeredText(this.font, fatigue, this.width / 2, infoY + 24, this.fatigueColor());
		}

		if (!this.data.canEdit()) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.laws.read_only", this.data.owner()), this.width / 2, infoY + 36, RED);
		}
	}

	private Component subtitle() {
		if (this.data.isBell()) {
			return this.data.owner().isEmpty()
				? Component.translatable("fairtrade.laws.unclaimed")
				: Component.translatable("fairtrade.laws.owner", this.data.owner());
		}

		return Component.translatable("fairtrade.laws.source." + this.data.lawSource().key());
	}

	/** Fatigue per day under the schedule on screen, sleeping in a bed. */
	private int dailyChange() {
		return this.schedule.isValid() ? (int) Math.round(this.data.fatigueMath().dailyChange(this.schedule, true)) : 0;
	}

	private int fatigueColor() {
		return switch (this.data.level()) {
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
