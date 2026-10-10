package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.network.OrderAnswerPayload;
import com.vvvlg.fairtrade.network.OrderQuotePayload;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;

/**
 * The master's special order, in its own words: "Sure? I take X now and Y later, and I'll be busy N days", how the
 * price comes about, and Accept or Decline. Accepting pays the deposit for the ticket; declining just closes it.
 */
public class SpecialOrderScreen extends Screen {
	private static final int PANEL_W = 260;
	private static final int MARGIN = 12;
	private static final int BUTTON_W = 100;
	private static final int BUTTON_H = 20;
	private static final int PANEL = 0xE0201812;
	private static final int EDGE = 0xFF8B6B3E;
	private static final int TEXT = 0xFFF1E4C3;
	private static final int FADED = 0xFFB8A888;

	private final OrderQuotePayload quote;
	private final Component master;

	public SpecialOrderScreen(OrderQuotePayload quote) {
		super(Component.translatable("fairtrade.order.dialog.title"));
		this.quote = quote;
		Minecraft minecraft = Minecraft.getInstance();
		Entity villager = minecraft.level != null ? minecraft.level.getEntity(quote.villager()) : null;
		this.master = villager != null ? villager.getDisplayName() : Component.translatable("fairtrade.order.dialog.master");
	}

	private Component speech() {
		return Component.translatable("fairtrade.order.dialog.text", this.quote.deposit(), this.quote.remainder(), this.quote.days());
	}

	private List<Component> price() {
		return PriceTooltip.lines(this.quote.breakdown(), this.quote.deposit() + this.quote.remainder());
	}

	private int panelHeight() {
		int width = PANEL_W - MARGIN * 2;
		return MARGIN + 12 + 12 + this.font.split(this.speech(), width).size() * 10 + 6
			+ this.font.split(Component.translatable("fairtrade.order.dialog.meanwhile"), width).size() * 10 + 8 + this.price().size() * 10 + 8 + BUTTON_H
			+ MARGIN;
	}

	private int left() {
		return (this.width - PANEL_W) / 2;
	}

	private int top() {
		return Math.max(4, (this.height - this.panelHeight()) / 2);
	}

	@Override
	protected void init() {
		int y = this.top() + this.panelHeight() - MARGIN - BUTTON_H;
		int middle = this.left() + PANEL_W / 2;
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.order.dialog.accept"), button -> this.accept())
			.bounds(middle - BUTTON_W - 4, y, BUTTON_W, BUTTON_H).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.order.dialog.decline"), button -> this.onClose())
			.bounds(middle + 4, y, BUTTON_W, BUTTON_H).build());
	}

	private void accept() {
		if (ClientPlatform.INSTANCE.canSend(OrderAnswerPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new OrderAnswerPayload(this.quote.villager()));
		}

		this.onClose();
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int x = this.left();
		int y = this.top();
		int h = this.panelHeight();
		graphics.fill(x - 1, y - 1, x + PANEL_W + 1, y + h + 1, EDGE);
		graphics.fill(x, y, x + PANEL_W, y + h, PANEL);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int x = this.left() + MARGIN;
		int y = this.top() + MARGIN;
		int width = PANEL_W - MARGIN * 2;
		graphics.centeredText(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), this.left() + PANEL_W / 2, y, TEXT);
		y += 12;
		graphics.text(this.font, Component.translatable("fairtrade.order.dialog.speaker", this.master).withStyle(ChatFormatting.ITALIC), x, y, FADED, false);
		y += 12;
		y = this.paragraph(graphics, this.speech(), x, y, width, TEXT) + 6;
		y = this.paragraph(graphics, Component.translatable("fairtrade.order.dialog.meanwhile"), x, y, width, FADED) + 8;
		for (Component line : this.price()) {
			graphics.text(this.font, line, x, y, TEXT, false);
			y += 10;
		}
	}

	/** Word-wrapped text; returns the y under it. */
	private int paragraph(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
		for (FormattedCharSequence line : this.font.split(text, width)) {
			graphics.text(this.font, line, x, y, color, false);
			y += 10;
		}

		return y;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
