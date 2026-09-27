package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.mixin.AbstractContainerScreenAccessor;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.network.TraderStatusPayload;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jspecify.annotations.Nullable;

/** Colored status line above the trading screen, e.g. "At the shop (tier 2, -5%)". Needs the mod on both sides. */
public final class TradeStatusBadge {
	private static final int GREEN = 0xFF55FF55;
	private static final int YELLOW = 0xFFFFFF55;
	private static final int GOLD = 0xFFFFAA00;
	private static final int RED = 0xFFFF5555;

	private static @Nullable TraderStatusPayload current;

	private TradeStatusBadge() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(TraderStatusPayload.TYPE, (payload, context) -> current = payload);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof MerchantScreen merchantScreen) {
				ScreenEvents.afterExtract(screen).register((s, graphics, mouseX, mouseY, delta) -> draw(merchantScreen, graphics));
			}
		});
	}

	/** Last status received from the server, for tests. */
	public static @Nullable TraderStatusPayload current() {
		return current;
	}

	private static void draw(MerchantScreen screen, GuiGraphicsExtractor graphics) {
		TraderStatusPayload status = current;
		// The status belongs to one specific trading screen; an older one must not leak into the next trade.
		if (status == null || !ConfigManager.get().client.showStatusBadge || status.containerId() != screen.getMenu().containerId) {
			return;
		}

		AbstractContainerScreenAccessor bounds = (AbstractContainerScreenAccessor) screen;
		Font font = Minecraft.getInstance().font;
		int x = bounds.fairtrade$getLeftPos() + bounds.fairtrade$getImageWidth() / 2;
		int y = bounds.fairtrade$getTopPos() - font.lineHeight - 4;
		int color = status.fatigueLevel() != FatigueMath.Level.RESTED ? RED
			: status.moodLevel() != LeisureMath.Mood.FINE && status.traderState() == TraderState.AT_SHOP ? GOLD
			: color(status.traderState());
		graphics.centeredText(font, text(status), x, y, color);
	}

	public static Component text(TraderStatusPayload status) {
		MutableComponent text = Component.empty().append(stateText(status));
		FatigueMath.Level fatigue = status.fatigueLevel();
		if (fatigue != FatigueMath.Level.RESTED) {
			text.append(" · ").append(Component.translatable("fairtrade.fatigue." + fatigue.key()));
		}

		LeisureMath.Mood mood = status.moodLevel();
		if (mood != LeisureMath.Mood.FINE) {
			text.append(" · ").append(Component.translatable("fairtrade.mood." + mood.key()));
		}

		return text;
	}

	private static Component stateText(TraderStatusPayload status) {
		TraderState state = status.traderState();
		Component name = Component.translatable("fairtrade.state." + state.key());
		String price = signed(status.pricePercent());
		if (state != TraderState.AT_SHOP) {
			return Component.translatable("fairtrade.badge.penalty", name, price);
		}

		return status.xpPercent() > 0
			? Component.translatable("fairtrade.badge.at_shop_xp", name, Component.translatable("fairtrade.tier." + status.tier()), price, signed(status.xpPercent()))
			: Component.translatable("fairtrade.badge.at_shop", name, Component.translatable("fairtrade.tier." + status.tier()), price);
	}

	private static int color(TraderState state) {
		return switch (state) {
			case AT_SHOP -> GREEN;
			case AWAY -> YELLOW;
			case NO_SHOP, OFF_HOURS -> GOLD;
			case CONFINED, IN_VEHICLE -> RED;
		};
	}

	private static String signed(int percent) {
		return (percent > 0 ? "+" : "") + percent + "%";
	}
}
