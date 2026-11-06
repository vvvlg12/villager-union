package com.vvvlg.fairtrade.market;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.DemandMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TradeSession;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import org.jspecify.annotations.Nullable;

/**
 * Village demand: what players buy from the villagers of a village, item by item, kept on its bell. Buying a lot of one
 * item makes it dearer at all the village's traders for a few days (see {@link DemandMath}).
 */
public final class Demand {
	private static final Attachment<Map<Identifier, DemandMath.Demand>> DEMAND = Platform.INSTANCE.attachment(FairTrade.id("village_demand"),
		Codec.unboundedMap(Identifier.CODEC, DemandMath.Demand.CODEC));

	private Demand() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.demand.enabled;
	}

	/** The villager sells something with this offer: the player gives emeralds and gets an item. */
	public static boolean isSale(MerchantOffer offer) {
		return offer.getBaseCostA().is(Items.EMERALD) && !offer.getResult().isEmpty() && !offer.getResult().is(Items.EMERALD);
	}

	public static Identifier item(MerchantOffer offer) {
		return BuiltInRegistries.ITEM.getKey(offer.getResult().getItem());
	}

	/** Price multiplier of the item in the village at this bell today: 1 without a surge. */
	public static double multiplier(ServerLevel level, BlockPos bell, Identifier item) {
		if (!enabled() || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return 1.0;
		}

		DemandMath.Demand demand = DEMAND.getOrElse(entity, Map.of()).get(item);
		return demand == null ? 1.0 : DemandMath.multiplier(demand, today(level), ConfigManager.get().demand.settings());
	}

	/** Sets the price of each offer the villager sells by its item's demand in the village (for the trade now). */
	static void price(Villager villager, ServerLevel level, MarketTrade trade) {
		MerchantOffers offers = villager.getOffers();
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			if (isSale(offer)) {
				double multiplier = multiplier(level, trade.bell(), item(offer));
				if (multiplier != 1.0) {
					trade.setPrice(i, multiplier);
				}
			}
		}
	}

	/**
	 * A player bought from the villager: one more purchase of that item in the village, and the offers for the same item
	 * follow the new price at once.
	 */
	public static void bought(Villager villager, ServerLevel level, @Nullable ServerPlayer player, TradeSession session, MarketTrade trade,
		MerchantOffer sold) {
		if (!enabled() || !isSale(sold) || !(level.getBlockEntity(trade.bell()) instanceof BellBlockEntity entity)) {
			return;
		}

		FairTradeConfig config = ConfigManager.get();
		DemandMath.Settings settings = config.demand.settings();
		long today = today(level);
		Identifier id = item(sold);
		Map<Identifier, DemandMath.Demand> all = new HashMap<>(DEMAND.getOrElse(entity, Map.of()));
		DemandMath.Demand before = all.getOrDefault(id, DemandMath.Demand.NONE);
		DemandMath.Demand after = DemandMath.bought(before, today, settings);
		all.put(id, after);
		all.entrySet().removeIf(entry -> DemandMath.stale(entry.getValue(), today, settings));
		DEMAND.set(entity, all.isEmpty() ? null : all);
		entity.setChanged();
		if (after.surge() == DemandMath.cooled(before, today, settings).surge()) {
			return;
		}

		// Dearer from now on, this trade too.
		double multiplier = DemandMath.multiplier(after, today, settings);
		MerchantOffers offers = villager.getOffers();
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			if (!isSale(offer) || !item(offer).equals(id) || trade.isBlocked(i)) {
				continue;
			}

			int base = offer.getBaseCostA().getCount();
			int old = PriceMath.delta(base, TradeController.offerMultiplier(session, i, config.pricing));
			trade.setPrice(i, multiplier);
			offer.addToSpecialPriceDiff(PriceMath.delta(base, TradeController.offerMultiplier(session, i, config.pricing)) - old);
		}

		if (player != null && after.surge() >= settings.maxPercent() && settings.maxPercent() > 0.0) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.IN_DEMAND);
		}

		if (player != null) {
			if (after.bought() == settings.freePerDay() + 1 && config.messages.tradeFeedback) {
				player.sendOverlayMessage(ServerText.tr("fairtrade.demand.rising", sold.getResult().getHoverName()).withStyle(ChatFormatting.GOLD));
			}

			if (player.containerMenu instanceof MerchantMenu menu) {
				player.sendMerchantOffers(menu.containerId, offers, villager.getVillagerData().level(), villager.getVillagerXp(), villager.showProgressBar(),
					villager.canRestock());
			}
		}
	}

	/** What is dearer in the village at this bell now from demand, dearest first, for the board and the ledger. */
	public static List<MarketView.Hot> view(ServerLevel level, BlockPos bell) {
		if (!enabled() || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return List.of();
		}

		DemandMath.Settings settings = ConfigManager.get().demand.settings();
		long today = today(level);
		List<MarketView.Hot> hot = new ArrayList<>();
		for (Map.Entry<Identifier, DemandMath.Demand> entry : DEMAND.getOrElse(entity, Map.of()).entrySet()) {
			double surge = DemandMath.cooled(entry.getValue(), today, settings).surge();
			int percent = (int) Math.round(surge);
			Item item = BuiltInRegistries.ITEM.getValue(entry.getKey());
			if (percent > 0 && item != Items.AIR) {
				int days = (int) Math.ceil(surge / settings.coolPerDay());
				hot.add(new MarketView.Hot(new ItemStack(item), percent, days));
			}
		}

		hot.sort(Comparator.comparingInt(MarketView.Hot::percent).reversed());
		return hot.size() > MarketView.MAX_DEMAND ? List.copyOf(hot.subList(0, MarketView.MAX_DEMAND)) : List.copyOf(hot);
	}

	/** Sets an item's demand at a bell: for tests. */
	public static void set(ServerLevel level, BlockPos bell, Identifier item, DemandMath.Demand demand) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			Map<Identifier, DemandMath.Demand> all = new HashMap<>(DEMAND.getOrElse(entity, Map.of()));
			all.put(item, demand);
			DEMAND.set(entity, all);
			entity.setChanged();
		}
	}

	public static long today(ServerLevel level) {
		return LeisureMath.day(level.getOverworldClockTime());
	}
}
