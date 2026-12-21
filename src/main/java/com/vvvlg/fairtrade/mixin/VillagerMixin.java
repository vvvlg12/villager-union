package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.calendar.VillageDays;
import com.vvvlg.fairtrade.holiday.HolidayFair;
import com.vvvlg.fairtrade.holiday.HolidayGarlands;
import com.vvvlg.fairtrade.holiday.VillageFir;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.Restocks;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.BellLocks;
import com.vvvlg.fairtrade.laws.BellLink;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.ScheduleOverride;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.repair.Repairs;
import com.vvvlg.fairtrade.trust.Greetings;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerMixin {
	@Shadow
	private int numberOfRestocksToday;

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
		BellLink.tick((Villager) (Object) this, level);
		Villages.tick((Villager) (Object) this, level);
		Ranks.tick((Villager) (Object) this, level);
		Leisure.tick((Villager) (Object) this, level);
		long started = ModProfiler.start();
		Crafting.tick((Villager) (Object) this, level);
		Orders.tick((Villager) (Object) this, level);
		Repairs.tick((Villager) (Object) this, level);
		ModProfiler.stop(ModProfiler.Section.CRAFTING, started);
		started = ModProfiler.start();
		Union.tick((Villager) (Object) this, level);
		VillageDays.tick((Villager) (Object) this, level);
		Holidays.tick((Villager) (Object) this, level);
		HolidayFair.tick((Villager) (Object) this, level);
		HolidayGarlands.tick((Villager) (Object) this, level);
		VillageFir.tick((Villager) (Object) this, level);
		VillageTrust.tick((Villager) (Object) this, level);
		Elders.tick((Villager) (Object) this, level);
		Greetings.tick((Villager) (Object) this, level);
		BellLocks.tick((Villager) (Object) this, level);
		ModProfiler.stop(ModProfiler.Section.UNION, started);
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
	// On schedule (Restocks), the day's count is the mod's, not vanilla's: twice a calendar day at most, the second
	// half a working day after the first; once for a gloomy villager.
	@ModifyReturnValue(method = "shouldRestock", at = @At("RETURN"))
	private boolean fairtrade$noRestockWhileMixedUp(boolean original) {
		Villager villager = (Villager) (Object) this;
		boolean allowed = Restocks.onSchedule() ? Restocks.needsRestock(villager) : original;
		return allowed && !TradeController.hasMixedUpOffers(villager) && Restocks.mayRestock(villager, this.numberOfRestocksToday);
	}

	// catchUpDemand: at the start of a day, offers of a villager that restocked less than twice are refilled for
	// free. Not a gloomy villager's: that would give back the restock it goes without. Nor an offer being made (see
	// below). Demand still catches up.
	@WrapOperation(
		method = "catchUpDemand",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/trading/MerchantOffer;resetUses()V")
	)
	private void fairtrade$noFreeRestockWhenGloomy(MerchantOffer offer, Operation<Void> original) {
		Villager villager = (Villager) (Object) this;
		if (Leisure.catchesUp(villager) && !Crafting.beingMade(villager, offer) && !Orders.isOrderOffer(offer) && Restocks.catchesUp(villager)) {
			original.call(offer);
			Crafting.restocked(villager, offer);
		}
	}

	// A fisherman who has just become a master sells a singing fish too (FishTrade).
	@Inject(method = "updateTrades", at = @At("TAIL"))
	private void fairtrade$singingFish(ServerLevel level, CallbackInfo ci) {
		com.vvvlg.fairtrade.fish.FishTrade.add((Villager) (Object) this);
	}

	// Counted for the restock schedule: two a day, half a working day apart (Restocks).
	@Inject(method = "restock", at = @At("TAIL"))
	private void fairtrade$countRestock(CallbackInfo ci) {
		Restocks.restocked((Villager) (Object) this);
	}

	// What a villager is making comes back when it is made, not with a restock (Crafting): restock() refills the
	// other offers only, and an offer being made doesn't make the villager want to restock.
	@WrapOperation(
		method = "restock",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/trading/MerchantOffer;resetUses()V")
	)
	private void fairtrade$keepWhatIsBeingMade(MerchantOffer offer, Operation<Void> original) {
		Villager villager = (Villager) (Object) this;
		if (!Crafting.beingMade(villager, offer) && !Orders.isOrderOffer(offer) && !Crafting.madeNotRestocked(villager, offer)) {
			original.call(offer);
			// Restocked goods are as they should be, whatever the villager last made of them.
			Crafting.restocked(villager, offer);
		}
	}

	@WrapOperation(
		method = "needsToRestock",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/trading/MerchantOffer;needsRestock()Z")
	)
	private boolean fairtrade$noRestockForWhatIsBeingMade(MerchantOffer offer, Operation<Boolean> original) {
		Villager villager = (Villager) (Object) this;
		return original.call(offer) && !Crafting.beingMade(villager, offer) && !Orders.isOrderOffer(offer) && !Crafting.madeNotRestocked(villager, offer);
	}
}
