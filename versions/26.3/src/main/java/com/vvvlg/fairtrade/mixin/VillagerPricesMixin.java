package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.trader.TradeController;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The trader-state price change on top of vanilla's special prices, 26.3 version. Vanilla starts
 * updateSpecialPrices from the real prices and calls it again whenever they may change during a trade (a
 * restock, new gossip), so the change is added each time.
 */
@Mixin(Villager.class)
public abstract class VillagerPricesMixin {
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
		TradeController.applySession((Villager) (Object) this, player);
	}
}
