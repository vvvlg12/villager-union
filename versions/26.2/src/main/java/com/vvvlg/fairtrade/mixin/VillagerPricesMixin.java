package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.trader.TradeController;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The trader-state price change on top of vanilla's special prices, 26.2 version. Here updateSpecialPrices only
 * runs when a trade starts, adds to whatever special prices the offers already have, and they are cleared when
 * trading stops. Special prices are saved with the villager, so a world saved mid-trade (autosave, then a
 * crash) would stack the next trade's changes on the old ones: start from the real prices, as 26.3 does.
 */
@Mixin(Villager.class)
public abstract class VillagerPricesMixin {
	@Shadow
	private void resetSpecialPrices() {
	}

	@Inject(method = "updateSpecialPrices", at = @At("HEAD"))
	private void fairtrade$startFromRealPrices(Player player, CallbackInfo ci) {
		this.resetSpecialPrices();
	}

	// After the reputation and hero discounts.
	@Inject(method = "updateSpecialPrices", at = @At("TAIL"))
	private void fairtrade$applyTraderState(Player player, CallbackInfo ci) {
		TradeController.applySession((Villager) (Object) this, player);
	}
}
