package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TradeSession;

import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractVillager.class)
public abstract class AbstractVillagerMixin implements FairTradeMerchant {
	@Unique
	private @Nullable TradeSession fairtrade$session;

	@Override
	public @Nullable TradeSession fairtrade$getSession() {
		return this.fairtrade$session;
	}

	@Override
	public void fairtrade$setSession(@Nullable TradeSession session) {
		this.fairtrade$session = session;
	}

	// Called on the server for each completed trade, while the trading player is still set.
	@Inject(method = "notifyTrade", at = @At("TAIL"))
	private void fairtrade$tradeCompleted(MerchantOffer offer, CallbackInfo ci) {
		TradeController.onTradeCompleted((AbstractVillager) (Object) this, offer);
	}

	// Every way a trade ends (menu closed, too far, teleport, death) clears the trading player.
	// Villager overrides this method but calls super first, so this covers villagers and wandering traders.
	@Inject(method = "setTradingPlayer", at = @At("TAIL"))
	private void fairtrade$endSession(@Nullable Player player, CallbackInfo ci) {
		if (player == null) {
			TradeController.onTradeEnd((AbstractVillager) (Object) this);
		}
	}
}
