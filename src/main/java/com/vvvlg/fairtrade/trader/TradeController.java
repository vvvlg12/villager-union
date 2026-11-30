package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.ExperienceMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.market.Demand;
import com.vvvlg.fairtrade.market.MarketTrade;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.PriceBreakdownPayload;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.tips.Tips;
import com.vvvlg.fairtrade.trust.Outcasts;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionTablet;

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
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/** Entry points called from the trading mixins; keeps the mixins themselves trivial. */
public final class TradeController {
	/** Not saved: how the price of each offer of the open trade came about, for the tooltip on the trading screen. */
	private static final Attachment<List<PriceFloor.Breakdown>> PRICES = Platform.INSTANCE.attachment(FairTrade.id("prices"), null);

	private TradeController() {
	}

	/** Loads the class, which registers the attachment types. */
	public static void init() {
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

		if (Laws.dayOff(villager, level)) {
			villager.setUnhappyCounter(40);
			villager.makeSound(SoundEvents.VILLAGER_NO);
			player.sendOverlayMessage(ServerText.tr("fairtrade.calendar.day_off_refusal", villager.getDisplayName()).withStyle(ChatFormatting.BLUE));
			return true;
		}

		if (Orders.busy(villager, player) || Union.refuses(villager, level, player) || Outcasts.refuses(villager, level, player)) {
			return true;
		}

		// A cartographer of level 2 sells the union tablet, before the prices are worked out.
		UnionTablet.offer(villager);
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

		TradeSession session = wellbeingSession(villager, level, player, assessment, config);
		merchant.fairtrade$setSession(session);
		// What a special order would cost at this trade's prices: the trading screen's button.
		Orders.quote(villager, level, player, assessment.atShop() ? assessment.shopTier() : 0, session.multiplier(), floor(villager, level, session, config));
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
			// How the villager was found when this trade opened decides whether it warms to the player.
			TradeSession open = ((FairTradeMerchant) trader).fairtrade$getSession();
			Affinity.onTrade(villager, level, player, open != null ? open.assessment() : null);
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

		if (player != null && session.assessment().atShop()) {
			FairTradeAdvancements.shopTier(player, session.assessment().shopTier());
		}

		if (session.market() != null && trader instanceof Villager villager && villager.level() instanceof ServerLevel level) {
			Markets.sold(villager, level, player, session, session.market(), offer);
			Demand.bought(villager, level, player, session, session.market(), offer);
		}
	}

	/** Called at the end of Villager#startTrading, once the trading screen is open. */
	public static void afterTradeOpened(AbstractVillager trader, ServerPlayer player) {
		if (trader instanceof Villager villager) {
			Crafting.onTradeOpened(villager, player);
			if (player.containerMenu instanceof MerchantMenu menu) {
				sendPrices(villager, player, menu.containerId);
				Orders.sendQuote(villager, player, menu.containerId);
			}
		}

		TradeSession session = ((FairTradeMerchant) trader).fairtrade$getSession();
		if (session == null || !ConfigManager.get().features.statusBadge) {
			return;
		}

		if (player.containerMenu instanceof MerchantMenu menu && Platform.INSTANCE.canSend(player, TraderStatusPayload.TYPE)) {
			int rivals = trader instanceof Villager villager && villager.level() instanceof ServerLevel level && session.assessment().atShop()
				? Competition.rivals(villager, level, ConfigManager.get()) : 0;
			// The discount this player's bond with the villager brings: a part of the price shown, named so the player sees why.
			int bond = trader instanceof Villager villager && villager.level() instanceof ServerLevel level
				? Affinity.discountTenths(villager, level, player, session.assessment()) : 0;
			Platform.INSTANCE.send(player, TraderStatusPayload.of(menu.containerId, session, calendarFlags(trader), rivals, bond));
		}
	}

