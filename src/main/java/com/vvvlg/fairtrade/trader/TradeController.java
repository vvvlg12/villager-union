package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.ExperienceMath;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.network.TraderStatusPayload;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.inventory.MerchantMenu;

/** Entry points called from the trading mixins; keeps the mixins themselves trivial. */
public final class TradeController {
	private TradeController() {
	}

	/**
	 * Called at the head of Villager#startTrading, before vanilla computes special prices.
	 *
	 * @return true if the villager refuses and the trade must not open
	 */
	public static boolean onVillagerTradeStart(Villager villager, ServerPlayer player) {
		FairTradeMerchant merchant = (FairTradeMerchant) villager;
		merchant.fairtrade$setSession(null);
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !(villager.level() instanceof ServerLevel level)) {
			return false;
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, false);
		TraderAssessment assessment = StateResolver.resolve(inspection.facts(), config.pricingSettings());
		FairTrade.debug("{} trades with {}: {} -> {}", player.getScoreboardName(), villager, inspection.facts(), assessment);
		TradeFeedback.onTradeStart(villager, player, assessment);
		if (assessment.primary() == TraderState.IN_VEHICLE) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.EXPLOITER);
		}

		if (assessment.refused()) {
			return true;
		}

		merchant.fairtrade$setSession(new TradeSession(assessment, experienceMultiplier(assessment, config)));
		return false;
	}

	/** Called after each completed trade (AbstractVillager#notifyTrade), while the trading player is still set. */
	public static void onTradeCompleted(AbstractVillager trader) {
		TradeSession session = ((FairTradeMerchant) trader).fairtrade$getSession();
		if (session != null && trader.getTradingPlayer() instanceof ServerPlayer player
			&& session.assessment().atShop() && session.assessment().shopTier() >= 3) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.HONEST_BUSINESS);
		}
	}

	/** Called at the end of Villager#startTrading, once the trading screen is open. */
	public static void afterTradeOpened(AbstractVillager trader, ServerPlayer player) {
		TradeSession session = ((FairTradeMerchant) trader).fairtrade$getSession();
		if (session == null || !ConfigManager.get().features.statusBadge) {
			return;
		}

		if (player.containerMenu instanceof MerchantMenu menu && ServerPlayNetworking.canSend(player, TraderStatusPayload.TYPE)) {
			ServerPlayNetworking.send(player, TraderStatusPayload.of(menu.containerId, session));
		}
	}

	/**
	 * Called from Villager#updateSpecialPrices after vanilla's reputation and hero discounts, each time
	 * vanilla recomputes prices during an open trade.
	 */
	public static void applySession(Villager villager) {
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		if (session != null) {
			PriceApplier.apply(villager.getOffers(), session.multiplier());
		}
	}

	/** Called from Villager#rewardTradeXp with the experience vanilla is about to add. */
	public static int scaleTradeXp(Villager villager, int xp) {
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		if (session == null || session.xpMultiplier() == 1.0) {
			return xp;
		}

		return ExperienceMath.scale(xp, session.xpMultiplier(), villager.getRandom().nextDouble());
	}

	/**
	 * Called from WanderingTrader#mobInteract right before it starts trading. Wandering traders don't
	 * have special prices in vanilla, so the change is applied once here.
	 *
	 * @return true if the trader refuses and the trade must not open
	 */
	public static boolean onWandererTradeStart(WanderingTrader trader, ServerPlayer player) {
		FairTradeMerchant merchant = (FairTradeMerchant) trader;
		merchant.fairtrade$setSession(null);
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.pricing.affectWanderingTrader) {
			return false;
		}

		TraderFacts facts = TraderInspector.inspectWanderer(trader, config);
		TraderAssessment assessment = StateResolver.resolve(facts, config.pricingSettings());
		FairTrade.debug("{} trades with {}: {} -> {}", player.getScoreboardName(), trader, facts, assessment);
		TradeFeedback.onTradeStart(trader, player, assessment);
		if (assessment.refused()) {
			return true;
		}

		// Wandering traders don't gain experience, so there is nothing to boost.
		merchant.fairtrade$setSession(new TradeSession(assessment, 1.0));
		PriceApplier.apply(trader.getOffers(), assessment.multiplier());
		return false;
	}

	/** Called when a merchant's trading player is cleared, whatever the reason. */
	public static void onTradeEnd(AbstractVillager trader) {
		FairTradeMerchant merchant = (FairTradeMerchant) trader;
		if (merchant.fairtrade$getSession() == null) {
			return;
		}

		merchant.fairtrade$setSession(null);
		if (!trader.level().isClientSide()) {
			PriceApplier.reset(trader.getOffers());
		}
	}

	/** The shop's experience bonus only applies while the villager actually works at it. */
	public static double experienceMultiplier(TraderAssessment assessment, FairTradeConfig config) {
		return assessment.atShop() ? config.experience.forTier(assessment.shopTier()) : 1.0;
	}
}
