package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.mixin.AbstractContainerScreenAccessor;
import com.vvvlg.fairtrade.client.mixin.MerchantScreenAccessor;
import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.network.PriceBreakdownPayload;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import org.jspecify.annotations.Nullable;

/**
 * How the price of an offer comes about, as a tooltip over its row on the trading screen (away from the items, which
 * have their own): the base price, each discount and markup, the floor and the price now. Needs the mod on both sides.
 */
public final class PriceTooltip {
	/** Where vanilla's offer rows are, in the screen's own pixels. */
	private static final int ROW_X = 5;
	private static final int ROW_Y = 18;
	private static final int ROW_WIDTH = 88;
	private static final int ROW_HEIGHT = 20;
	private static final int ROWS = 7;
	/** The items in a row (the costs and the result), from its left: their own tooltips show over them. */
	private static final int[] ITEMS = {5, 35, 68};
	private static final int ITEM_SIZE = 16;

	private static @Nullable PriceBreakdownPayload current;

	private PriceTooltip() {
	}

	static void receive(PriceBreakdownPayload payload) {
		current = payload;
	}

	/** Called by MerchantScreenMixin after the trading screen draws its contents. */
	public static void draw(MerchantScreen screen, GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		PriceBreakdownPayload prices = current;
		if (prices == null || prices.containerId() != screen.getMenu().containerId) {
			return;
		}

		AbstractContainerScreenAccessor bounds = (AbstractContainerScreenAccessor) screen;
		int x = mouseX - bounds.fairtrade$getLeftPos() - ROW_X;
		int y = mouseY - bounds.fairtrade$getTopPos() - ROW_Y;
		if (x < 0 || x >= ROW_WIDTH || y < 0 || y >= ROWS * ROW_HEIGHT || overItem(x)) {
			return;
		}

		int index = ((MerchantScreenAccessor) screen).fairtrade$getScrollOff() + y / ROW_HEIGHT;
		List<PriceFloor.Breakdown> breakdowns = prices.breakdowns();
		MerchantOffers offers = screen.getMenu().getOffers();
		if (index >= breakdowns.size() || index >= offers.size()) {
			return;
		}

		MerchantOffer offer = offers.get(index);
		graphics.setComponentTooltipForNextFrame(Minecraft.getInstance().font, lines(breakdowns.get(index), offer.getCostA().getCount()), mouseX, mouseY);
	}

	private static boolean overItem(int x) {
		for (int item : ITEMS) {
			if (x >= item && x < item + ITEM_SIZE) {
				return true;
			}
		}

		return false;
	}

	/** The lines of the tooltip: only the parts there are. Price now: the offer's first cost as vanilla shows it (0 to leave it out). */
	public static List<Component> lines(PriceFloor.Breakdown price, int now) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.translatable("fairtrade.price.title").withStyle(ChatFormatting.GOLD));
		lines.add(Component.translatable("fairtrade.price.base", price.base()).withStyle(ChatFormatting.GRAY));
		part(lines, "fairtrade.price.cured", price.cured());
		part(lines, "fairtrade.price.reputation", price.reputation());
		part(lines, "fairtrade.price.hero", price.hero());
		part(lines, "fairtrade.price.markup", price.markup());
		if (now > 0) {
			part(lines, "fairtrade.price.demand", now - price.price());
		}

		if (price.floor() > 0) {
			lines.add(price.raised() > 0
				? Component.translatable("fairtrade.price.floor_reached", price.floor(), signed(price.raised())).withStyle(ChatFormatting.YELLOW)
				: Component.translatable("fairtrade.price.floor", price.floor()).withStyle(ChatFormatting.DARK_GRAY));
		}

		lines.add(Component.translatable("fairtrade.price.now", now > 0 ? now : price.price()).withStyle(ChatFormatting.WHITE));
		return lines;
	}

	/** A discount in green, a markup in red; nothing for none. */
	private static void part(List<Component> lines, String key, int change) {
		if (change != 0) {
			lines.add(Component.translatable(key, signed(change)).withStyle(change < 0 ? ChatFormatting.GREEN : ChatFormatting.RED));
		}
	}

	private static String signed(int change) {
		return change > 0 ? "+" + change : Integer.toString(change);
	}
}