	/**
	 * Called from Villager#updateSpecialPrices after vanilla's reputation and hero discounts, each time
	 * vanilla recomputes prices during an open trade: the mod's change on top of vanilla's, then the floor (see
	 * {@link PriceFloor}). How each price came about goes to the player's tooltip.
	 */
	public static void applySession(Villager villager, Player player) {
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		if (session == null || !(villager.level() instanceof ServerLevel level)) {
			return;
		}

		FairTradeConfig config = ConfigManager.get();
		double floor = floor(villager, level, session, config);
		VanillaDiscounts discounts = VanillaDiscounts.of(villager, player);
		MerchantOffers offers = villager.getOffers();
		List<PriceFloor.Breakdown> prices = new ArrayList<>(offers.size());
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			int base = offer.getBaseCostA().getCount();
			// The order's price is worked out already, discounts, floor and all: vanilla's hero discount (which no price
			// multiplier stops) doesn't come off it a second time.
			if (Orders.isOrderOffer(offer)) {
				offer.resetSpecialPriceDiff();
				prices.add(PriceFloor.breakdown(base, 0, 0, offer.getPriceMultiplier(), -1, 0, 0.0));
				continue;
			}

			int markup = PriceMath.delta(base, offerMultiplier(session, i, config.pricing));
			PriceFloor.Breakdown price = PriceFloor.breakdown(base, offer.getSpecialPriceDiff(), discounts.cured(), offer.getPriceMultiplier(),
				discounts.heroAmplifier(), markup, floor);
			int change = price.markup() + price.raised();
			if (change != 0) {
				offer.addToSpecialPriceDiff(change);
			}

			prices.add(price);
		}

