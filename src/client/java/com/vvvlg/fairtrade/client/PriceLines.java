package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.core.PriceFloor;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * How a price comes about, as lines of a tooltip: the base price, curing, reputation, the hero, the shop, demand, the
 * floor and the price now. The trading screen's offers ({@link PriceTooltip}) and the special order's form show it.
 */
public final class PriceLines {
	private PriceLines() {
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
