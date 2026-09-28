package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.TradeStatusBadge;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the status badge over the trading screen, the same way on every mod loader. */
@Mixin(MerchantScreen.class)
abstract class MerchantScreenMixin {
	@Inject(method = "extractContents", at = @At("TAIL"))
	private void fairtrade$drawBadge(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a, CallbackInfo ci) {
		TradeStatusBadge.draw((MerchantScreen) (Object) this, graphics);
	}
}
