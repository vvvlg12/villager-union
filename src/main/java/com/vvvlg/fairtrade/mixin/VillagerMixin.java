package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.ScheduleOverride;
import com.vvvlg.fairtrade.trader.TradeController;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.Brain;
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

	// The trading screen is open by now, so the status can be tied to its container id.
	@Inject(method = "startTrading", at = @At("TAIL"))
	private void fairtrade$sendStatus(Player player, CallbackInfo ci) {
		if (player instanceof ServerPlayer serverPlayer) {
			TradeController.afterTradeOpened((Villager) (Object) this, serverPlayer);
		}
	}

	// The price change itself goes in with updateSpecialPrices, which differs between versions: VillagerPricesMixin.

	// Every brain the villager gets (also after refreshBrain) asks the laws before its schedule; set before the
	// first schedule update at the end of this method.
	@Inject(method = "registerBrainGoals", at = @At("HEAD"))
	private void fairtrade$hookLaws(Brain<Villager> brain, CallbackInfo ci) {
		Villager villager = (Villager) (Object) this;
		((ScheduleOverride) brain).fairtrade$setScheduleOverride(() -> Laws.scheduledOverride(villager));
	}

	@Inject(method = "customServerAiStep", at = @At("TAIL"))
	private void fairtrade$tickFatigue(ServerLevel level, CallbackInfo ci) {
		Laws.tick((Villager) (Object) this, level);
	}

	// rewardTradeXp: villagerXp += offer.getXp() -- the only getXp() call in the method.
	@ModifyExpressionValue(
		method = "rewardTradeXp",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/trading/MerchantOffer;getXp()I")
	)
	private int fairtrade$scaleTradeXp(int xp) {
		return TradeController.scaleTradeXp((Villager) (Object) this, xp);
	}

	// An exhausted villager at its workstation would restock mid-trade and so undo its mixed-up offers: it
	// restocks once the trade is over instead. Only the answer changes; the method's own bookkeeping still runs.
	@ModifyReturnValue(method = "shouldRestock", at = @At("RETURN"))
	private boolean fairtrade$noRestockWhileMixedUp(boolean original) {
		return original && !TradeController.hasMixedUpOffers((Villager) (Object) this);
	}
}
