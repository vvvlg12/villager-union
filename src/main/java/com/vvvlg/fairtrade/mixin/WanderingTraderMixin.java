package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.trader.TradeController;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WanderingTrader.class)
public abstract class WanderingTraderMixin {
	// Only active with pricing.affect_wandering_trader; the controller returns false immediately otherwise.
	@Inject(
		method = "mobInteract",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/npc/wanderingtrader/WanderingTrader;setTradingPlayer(Lnet/minecraft/world/entity/player/Player;)V"
		),
		cancellable = true
	)
	private void fairtrade$assessWanderer(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (player instanceof ServerPlayer serverPlayer && TradeController.onWandererTradeStart((WanderingTrader) (Object) this, serverPlayer)) {
			cir.setReturnValue(InteractionResult.SUCCESS_SERVER);
		}
	}

	@Inject(
		method = "mobInteract",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/npc/wanderingtrader/WanderingTrader;openTradingScreen(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/network/chat/Component;I)V",
			shift = At.Shift.AFTER
		)
	)
	private void fairtrade$sendStatus(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
		if (player instanceof ServerPlayer serverPlayer) {
			TradeController.afterTradeOpened((WanderingTrader) (Object) this, serverPlayer);
		}
	}
}
