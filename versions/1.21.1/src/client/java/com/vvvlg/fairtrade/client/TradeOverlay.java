package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.version.Gfx;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * What the mod adds to the trading screen on 1.21.1: the status badge, the stock under each offer's arrow and the
 * price breakdown tooltip. 26.x does it from a mixin inside the screen's own drawing; here the loaders' screen events
 * call {@link #draw} once the screen has drawn itself (Fabric's ScreenEvents.afterRender, NeoForge's
 * ScreenEvent.Render.Post), and the offer rows are placed by the screen's fixed size (276 x 166, centred) and how far
 * the list is scrolled.
 */
public final class TradeOverlay {
	private static final int IMAGE_W = 276;
	private static final int IMAGE_H = 166;
	/** Where the first offer row's items are, from the screen's top: vanilla's {@code top + 16 + 1 + 2}. */
	private static final int FIRST_ROW_Y = 19;
	private static final int ROW_HEIGHT = 20;
	private static final int ROWS = 7;

	private TradeOverlay() {
	}

	public static void draw(MerchantScreen screen, GuiGraphics graphics, int mouseX, int mouseY) {
		Gfx gfx = new Gfx(graphics);
		TradeStatusBadge.draw(screen, gfx);

		MerchantOffers offers = screen.getMenu().getOffers();
		int left = (screen.width - IMAGE_W) / 2;
		int top = (screen.height - IMAGE_H) / 2;
		int scroll = ((com.vvvlg.fairtrade.client.mixin.MerchantScreenAccessor) screen).fairtrade$getScrollOff();
		for (int row = 0; row < ROWS && scroll + row < offers.size(); row++) {
			TradeStock.draw(gfx, offers.get(scroll + row), left, top + FIRST_ROW_Y + row * ROW_HEIGHT);
		}

		PriceTooltip.draw(screen, gfx, mouseX, mouseY);
		gfx.flushTooltip();
	}
}
