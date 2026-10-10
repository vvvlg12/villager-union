package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.ExperienceMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.market.MarketTrade;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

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
		long started = ModProfiler.start();
		try {
			return startVillagerTrade(villager, player);
		} finally {
			ModProfiler.stop(ModProfiler.Section.TRADE_START, started);
		}
	}

	private static boolean startVillagerTrade(Villager villager, ServerPlayer player) {
		FairTradeMerchant merchant = (FairTradeMerchant) villager;
		merchant.fairtrade$setSession(null);
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !(villager.level() instanceof ServerLevel level)) {
			return false;
		}

		if (Laws.level(villager) == FatigueMath.Level.COLLAPSED) {
			villager.setUnhappyCounter(40);
			villager.makeSound(SoundEvents.VILLAGER_NO);
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.too_tired", villager.getDisplayName()).withStyle(ChatFormatting.RED));
			return true;
		}

		if (Orders.busy(villager, player) || Union.refuses(villager, level, player)) {
			return true;
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, false);
		TraderAssessment assessment = StateResolver.resolve(inspection.facts(), config.pricingSettings());
		FairTrade.debug("{} trades with {}: {} -> {}", player.getScoreboardName(), villager, inspection.facts(), assessment);
		Union.onTradeStart(villager, level, player, assessment);
		TradeFeedback.onTradeStart(villager, player, assessment);
		if (assessment.primary() == TraderState.IN_VEHICLE) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.EXPLOITER);
		}

		if (assessment.refused()) {
			return true;
		}

		// Before the session: its prices go over every offer, the order's too.
		Orders.offer(villager, level, assessment.atShop() ? assessment.shopTier() : 0);
		merchant.fairtrade$setSession(wellbeingSession(villager, level, player, assessment, config));
		return false;
	}

	/**
	 * Called after each completed trade (AbstractVillager#notifyTrade) with the offer that was used, while the trading
	 * player is still set.
	 */
	public static void onTradeCompleted(AbstractVillager trader, MerchantOffer offer) {
		ServerPlayer player = trader.getTradingPlayer() instanceof ServerPlayer serverPlayer ? serverPlayer : null;
		if (trader instanceof Villager villager && villager.level() instanceof ServerLevel level && player != null) {
			Union.onTradeCompleted(villager, level, player);
		}

		if (trader instanceof Villager villager && Orders.onTrade(villager, player, offer)) {
			return;
		}

		if (trader instanceof Villager villager && villager.level() instanceof ServerLevel level) {
			Crafting.onTrade(villager, level, player, offer);
		}

		TradeSession session = ((FairTradeMerchant) trader).fairtrade$getSession();
		if (session == null) {
			return;
		}

		if (player != null && session.assessment().atShop() && session.assessment().shopTier() >= 3) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.HONEST_BUSINESS);
		}

		if (session.market() != null && trader instanceof Villager villager && villager.level() instanceof ServerLevel level) {
			Markets.sold(villager, level, player, session, session.market(), offer);
		}
	}

	/** Called at the end of Villager#startTrading, once the trading screen is open. */
	public static void afterTradeOpened(AbstractVillager trader, ServerPlayer player) {
		if (trader instanceof Villager villager) {
			Crafting.onTradeOpened(villager, player);
		}

		TradeSession session = ((FairTradeMerchant) trader).fairtrade$getSession();
		if (session == null || !ConfigManager.get().features.statusBadge) {
			return;
		}

		if (player.containerMenu instanceof MerchantMenu menu && Platform.INSTANCE.canSend(player, TraderStatusPayload.TYPE)) {
			Platform.INSTANCE.send(player, TraderStatusPayload.of(menu.containerId, session));
		}
	}

	/**
	 * Called from Villager#updateSpecialPrices after vanilla's reputation and hero discounts, each time
	 * vanilla recomputes prices during an open trade.
	 */
	public static void applySession(Villager villager) {
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		if (session != null) {
			FairTradeConfig.Pricing pricing = ConfigManager.get().pricing;
			PriceApplier.apply(villager.getOffers(), index -> offerMultiplier(session, index, pricing));
		}
	}

	/**
	 * The price multiplier of one offer: the session's, times the village market's for goods the villager buys, kept
	 * within min_multiplier and max_multiplier.
	 */
	public static double offerMultiplier(TradeSession session, int index, FairTradeConfig.Pricing pricing) {
		if (session.market() == null) {
			return session.multiplier();
		}

		return totalMultiplier(session.multiplier(), session.market().price(index), pricing);
	}

	/**
	 * A villager is in a trade with offers shown as sold out for now (mixed up by an exhausted villager, or ones the
	 * village warehouse is full of): a restock now would open them up.
	 */
	public static boolean hasMixedUpOffers(Villager villager) {
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		return session != null && (!session.confused().isEmpty() || session.market() != null && !session.market().blocked().isEmpty());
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
		// Wandering traders have no special prices of their own: whatever is there was left by a trade that never
		// ended properly (a crash after an autosave) and would otherwise add up.
		PriceApplier.reset(trader.getOffers());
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
		double total = totalMultiplier(assessment.multiplier(), 1.0, config.pricing);
		merchant.fairtrade$setSession(new TradeSession(assessment, 1.0, total / assessment.multiplier(), FatigueMath.Level.RESTED, LeisureMath.Mood.FINE, List.of(), null));
		PriceApplier.apply(trader.getOffers(), index -> total);
		return false;
	}

	/** Called when a merchant's trading player is cleared, whatever the reason. */
	public static void onTradeEnd(AbstractVillager trader) {
		FairTradeMerchant merchant = (FairTradeMerchant) trader;
		TradeSession session = merchant.fairtrade$getSession();
		if (session == null) {
			return;
		}

		merchant.fairtrade$setSession(null);
		if (!trader.level().isClientSide()) {
			if (trader instanceof Villager villager) {
				Laws.restoreConfused(villager);
			}

			PriceApplier.reset(trader.getOffers());
		}
	}

	/**
	 * The final price multiplier: state and shop tier times how the villager feels, kept within min_multiplier and
	 * max_multiplier.
	 */
	public static double totalMultiplier(double stateMultiplier, double wellbeingMultiplier, FairTradeConfig.Pricing pricing) {
		return Math.clamp(stateMultiplier * wellbeingMultiplier, pricing.minMultiplier, pricing.maxMultiplier);
	}

	/** Price change from how the villager feels: fatigue and boredom make it dearer, a content villager a little cheaper. */
	public static double wellbeingMultiplier(Villager villager, ServerLevel level, FairTradeConfig.Laws laws) {
		return fatigueMultiplier(villager, level, laws) * Leisure.priceMultiplier(villager);
	}

	/** Price change from the village laws: fatigue makes it dearer, a content villager a little cheaper. */
	public static double fatigueMultiplier(Villager villager, ServerLevel level, FairTradeConfig.Laws laws) {
		return switch (Laws.level(villager)) {
			case TIRED -> laws.tiredPrice;
			case EXHAUSTED -> laws.exhaustedPrice;
			default -> Laws.isContent(villager, level) ? laws.contentPrice : 1.0;
		};
	}

	/**
	 * Adds how the villager feels to the trade: fatigue raises prices and mixes up offers, boredom raises prices, a
	 * content villager gives a discount.
	 */
	private static TradeSession wellbeingSession(Villager villager, ServerLevel level, ServerPlayer player, TraderAssessment assessment, FairTradeConfig config) {
		double xpMultiplier = experienceMultiplier(assessment, config);
		FatigueMath.Level fatigue = Laws.level(villager);
		LeisureMath.Mood mood = Leisure.mood(villager);
		FairTradeConfig.Laws laws = config.laws;
		// This part of the change, cut back if the total would leave the configured bounds.
		double multiplier = totalMultiplier(assessment.multiplier(), wellbeingMultiplier(villager, level, laws), config.pricing) / assessment.multiplier();
		// Whatever an earlier trade left mixed up goes back first.
		Laws.restoreConfused(villager);
		List<TradeSession.Confusion> confused = new ArrayList<>();
		if (fatigue == FatigueMath.Level.EXHAUSTED) {
			MerchantOffers offers = villager.getOffers();
			for (int i = 0; i < offers.size(); i++) {
				MerchantOffer offer = offers.get(i);
				if (!offer.isOutOfStock() && villager.getRandom().nextDouble() < laws.confusedOfferChance) {
					confused.add(new TradeSession.Confusion(i, offer.getUses()));
					offer.setToOutOfStock();
				}
			}
		}

		// The village warehouse prices what the villager buys, and what it is full of shows as sold out.
		MarketTrade market = Markets.open(villager, level);

		if (config.messages.tradeFeedback) {
			// One line over the hotbar: fatigue if any, it matters more, then a full warehouse; the ledger tells the rest.
			Component message = null;
			Component full = market != null ? Markets.fullMessage(villager, level, market) : null;
			if (fatigue == FatigueMath.Level.TIRED || fatigue == FatigueMath.Level.EXHAUSTED) {
				message = ServerText.tr("fairtrade.laws.trade_" + fatigue.key(), villager.getDisplayName(), PriceMath.percentText(multiplier));
			} else if (full != null) {
				message = full;
			} else if (mood != LeisureMath.Mood.FINE) {
				message = ServerText.tr("fairtrade.leisure.trade_" + mood.key(), villager.getDisplayName(), Leisure.days(villager), PriceMath.percentText(multiplier));
			}

			if (message != null) {
				player.sendOverlayMessage(message.copy().withStyle(ChatFormatting.GOLD));
			}
		}

		// Saved, so they are put back even if the trade never ends properly.
		List<TradeSession.Confusion> hidden = new ArrayList<>(confused);
		if (market != null) {
			hidden.addAll(market.blocked());
		}

		if (!hidden.isEmpty()) {
			Laws.CONFUSED_OFFERS.set(villager, List.copyOf(hidden));
		}

		return new TradeSession(assessment, xpMultiplier, multiplier, fatigue, mood, List.copyOf(confused), market);
	}

	/** The shop's experience bonus only applies while the villager actually works at it. */
	public static double experienceMultiplier(TraderAssessment assessment, FairTradeConfig config) {
		return assessment.atShop() ? config.experience.forTier(assessment.shopTier()) : 1.0;
	}
}
