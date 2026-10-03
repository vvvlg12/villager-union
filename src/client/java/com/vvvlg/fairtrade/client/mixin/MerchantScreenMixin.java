package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.TradeStock;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.world.item.trading.MerchantOffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the status badge and the stock left of each offer over the trading screen, the same way on every mod loader. */
@Mixin(MerchantScreen.class)
abstract class MerchantScreenMixin {
	@Inject(method = "extractContents", at = @At("TAIL"))
	private void fairtrade$drawBadge(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		TradeStatusBadge.draw((MerchantScreen) (Object) this, graphics);
	}

	// Each offer row draws its arrow here: how many more times it can be traded goes under it.
	@Inject(method = "extractButtonArrows", at = @At("TAIL"))
	private void fairtrade$drawStock(GuiGraphicsExtractor graphics, MerchantOffer offer, int xo, int decorHeight, CallbackInfo ci) {
		TradeStock.draw(graphics, offer, xo, decorHeight);
	}
}
