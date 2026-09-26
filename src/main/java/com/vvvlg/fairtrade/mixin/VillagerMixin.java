package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.trader.TradeController;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerMixin {
	// startTrading: updateSpecialPrices -> setTradingPlayer -> openTradingScreen. Decide the state first.
	@Inject(method = "startTrading", at = @At("HEAD"), cancellable = true)
	private void fairtrade$assessTrader(Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer serverPlayer && TradeController.onVillagerTradeStart((Villager) (Object) this, serverPlayer)) {
			ci.cancel();
		}
	}

	// The only getTradingPlayer() call in updateSpecialPrices sits after the reputation / hero discount loop
	// and before the offers are sent to the client.
	@Inject(
		method = "updateSpecialPrices",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/npc/villager/Villager;getTradingPlayer()Lnet/minecraft/world/entity/player/Player;"
		)
	)
	private void fairtrade$applyTraderState(Player player, CallbackInfo ci) {
		TradeController.applySession((Villager) (Object) this);
	}
}
