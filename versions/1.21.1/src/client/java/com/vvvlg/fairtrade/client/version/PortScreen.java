package com.vvvlg.fairtrade.client.version;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A screen written for 26.x (extractBackground, extractRenderState, mouse and key events as records) on 1.21.1's
 * Screen: the port rules make the mod's screens extend this instead of Screen. 1.21.1's render() draws the background
 * and then the screen with its widgets; its mouse and key calls become the 26.x events, and back.
 */
public abstract class PortScreen extends Screen {
	protected PortScreen(Component title) {
		super(title);
	}

	@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		Gfx gfx = Gfx.open(graphics);
		try {
			this.extractBackground(gfx, mouseX, mouseY, partialTick);
			this.extractRenderState(gfx, mouseX, mouseY, partialTick);
			gfx.flushTooltip();
		} finally {
			Gfx.close();
		}
	}

	/** Drawn from {@link #render}, through {@link #extractBackground}, as on 26.x. */
	@Override
	public final void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
	}

	/** 26.x: the dimmed world (or the menu background) behind the screen. */
	public void extractBackground(Gfx graphics, int mouseX, int mouseY, float partialTick) {
		super.renderBackground(graphics.graphics(), mouseX, mouseY, partialTick);
	}

	/**
	 * 26.x: the screen itself; here, its widgets (1.21.1's render() draws the background, which is drawn already and
	 * so left out here, then the widgets). Screens draw their own things after calling this.
	 */
	public void extractRenderState(Gfx graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics.graphics(), mouseX, mouseY, partialTick);
	}

	@Override
	public final boolean mouseClicked(double mouseX, double mouseY, int button) {
		return this.mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
	}

	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return super.mouseClicked(event.x(), event.y(), event.button());
	}

	@Override
	public final boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
		return this.mouseDragged(new MouseButtonEvent(mouseX, mouseY, button), dragX, dragY);
	}

	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		return super.mouseDragged(event.x(), event.y(), event.button(), dragX, dragY);
	}

	@Override
	public final boolean mouseReleased(double mouseX, double mouseY, int button) {
		return this.mouseReleased(new MouseButtonEvent(mouseX, mouseY, button));
	}

	public boolean mouseReleased(MouseButtonEvent event) {
		return super.mouseReleased(event.x(), event.y(), event.button());
	}

	@Override
	public final boolean keyPressed(int key, int scancode, int modifiers) {
		return this.keyPressed(new KeyEvent(key, scancode, modifiers));
	}

	public boolean keyPressed(KeyEvent event) {
		return super.keyPressed(event.key(), event.scancode(), event.modifiers());
	}
}
