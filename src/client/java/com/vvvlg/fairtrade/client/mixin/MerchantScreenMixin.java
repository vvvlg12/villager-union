package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.PriceTooltip;
import com.vvvlg.fairtrade.client.SpecialOrderButton;
import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.TradeStock;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.item.trading.MerchantOffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Draws the status badge, the stock left of each offer and the price breakdown over the trading screen, and adds the
 * Special order button to it, the same way on every mod loader.
 */
@Mixin(MerchantScreen.class)
abstract class MerchantScreenMixin {
	@Inject(method = "init", at = @At("TAIL"))
	private void fairtrade$addOrderButton(CallbackInfo ci) {
		SpecialOrderButton.add((MerchantScreen) (Object) this);
	}

	@Inject(method = "extractContents", at = @At("TAIL"))
	private void fairtrade$drawBadge(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		MerchantScreen screen = (MerchantScreen) (Object) this;
		TradeStatusBadge.draw(screen, graphics);
		SpecialOrderButton.update(screen);
		PriceTooltip.draw(screen, graphics, mouseX, mouseY);
	}

	// Each offer row draws its arrow here: how many more times it can be traded goes under it.
	@Inject(method = "extractButtonArrows", at = @At("TAIL"))
	private void fairtrade$drawStock(GuiGraphicsExtractor graphics, MerchantOffer offer, int xo, int decorHeight, CallbackInfo ci) {
		TradeStock.draw(graphics, offer, xo, decorHeight);
	}
}
