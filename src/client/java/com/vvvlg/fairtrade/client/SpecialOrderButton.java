package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.mixin.AbstractContainerScreenAccessor;
import com.vvvlg.fairtrade.client.mixin.ScreenAccessor;
import com.vvvlg.fairtrade.network.OrderFormPayload;
import com.vvvlg.fairtrade.network.OrderQuotePayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * The Special order button under the offers of a master's trading screen. Shown once the server says the master takes
 * orders ({@link OrderQuotePayload}); greyed out, with the reason as its tooltip, when it can't take one now. It closes
 * the trade and opens the order's form to sign.
 */
public final class SpecialOrderButton {
	private static final int X = 5;
	private static final int WIDTH = 88;
	private static final int HEIGHT = 20;
	private static final int GAP = 4;

	private static @Nullable OrderQuotePayload current;
	private static @Nullable Button button;
	/** The quote the button's tooltip was made for. */
	private static @Nullable OrderQuotePayload shown;

	private SpecialOrderButton() {
	}

	static void receive(OrderQuotePayload payload) {
		current = payload;
	}

	/** Last quote received from the server, for tests. */
	public static @Nullable OrderQuotePayload current() {
		return current;
	}

	/** Called by MerchantScreenMixin when the trading screen lays out its widgets: the button, hidden till a quote comes. */
	public static void add(MerchantScreen screen) {
		AbstractContainerScreenAccessor bounds = (AbstractContainerScreenAccessor) screen;
		Button added = Button.builder(Component.translatable("fairtrade.order.button"), pressed -> open(screen))
			.bounds(bounds.fairtrade$getLeftPos() + X, bounds.fairtrade$getTopPos() + bounds.fairtrade$getImageHeight() + GAP, WIDTH, HEIGHT).build();
		added.visible = false;
		button = ((ScreenAccessor) screen).fairtrade$addRenderableWidget(added);
		shown = null;
	}

	/** Called every frame of the trading screen: shows the button for this trade's master only. */
	public static void update(MerchantScreen screen) {
		Button visible = button;
		if (visible == null) {
			return;
		}

		OrderQuotePayload quote = quote(screen);
		visible.visible = quote != null;
		if (quote != null && quote != shown) {
			shown = quote;
			visible.active = quote.available();
			visible.setTooltip(quote.available() ? null : Tooltip.create(quote.reason()));
		}
	}

	private static @Nullable OrderQuotePayload quote(MerchantScreen screen) {
		OrderQuotePayload quote = current;
		return quote != null && quote.containerId() == screen.getMenu().containerId ? quote : null;
	}

	private static void open(MerchantScreen screen) {
		OrderQuotePayload quote = quote(screen);
		Minecraft minecraft = Minecraft.getInstance();
		if (quote == null || !quote.available() || minecraft.player == null) {
			return;
		}

		// The trade ends (the server hears of it), and the master lays out its form.
		minecraft.player.closeContainer();
		minecraft.gui.setScreen(new OrderFormScreen(OrderFormPayload.draft(quote)));
	}
}
