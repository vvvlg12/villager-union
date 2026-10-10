package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.network.UnionTabletPayload;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import org.jspecify.annotations.Nullable;

/**
 * The union tablet: a dark slate with two pages, switched with a button. "My affairs": what the village at the nearest
 * bell holds against the player and what is coming. "Villagers": its villagers, how tired, locked up or sick. The
 * server writes the lines (words in survival, numbers in creative); the screen lays them out and scrolls them.
 */
public class UnionTabletScreen extends Screen {
	private static final int SLATE_W = 260;
	private static final int SLATE_H = 200;
	private static final int MARGIN = 12;
	private static final int LINE = 10;
	private static final int BUTTON_H = 20;
	private static final int FRAME = 0xFF3B2A1A;
	private static final int SLATE = 0xF0182028;
	private static final int GLOW = 0xFF2E6B4F;
	private static final int TEXT = 0xFFDCEFE4;
	private static final int FADED = 0xFF8FB5A3;

	private final UnionTabletPayload data;
	private boolean villagers;
	private int scroll;
	private @Nullable Button toggle;

	public UnionTabletScreen(UnionTabletPayload data) {
		super(Component.translatable("fairtrade.tablet.title"));
		this.data = data;
	}

	private int left() {
		return (this.width - SLATE_W) / 2;
	}

	private int top() {
		return Math.max(4, (this.height - SLATE_H) / 2);
	}

	/** Which page is shown, for tests. */
	public boolean showsVillagers() {
		return this.villagers;
	}

	@Override
	protected void init() {
		int y = this.top() + SLATE_H - MARGIN - BUTTON_H;
		int w = (SLATE_W - MARGIN * 2 - 8) / 2;
		this.toggle = this.addRenderableWidget(Button.builder(this.toggleLabel(), button -> this.flip())
			.bounds(this.left() + MARGIN, y, w, BUTTON_H).build());
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(this.left() + SLATE_W - MARGIN - w, y, w, BUTTON_H).build());
	}

	private Component toggleLabel() {
		return Component.translatable(this.villagers ? "fairtrade.tablet.show_affairs" : "fairtrade.tablet.show_villagers");
	}

	/** Switches between the two pages. */
	public void flip() {
		this.villagers = !this.villagers;
		this.scroll = 0;
		if (this.toggle != null) {
			this.toggle.setMessage(this.toggleLabel());
		}
	}

	private List<FormattedCharSequence> lines() {
		List<FormattedCharSequence> lines = new ArrayList<>();
		int width = SLATE_W - MARGIN * 2;
		for (Component line : this.villagers ? this.data.villagers() : this.data.affairs()) {
			lines.addAll(this.font.split(line, width));
		}

		return lines;
	}

	/** Lines that fit between the heading and the buttons. */
	private int visible() {
		return (SLATE_H - MARGIN * 2 - BUTTON_H - 34) / LINE;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int most = Math.max(0, this.lines().size() - this.visible());
		this.scroll = Math.clamp(this.scroll - (int) Math.signum(scrollY), 0, most);
		return true;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int x = this.left();
		int y = this.top();
		graphics.fill(x - 3, y - 3, x + SLATE_W + 3, y + SLATE_H + 3, FRAME);
		graphics.fill(x, y, x + SLATE_W, y + SLATE_H, SLATE);
		graphics.fill(x + 1, y + 1, x + SLATE_W - 1, y + 2, GLOW);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int x = this.left() + MARGIN;
		int y = this.top() + MARGIN;
		Component page = Component.translatable(this.villagers ? "fairtrade.tablet.villagers" : "fairtrade.tablet.affairs");
		graphics.centeredText(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), this.left() + SLATE_W / 2, y, TEXT);
		graphics.centeredText(this.font, Component.empty().append(page).append(" · ").append(this.data.village()), this.left() + SLATE_W / 2, y + 12, FADED);
		if (this.data.exact()) {
			graphics.text(this.font, Component.translatable("fairtrade.tablet.exact"), x, y + 12, FADED, false);
		}

		List<FormattedCharSequence> lines = this.lines();
		int lineY = y + 30;
		int last = Math.min(lines.size(), this.scroll + this.visible());
		for (int i = this.scroll; i < last; i++) {
			graphics.text(this.font, lines.get(i), x, lineY, TEXT, false);
			lineY += LINE;
		}

		if (last < lines.size()) {
			graphics.text(this.font, Component.literal("..."), this.left() + SLATE_W - MARGIN - 12, lineY - LINE, FADED, false);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
