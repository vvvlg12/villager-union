package com.vvvlg.fairtrade.client.debug;

import com.vvvlg.fairtrade.network.DebugPanelPayload;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * The operator's debug panel (/fairtrade debug): buttons that set up a rally, the village's grievances, the scenes that
 * bring a rally about and the time, by tab; under them what the last one said and what the nearest bell's union is up
 * to, brought up to date every couple of seconds. Each button runs a /fairtrade command, so the server checks the
 * player may.
 */
public class DebugPanelScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFA0A0A0;
	private static final int GOLD = 0xFFFFD27F;
	private static final int PANEL = 0xA0000000;
	private static final int BUTTON_HEIGHT = 20;
	private static final int ROW = 22;
	private static final int MARGIN = 8;
	private static final int REFRESH_TICKS = 40;

	/**
	 * A button of the panel.
	 *
	 * @param label    its text's key
	 * @param command  the command it runs, without the slash
	 */
	private record Action(String label, String command) {
	}

	private enum Tab {
		TIME("fairtrade.debug.tab.time", "fairtrade.debug.hint.time", List.of(
			new Action("fairtrade.debug.button.hour", "fairtrade debug time hours 1"),
			new Action("fairtrade.debug.button.hours3", "fairtrade debug time hours 3"),
			new Action("fairtrade.debug.button.hours6", "fairtrade debug time hours 6"),
			new Action("fairtrade.debug.button.day", "fairtrade debug time days 1"),
			new Action("fairtrade.debug.button.days3", "fairtrade debug time days 3"),
			new Action("fairtrade.debug.button.days7", "fairtrade debug time days 7"),
			new Action("fairtrade.debug.button.morning", "fairtrade debug time morning"),
			new Action("fairtrade.debug.button.work", "fairtrade debug time work"),
			new Action("fairtrade.debug.button.evening", "fairtrade debug time evening"),
			new Action("fairtrade.debug.button.night", "fairtrade debug time night"),
			new Action("fairtrade.debug.button.to_rally", "fairtrade debug time rally"),
			new Action("fairtrade.debug.button.to_market", "fairtrade debug time market"),
			new Action("fairtrade.debug.button.to_day_off", "fairtrade debug time day_off"),
			new Action("fairtrade.debug.button.finish_order", "fairtrade debug order finish"))),
		RALLY("fairtrade.debug.tab.rally", "fairtrade.debug.hint.rally", List.of(
			new Action("fairtrade.debug.button.petition", "fairtrade rally petition @s"),
			new Action("fairtrade.debug.button.start", "fairtrade rally start @s"),
			new Action("fairtrade.debug.button.stop", "fairtrade rally stop"),
			new Action("fairtrade.debug.button.forgive", "fairtrade rally forgive @s"),
			new Action("fairtrade.debug.button.thanks", "fairtrade rally thanks @s"),
			new Action("fairtrade.debug.button.rally_demo", "fairtrade rally demo"),
			new Action("fairtrade.debug.button.status", "fairtrade rally"),
			new Action("fairtrade.debug.button.why", "fairtrade rally debug"))),
		UNION("fairtrade.debug.tab.union", "fairtrade.debug.hint.union", List.of(
			new Action("fairtrade.debug.button.threshold", "fairtrade debug union threshold"),
			new Action("fairtrade.debug.button.prisoners", "fairtrade debug union points prisoners 3"),
			new Action("fairtrade.debug.button.killing", "fairtrade debug union points killing 5"),
			new Action("fairtrade.debug.button.overwork", "fairtrade debug union points overwork 3"),
			new Action("fairtrade.debug.button.children", "fairtrade debug union points children 6"),
			new Action("fairtrade.debug.button.homes", "fairtrade debug union points homes 2"),
			new Action("fairtrade.debug.button.ignored1", "fairtrade debug union ignored 1"),
			new Action("fairtrade.debug.button.ignored2", "fairtrade debug union ignored 2"),
			new Action("fairtrade.debug.button.golem", "fairtrade debug union golem"),
			new Action("fairtrade.debug.button.boycott", "fairtrade debug union boycott"),
			new Action("fairtrade.debug.button.reset", "fairtrade debug union reset"))),
		SCENE("fairtrade.debug.tab.scene", "fairtrade.debug.hint.scene", List.of(
			new Action("fairtrade.debug.button.village", "fairtrade debug scene village"),
			new Action("fairtrade.debug.button.village_force", "fairtrade debug scene village force"),
			new Action("fairtrade.debug.button.cage", "fairtrade debug scene cage"),
			new Action("fairtrade.debug.button.boat", "fairtrade debug scene boat"),
			new Action("fairtrade.debug.button.hit", "fairtrade debug scene hit"),
			new Action("fairtrade.debug.button.kill", "fairtrade debug scene kill"),
			new Action("fairtrade.debug.button.overwork_scene", "fairtrade debug scene overwork"),
			new Action("fairtrade.debug.button.bed", "fairtrade debug scene bed"),
			new Action("fairtrade.debug.button.demo_street", "fairtrade demo")));

		private final String title;
		private final String hint;
		private final List<Action> actions;

		Tab(String title, String hint, List<Action> actions) {
			this.title = title;
			this.hint = hint;
			this.actions = actions;
		}
	}

	/** The tab open last, kept while the game runs. */
	private static Tab tab = Tab.TIME;

	private DebugPanelPayload data;
	private List<Component> log;
	private int ticks;
	private int scroll;
	private int panelTop;

	public DebugPanelScreen(DebugPanelPayload data) {
		super(Component.translatable("fairtrade.debug.panel.title"));
		this.data = data;
		this.log = data.log();
	}

	/** New word from the server; a refresh that brings no answer keeps the last one. */
	public void update(DebugPanelPayload data) {
		this.data = data;
		if (!data.log().isEmpty()) {
			this.log = data.log();
			this.scroll = 0;
		}
	}

	public DebugPanelPayload data() {
		return this.data;
	}

	/** What the last command run from the panel said. */
	public List<Component> log() {
		return this.log;
	}

	/** Opens the tab with this index (0 to 3), as clicking it does. */
	public void selectTab(int index) {
		tab = Tab.values()[index];
		this.rebuildWidgets();
	}

	private int columns() {
		return this.width >= 400 ? 3 : 2;
	}

	private int buttonWidth() {
		return Math.min(140, (this.width - 2 * MARGIN) / this.columns() - 4);
	}

	@Override
	protected void init() {
		Tab[] tabs = Tab.values();
		int tabWidth = Math.min(100, (this.width - 2 * MARGIN) / tabs.length - 4);
		int tabsLeft = this.width / 2 - (tabs.length * (tabWidth + 4) - 4) / 2;
		for (int i = 0; i < tabs.length; i++) {
			Tab each = tabs[i];
			Component label = Component.translatable(each.title);
			Button button = Button.builder(each == tab ? Component.literal("> ").append(label).append(" <") : label, b -> {
				tab = each;
				this.rebuildWidgets();
			}).bounds(tabsLeft + i * (tabWidth + 4), 22, tabWidth, BUTTON_HEIGHT).build();
			button.active = each != tab;
			this.addRenderableWidget(button);
		}

		int columns = this.columns();
		int width = this.buttonWidth();
		int left = this.width / 2 - (columns * (width + 4) - 4) / 2;
		int top = 22 + ROW + 4;
		List<Action> actions = tab.actions;
		for (int i = 0; i < actions.size(); i++) {
			Action action = actions.get(i);
			this.addRenderableWidget(Button.builder(Component.translatable(action.label()), b -> this.run(action.command()))
				.bounds(left + i % columns * (width + 4), top + i / columns * ROW, width, BUTTON_HEIGHT).build());
		}

		int rows = (actions.size() + columns - 1) / columns;
		this.panelTop = top + rows * ROW + 4;
		int bottom = this.height - BUTTON_HEIGHT - 6;
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.debug.button.refresh"), b -> this.refresh())
			.bounds(this.width / 2 - 104, bottom, 100, BUTTON_HEIGHT).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> this.onClose())
			.bounds(this.width / 2 + 4, bottom, 100, BUTTON_HEIGHT).build());
	}

	private void run(String command) {
		if (this.minecraft != null && this.minecraft.player != null) {
			this.minecraft.player.connection.sendCommand("fairtrade debug run " + command);
			this.ticks = 0;
		}
	}

	private void refresh() {
		if (this.minecraft != null && this.minecraft.player != null) {
			this.minecraft.player.connection.sendCommand("fairtrade debug panel refresh");
			this.ticks = 0;
		}
	}

	@Override
	public void tick() {
		super.tick();
		// The union moves on by itself (and a moment after a button: a blow is counted within the second).
		if (++this.ticks >= REFRESH_TICKS) {
			this.refresh();
		}
	}

	/** What the last command said, the status and the tab's hint, wrapped to the panel's width. */
	private List<Line> lines(int width) {
		List<Line> lines = new ArrayList<>();
		if (!this.log.isEmpty()) {
			lines.add(new Line(Component.translatable("fairtrade.debug.panel.log").getVisualOrderText(), GOLD));
			for (Component entry : this.log) {
				this.font.split(entry, width).forEach(line -> lines.add(new Line(line, WHITE)));
			}
		}

		lines.add(new Line(Component.translatable("fairtrade.debug.panel.status").getVisualOrderText(), GOLD));
		for (Component entry : this.data.status()) {
			this.font.split(entry, width).forEach(line -> lines.add(new Line(line, WHITE)));
		}

		for (FormattedCharSequence line : this.font.split(Component.translatable(tab.hint), width)) {
			lines.add(new Line(line, GRAY));
		}

		return lines;
	}

	private record Line(FormattedCharSequence text, int color) {
	}

	private int panelBottom() {
		return this.height - BUTTON_HEIGHT - 10;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (y >= this.panelTop) {
			this.scroll = Math.max(0, this.scroll - (int) Math.signum(scrollY));
			return true;
		}

		return super.mouseScrolled(x, y, scrollX, scrollY);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		graphics.centeredText(this.font, this.title, this.width / 2, 8, WHITE);

		int left = Math.max(MARGIN, this.width / 2 - 230);
		int right = Math.min(this.width - MARGIN, this.width / 2 + 230);
		int bottom = this.panelBottom();
		if (bottom - this.panelTop < this.font.lineHeight) {
			return;
		}

		graphics.fill(left, this.panelTop, right, bottom, PANEL);
		List<Line> lines = this.lines(right - left - 8);
		int fits = Math.max(1, (bottom - this.panelTop - 4) / (this.font.lineHeight + 1));
		this.scroll = Math.min(this.scroll, Math.max(0, lines.size() - fits));
		int y = this.panelTop + 3;
		for (int i = this.scroll; i < lines.size() && i < this.scroll + fits; i++) {
			graphics.text(this.font, lines.get(i).text(), left + 4, y, lines.get(i).color(), true);
			y += this.font.lineHeight + 1;
		}

		// Below the panel, by the buttons: the lines shown of how many (the wheel scrolls them).
		if (lines.size() > fits) {
			Component more = Component.literal((this.scroll + 1) + "-" + Math.min(lines.size(), this.scroll + fits) + "/" + lines.size());
			graphics.text(this.font, more, right - this.font.width(more), this.height - BUTTON_HEIGHT / 2 - 10, GRAY, true);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