		PRICES.set(villager, List.copyOf(prices));
		// During a trade (a restock, new gossip): the open screen's tooltips follow.
		if (player instanceof ServerPlayer serverPlayer && serverPlayer.containerMenu instanceof MerchantMenu menu && villager.getTradingPlayer() == player) {
			sendPrices(villager, serverPlayer, menu.containerId);
		}
	}

	/**
	 * The price floor for the villager's trade: the higher one if it is kept locked up or in a boat, or overworked
	 * (tired or exhausted, or under a longer working day than fair_work_hours).
	 */
	public static double floor(Villager villager, ServerLevel level, TradeSession session, FairTradeConfig config) {
		boolean mistreated = session.assessment().penalties().contains(TraderState.CONFINED) || session.assessment().penalties().contains(TraderState.IN_VEHICLE)
			|| session.fatigue() == FatigueMath.Level.TIRED || session.fatigue() == FatigueMath.Level.EXHAUSTED || Union.overworked(villager, level, config);
		return PriceFloor.floor(mistreated, config.pricing.priceFloor, config.pricing.priceFloorMistreated);
	}

	private static void sendPrices(Villager villager, ServerPlayer player, int containerId) {
		List<PriceFloor.Breakdown> prices = PRICES.get(villager);
		if (prices != null && ConfigManager.get().features.statusBadge && Platform.INSTANCE.canSend(player, PriceBreakdownPayload.TYPE)) {
			Platform.INSTANCE.send(player, PriceBreakdownPayload.of(containerId, prices));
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
				PRICES.remove(villager);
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

	/**
	 * Price change from how the villager feels and works: fatigue and boredom make it dearer, a content villager a
	 * little cheaper; a night shift dearer, the market a little cheaper (see {@link #calendarMultiplier}).
	 */
	public static double wellbeingMultiplier(Villager villager, ServerLevel level, FairTradeConfig.Laws laws) {
		return fatigueMultiplier(villager, level, laws) * Leisure.priceMultiplier(villager) * calendarMultiplier(villager, level);
	}

	/** What the calendar adds to this trader's prices now, as {@link TraderStatusPayload#calendar} bits. */
	private static int calendarFlags(AbstractVillager trader) {
		if (!(trader instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)) {
			return 0;
		}

		return (Laws.atMarket(villager, level) ? TraderStatusPayload.MARKET : 0) | (Laws.nightShift(villager, level) ? TraderStatusPayload.NIGHT_SHIFT : 0);
	}

	/** Price change from the village calendar: market_price at the market, night_shift_price on a night shift. */
	public static double calendarMultiplier(Villager villager, ServerLevel level) {
		FairTradeConfig.Calendar calendar = ConfigManager.get().calendar;
		double multiplier = Laws.atMarket(villager, level) ? calendar.marketPrice : 1.0;
		return Laws.nightShift(villager, level) ? multiplier * calendar.nightShiftPrice : multiplier;
	}

	/** Price change from the rival shops of the trade at the villager's bell (see {@link Competition}); only at its shop. */
	public static double competitionMultiplier(Villager villager, ServerLevel level, TraderAssessment assessment, FairTradeConfig config) {
		return assessment.atShop() ? Competition.multiplier(Competition.rivals(villager, level, config), config) : 1.0;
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
		double multiplier = totalMultiplier(assessment.multiplier(), wellbeingMultiplier(villager, level, laws) * competitionMultiplier(villager, level, assessment, config)
				// Taken back after a penance: dear, and no friend's or tip's discount, for the scar's days.
				* (Outcasts.scarred(villager, level, player.getUUID()) ? Outcasts.priceMultiplier(villager, level, player)
					: Tips.priceMultiplier(villager, player, level, config) * Affinity.priceMultiplier(villager, level, player, assessment)),
			config.pricing) / assessment.multiplier();
		// Whatever an earlier trade left mixed up goes back first.
		Laws.restoreConfused(villager);
		List<TradeSession.Confusion> confused = new ArrayList<>();
		// On a break from a special order it sells only its first level's offers: the rest show as sold out.
		int onSale = Orders.offersOnSale(villager);
		MerchantOffers offers = villager.getOffers();
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			if (!offer.isOutOfStock() && (i >= onSale || fatigue == FatigueMath.Level.EXHAUSTED && villager.getRandom().nextDouble() < laws.confusedOfferChance)) {
				confused.add(new TradeSession.Confusion(i, offer.getUses()));
				offer.setToOutOfStock();
			}
		}

		// The village warehouse prices what the villager buys, and what it is full of shows as sold out.
		MarketTrade market = Markets.open(villager, level);

		if (config.messages.tradeFeedback) {
			// One line over the hotbar: fatigue if any, it matters more, then a full warehouse; the ledger tells the rest.
			Component message = null;
			Component full = market != null ? Markets.fullMessage(villager, level, market) : null;
			if (onSale < offers.size()) {
				Speech.sayTo(player, Speech.line(villager, Speech.pick(SpeechLines.ON_BREAK, villager.getRandom())).overlay().tone(ChatFormatting.GOLD));
			} else if (fatigue == FatigueMath.Level.TIRED || fatigue == FatigueMath.Level.EXHAUSTED) {
				message = ServerText.tr("fairtrade.laws.trade_" + fatigue.key(), villager.getDisplayName(), PriceMath.percentText(multiplier));
			} else if (full != null) {
				message = full;
			} else if (mood != LeisureMath.Mood.FINE) {
				message = ServerText.tr("fairtrade.leisure.trade_" + mood.key(), villager.getDisplayName(), Leisure.days(villager), PriceMath.percentText(multiplier));
			} else if (Tips.priceMultiplier(villager, player, level, config) < 1.0) {
				player.sendOverlayMessage(ServerText.tr("fairtrade.tips.remembered", villager.getDisplayName(), config.tips.discountPercent)
					.withStyle(ChatFormatting.GREEN));
			} else if (!Platform.INSTANCE.canSend(player, TraderStatusPayload.TYPE)) {
				// A client without the mod has no status line over the trade to name the bond's discount.
				int bond = Affinity.discountTenths(villager, level, player, assessment);
				if (bond > 0) {
					player.sendOverlayMessage(ServerText.tr("fairtrade.affinity.price", villager.getDisplayName(), AffinityMath.discountText(bond))
						.withStyle(ChatFormatting.GREEN));
				}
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
