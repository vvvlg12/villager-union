package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.MarketMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.laws.Laws;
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
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * The village market: what players sell to the villagers of a village goes to a warehouse at its bell, and the
 * village uses it up day by day. The stock of a good sets its price: in deficit the villagers ask for fewer items,
 * in surplus for more, and with the warehouse full they buy none. Each day the village also needs one or two goods
 * (those that run out first) and pays a little better for them. A village without a bell has no market.
 *
 * <p>Nothing ticks: a warehouse is brought up to date when it is used, once per in-game day.
 */
public final class Markets {
	/** On the bell's block entity. Registered even with the market off, so saved data survives. */
	public static final Attachment<VillageMarket> MARKET = Platform.INSTANCE.attachment(FairTrade.id("village_market"), VillageMarket.CODEC);

	/** Villagers this many blocks from their bell are counted; a village's job sites and beds are much closer. */
	private static final double CENSUS_RADIUS = 128.0;

	private Markets() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.market.enabled;
	}

	/** The villager buys goods with this offer: the player gives items and gets emeralds. */
	public static boolean isPurchase(MerchantOffer offer) {
		ItemStack cost = offer.getBaseCostA();
		return offer.getResult().is(Items.EMERALD) && !cost.isEmpty() && !cost.is(Items.EMERALD) && offer.getItemCostB().isEmpty();
	}

	public static Identifier good(MerchantOffer offer) {
		return BuiltInRegistries.ITEM.getKey(offer.getBaseCostA().getItem());
	}

	/** The warehouse at this bell brought up to today, or null if there is no bell there. Set up on first use. */
	public static @Nullable VillageMarket at(ServerLevel level, BlockPos bell) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return null;
		}

		long today = Days.today(level);
		VillageMarket market = MARKET.get(entity);
		if (market == null || market.day() != today) {
			market = newDay(market, today, census(level, bell), seed(bell, today), ConfigManager.get().market);
			save(entity, market);
		}

		return market;
	}

	/** The market of the village whose bell is nearest to this spot, within the radius; null without one. */
	public static @Nullable BlockPos nearestBell(ServerLevel level, BlockPos pos, int radius) {
		return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), pos, radius, PoiManager.Occupancy.ANY)
			.filter(bell -> level.getBlockEntity(bell) instanceof BellBlockEntity)
			.orElse(null);
	}

	/** Days the stock of a good lasts the village. */
	public static double days(VillageMarket.@Nullable Good good, int villagers, MarketMath math) {
		return good == null ? 0.0 : MarketMath.days(good.stock(), math.dailyUse(good.unit(), villagers));
	}

	/**
	 * Starts the market side of a trade: prices each offer that buys goods by the stock of its good and shows those
	 * the warehouse is full of as sold out, and each offer that sells by the village's demand for its item. Null without
	 * a bell, or with both the market and the demand off.
	 */
	public static @Nullable MarketTrade open(Villager villager, ServerLevel level) {
		if (!enabled() && !Demand.enabled()) {
			return null;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity)) {
			return null;
		}

		MarketTrade trade = new MarketTrade(bell);
		if (Demand.enabled()) {
			Demand.price(villager, level, trade);
		}

		VillageMarket market = enabled() ? at(level, bell) : null;
		if (market == null) {
			return trade;
		}

		MarketMath math = ConfigManager.get().market.math();
		MerchantOffers offers = villager.getOffers();
		VillageMarket known = withGoodsOf(offers, market, math);
		if (known != market) {
			market = known;
			save(level, bell, market);
		}

		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			if (!isPurchase(offer) || offer.isOutOfStock()) {
				continue;
			}

			Identifier good = good(offer);
			double days = days(market.goods().get(good), market.villagers(), math);
			if (math.level(days) == MarketMath.Level.FULL) {
				trade.block(i, offer.getUses());
				offer.setToOutOfStock();
			} else {
				trade.setPrice(i, math.price(days, market.needs(good)));
			}
		}

		return trade;
	}

	/** The line over the hotbar when the warehouse is full of something the villager buys; null if it isn't. */
	public static @Nullable Component fullMessage(Villager villager, ServerLevel level, MarketTrade trade) {
		List<TradeSession.Confusion> blocked = trade.blocked();
		if (blocked.isEmpty()) {
			return null;
		}

		VillageMarket market = at(level, trade.bell());
		if (market == null || blocked.getFirst().index() >= villager.getOffers().size()) {
			return null;
		}

		MerchantOffer offer = villager.getOffers().get(blocked.getFirst().index());
		return fullMessage(villager, offer, market);
	}

	private static Component fullMessage(Villager villager, MerchantOffer offer, VillageMarket market) {
		MarketMath math = ConfigManager.get().market.math();
		VillageMarket.Good good = market.goods().get(good(offer));
		int days = good != null ? MarketMath.wholeDays(good.stock(), math.dailyUse(good.unit(), market.villagers())) : 0;
		return ServerText.tr("fairtrade.market.full", offer.getBaseCostA().getHoverName(), days, villager.getDisplayName());
	}

	/**
	 * A player sold goods to the villager: they go to the warehouse, and the offers for the same good follow the new
	 * stock at once; once it is full they show as sold out for the rest of the trade.
	 */
	public static void sold(Villager villager, ServerLevel level, @Nullable ServerPlayer player, TradeSession session, MarketTrade trade, MerchantOffer sold) {
		if (!enabled() || !isPurchase(sold)) {
			return;
		}

		MerchantOffers offers = villager.getOffers();
		VillageMarket market = at(level, trade.bell());
		if (!offers.contains(sold) || market == null) {
			return;
		}

		FairTradeConfig config = ConfigManager.get();
		MarketMath math = config.market.math();
		Identifier id = good(sold);
		VillageMarket.Good good = market.goods().get(id);
		int stock = good != null ? good.stock() : 0;
		int paid = sold.getCostA().getCount();
		Map<Identifier, VillageMarket.Good> goods = new HashMap<>(market.goods());
		goods.put(id, new VillageMarket.Good((int) Math.min((long) stock + paid, Integer.MAX_VALUE), sold.getBaseCostA().getCount()));
		market = new VillageMarket(market.day(), market.villagers(), goods, market.needs(), market.emeraldsPaid() + sold.getResult().getCount());
		save(level, trade.bell(), market);

		double days = days(market.goods().get(id), market.villagers(), math);
		boolean full = math.level(days) == MarketMath.Level.FULL;
		List<TradeSession.Confusion> newlyBlocked = new ArrayList<>();
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			if (!isPurchase(offer) || !good(offer).equals(id) || trade.isBlocked(i)) {
				continue;
			}

			if (full) {
				if (!offer.isOutOfStock()) {
					newlyBlocked.add(new TradeSession.Confusion(i, offer.getUses()));
					trade.block(i, offer.getUses());
					offer.setToOutOfStock();
				}
			} else {
				int base = offer.getBaseCostA().getCount();
				int before = PriceMath.delta(base, TradeController.offerMultiplier(session, i, config.pricing));
				trade.setPrice(i, math.price(days, market.needs(id)));
				offer.addToSpecialPriceDiff(PriceMath.delta(base, TradeController.offerMultiplier(session, i, config.pricing)) - before);
			}
		}

		if (!newlyBlocked.isEmpty()) {
			List<TradeSession.Confusion> saved = new ArrayList<>(Optional.ofNullable(Laws.CONFUSED_OFFERS.get(villager)).orElse(List.of()));
			saved.addAll(newlyBlocked);
			Laws.CONFUSED_OFFERS.set(villager, List.copyOf(saved));
			if (player != null && config.messages.tradeFeedback) {
				player.sendOverlayMessage(fullMessage(villager, sold, market).copy().withStyle(ChatFormatting.GOLD));
			}
		}

		// The result slot follows by itself: the trade puts the payment back into its slots right after this.
		if (player != null && player.containerMenu instanceof MerchantMenu menu) {
			player.sendMerchantOffers(menu.containerId, offers, villager.getVillagerData().level(), villager.getVillagerXp(), villager.showProgressBar(),
				villager.canRestock());
		}
	}

	/** What the market board shows: every good the village buys with how long it lasts, today's needs first. */
	public static @Nullable MarketView view(ServerLevel level, BlockPos board, FairTradeConfig config) {
		if (!config.enabled || !config.market.enabled) {
			return null;
		}

		BlockPos bell = nearestBell(level, board, config.marketBoard.bellRadius);
		return bell != null ? viewAt(level, bell, config) : null;
	}

	/** The market of this bell as the board shows it; null with the market off or no market there. */
	public static @Nullable MarketView viewAt(ServerLevel level, BlockPos bell, FairTradeConfig config) {
		VillageMarket market = config.enabled && config.market.enabled ? at(level, bell) : null;
		if (market == null) {
			return null;
		}

		MarketMath math = config.market.math();
		VillageMarket shown = market;
		List<Identifier> order = new ArrayList<>(market.goods().keySet());
		order.sort(Comparator.comparing((Identifier id) -> !shown.needs(id))
			.thenComparingDouble(id -> days(shown.goods().get(id), shown.villagers(), math))
			.thenComparing(id -> id));
		List<MarketView.Good> goods = new ArrayList<>();
		for (Identifier id : order) {
			Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
			if (item.isEmpty()) {
				continue;
			}

			VillageMarket.Good good = market.goods().get(id);
			double days = days(good, market.villagers(), math);
			boolean needed = market.needs(id);
			goods.add(new MarketView.Good(
				new ItemStack(item.get()),
				MarketMath.wholeDays(good.stock(), math.dailyUse(good.unit(), market.villagers())),
				math.level(days).ordinal(),
				needed,
				PriceMath.percent(math.price(days, needed))
			));
		}

		return new MarketView(market.villagers(), goods, Demand.view(level, bell));
	}

	/** Goods given to the village (an outcast's penance) go into its warehouse, if it keeps that good. */
	public static void deliver(ServerLevel level, BlockPos bell, Identifier good, int count) {
		VillageMarket market = at(level, bell);
		VillageMarket.Good old = market != null ? market.goods().get(good) : null;
		if (old == null || count <= 0) {
			return;
		}

		Map<Identifier, VillageMarket.Good> goods = new HashMap<>(market.goods());
		goods.put(good, new VillageMarket.Good(old.stock() + count, old.unit()));
		save(level, bell, new VillageMarket(market.day(), market.villagers(), goods, market.needs(), market.emeraldsPaid()));
	}

	/** Sets the stock of a good to last the village this many days: for tests. */
	public static void setDays(ServerLevel level, BlockPos bell, Identifier good, double days) {
		VillageMarket market = at(level, bell);
		if (market == null) {
			return;
		}

		MarketMath math = ConfigManager.get().market.math();
		VillageMarket.Good old = market.goods().get(good);
		int unit = old != null ? old.unit() : 1;
		Map<Identifier, VillageMarket.Good> goods = new HashMap<>(market.goods());
		goods.put(good, new VillageMarket.Good((int) Math.ceil(days * math.dailyUse(unit, market.villagers())), unit));
		save(level, bell, new VillageMarket(market.day(), market.villagers(), goods, market.needs(), market.emeraldsPaid()));
	}

	/**
	 * The warehouse on a new day: the village used its goods for the days that passed, counted itself, and picked the
	 * goods it needs.
	 */
	static VillageMarket newDay(@Nullable VillageMarket market, long today, Census census, long seed, FairTradeConfig.Market config) {
		MarketMath math = config.math();
		Map<Identifier, VillageMarket.Good> goods = new HashMap<>();
		long emeralds = 0L;
		if (market != null) {
			// The clock set back uses nothing up.
			long elapsed = Math.max(0L, today - market.day());
			for (Map.Entry<Identifier, VillageMarket.Good> entry : market.goods().entrySet()) {
				VillageMarket.Good good = entry.getValue();
				int stock = MarketMath.consume(good.stock(), math.dailyUse(good.unit(), market.villagers()), elapsed);
				// A good nobody here buys any more goes once it is used up.
				if (stock > 0 || census.units().containsKey(entry.getKey())) {
					goods.put(entry.getKey(), new VillageMarket.Good(stock, good.unit()));
				}
			}

			emeralds = market.emeraldsPaid();
		}

		for (Map.Entry<Identifier, Integer> entry : census.units().entrySet()) {
			VillageMarket.Good good = goods.get(entry.getKey());
			int unit = entry.getValue();
			goods.put(entry.getKey(), new VillageMarket.Good(good != null ? good.stock() : math.startingStock(math.dailyUse(unit, census.villagers())), unit));
		}

		trim(goods, census);
		List<Identifier> bought = census.units().keySet().stream().sorted().toList();
		List<Identifier> needs = math.needs(bought, id -> days(goods.get(id), census.villagers(), math), seed, config.needsPerDay);
		return new VillageMarket(today, census.villagers(), goods, needs, emeralds);
	}

	/**
	 * Who meets at the bell today.
	 *
	 * @param villagers  every villager, babies and nitwits too: they all live on the village's goods
	 * @param units      goods the traders among them buy, with the fewest items one trade takes
	 */
	record Census(int villagers, Map<Identifier, Integer> units) {
	}

	private static Census census(ServerLevel level, BlockPos bell) {
		GlobalPos meetingPoint = GlobalPos.of(level.dimension(), bell);
		List<Villager> villagers = level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(CENSUS_RADIUS),
			villager -> villager.isAlive() && villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT).filter(meetingPoint::equals).isPresent());
		Map<Identifier, Integer> units = new HashMap<>();
		for (Villager villager : villagers) {
			if (MarketBoard.isTrader(villager)) {
				addGoods(villager.getOffers(), units);
			}
		}

		return new Census(villagers.size(), units);
	}

	private static void addGoods(MerchantOffers offers, Map<Identifier, Integer> units) {
		for (MerchantOffer offer : offers) {
			if (isPurchase(offer)) {
				units.merge(good(offer), offer.getBaseCostA().getCount(), Math::min);
			}
		}
	}

	/** Adds the goods a villager buys that the warehouse doesn't keep yet, e.g. an offer it unlocked today. */
	private static VillageMarket withGoodsOf(MerchantOffers offers, VillageMarket market, MarketMath math) {
		Map<Identifier, Integer> units = new HashMap<>();
		addGoods(offers, units);
		units.keySet().removeAll(market.goods().keySet());
		if (units.isEmpty() || market.goods().size() >= VillageMarket.MAX_GOODS) {
			return market;
		}

		Map<Identifier, VillageMarket.Good> goods = new HashMap<>(market.goods());
		units.forEach((id, unit) -> goods.put(id, new VillageMarket.Good(math.startingStock(math.dailyUse(unit, market.villagers())), unit)));
		return new VillageMarket(market.day(), market.villagers(), goods, market.needs(), market.emeraldsPaid());
	}

	/** Keeps the goods somebody buys today, then those with the most stock, up to the limit. */
	private static void trim(Map<Identifier, VillageMarket.Good> goods, Census census) {
		if (goods.size() <= VillageMarket.MAX_GOODS) {
			return;
		}

		List<Identifier> order = new ArrayList<>(goods.keySet());
		order.sort(Comparator.comparing((Identifier id) -> !census.units().containsKey(id)).thenComparing(id -> -goods.get(id).stock()));
		for (Identifier id : order.subList(VillageMarket.MAX_GOODS, order.size())) {
			goods.remove(id);
		}
	}

	private static long seed(BlockPos bell, long day) {
		return bell.asLong() * 0x9E3779B97F4A7C15L + day;
	}

	private static void save(ServerLevel level, BlockPos bell, VillageMarket market) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			save(entity, market);
		}
	}

	private static void save(BellBlockEntity entity, VillageMarket market) {
		MARKET.set(entity, market);
		entity.setChanged();
	}
}
