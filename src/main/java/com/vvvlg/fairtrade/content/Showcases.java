package com.vvvlg.fairtrade.content;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.Workstations;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * What a showcase shows. Every shops.showcase_update_seconds it looks for the nearest workstation a villager has
 * claimed (shops.showcase_radius) and takes that trade's look for good: from then on it serves the nearest shop of
 * that trade only, and keeps the look without one (broken and put up again, it is plain again). Its goods are
 * out in the shopkeeper's working hours: at the start of them the shopkeeper walks to the front of the showcase and
 * lays them out, at the end it comes back and packs them (shops.showcase_errand_seconds: if it can't get there, it
 * happens anyway). While out it shows the first goods the shopkeeper sells now, shops.showcase_items of them.
 */
public final class Showcases {
	/** Close enough to the front of the showcase to reach its goods. */
	private static final double ARRIVED = 1.8;
	private static final float SPEED = 0.5F;
	/** How often, in ticks, an errand looks whether the shopkeeper got there. */
	private static final int ERRAND_TICKS = 10;
	/** How long an errand keeps the counter waiting after its last look, in ticks: longer than ERRAND_TICKS. */
	private static final int ERRAND_HOLD = 40;
	/** A shopkeeper's way to a showcase, held until a game time. */
	private record Errand(BlockPos showcase, long until) {
	}

	/** Shopkeepers on their way to a showcase: one at a time, when a shop has more than one. */
	private static final Map<UUID, Errand> ERRANDS = new HashMap<>();

	private Showcases() {
	}

	static void tick(ServerLevel level, BlockPos pos, BlockState state, ShowcaseBlockEntity showcase) {
		FairTradeConfig config = ConfigManager.get();
		long time = level.getGameTime();
		boolean due = (time + pos.asLong()) % (config.shops.showcaseUpdateSeconds * 20L) == 0;
		boolean errand = showcase.errandSince >= 0 && time % ERRAND_TICKS == 0;
		if (due || errand) {
			update(level, pos, state, showcase, config);
		}
	}

	/** The shop a showcase serves: its look, the workstation, and the shopkeeper if it is near. */
	private record Shop(ShowcaseTrade trade, @Nullable BlockPos station, @Nullable Villager keeper) {
	}

	private static Shop find(ServerLevel level, BlockPos pos, BlockState state, FairTradeConfig config) {
		ShowcaseTrade trade = state.getValue(ShowcaseBlock.TRADE);
		if (!config.enabled || !config.shops.showcase) {
			return new Shop(trade, null, null);
		}

		// A plain one takes the trade of the nearest shop; one with a trade's look serves only a shop of that trade.
		ShowcaseTrade look = trade;
		PoiManager pois = level.getPoiManager();
		Optional<BlockPos> station = pois.findClosest(type -> Workstations.professionFor(type).map(Showcases::trade)
				.filter(shop -> look == ShowcaseTrade.NONE || shop == look).isPresent(),
			pos, config.shops.showcaseRadius, PoiManager.Occupancy.IS_OCCUPIED);
		if (station.isEmpty()) {
			return new Shop(trade, null, null);
		}

		if (trade == ShowcaseTrade.NONE) {
			trade = pois.getType(station.get()).flatMap(Workstations::professionFor).map(Showcases::trade).orElse(trade);
		}

		return new Shop(trade, station.get(), keeper(level, station.get(), config).orElse(null));
	}

	/**
	 * A player clicks the showcase: its shopkeeper glows for market_board.glow_seconds and the player reads who it is,
	 * what its shop is and whether it is open.
	 */
	public static void introduce(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
		FairTradeConfig config = ConfigManager.get();
		Shop shop = find(level, pos, state, config);
		Villager keeper = shop.keeper();
		if (keeper == null || shop.station() == null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.showcase.nobody").withStyle(ChatFormatting.GRAY));
			return;
		}

		int seconds = config.marketBoard.glowSeconds;
		keeper.addEffect(new MobEffectInstance(MobEffects.GLOWING, seconds * 20, 0, false, false));
		int tier = ShopRegistry.INSTANCE.get(level, shop.station(), keeper.getVillagerData().profession(), false).tier();
		player.sendOverlayMessage(ServerText.tr("fairtrade.showcase.owner", keeper.getDisplayName(), ServerText.tr("fairtrade.tier." + tier),
			ServerText.tr(working(keeper, level) ? "fairtrade.board.open" : "fairtrade.board.closed"), seconds).withStyle(ChatFormatting.GREEN));
	}

	/** Works out the look, whether the goods are out (sending the shopkeeper on its errand), and the goods now. */
	public static void update(ServerLevel level, BlockPos pos, BlockState state, ShowcaseBlockEntity showcase, FairTradeConfig config) {
		Shop shop = find(level, pos, state, config);
		ShowcaseTrade trade = shop.trade();
		Villager keeper = shop.keeper();
		boolean working = keeper != null && working(keeper, level);
		if (!showcase.settled) {
			// Just placed or loaded: as things are, no errand.
			showcase.open = working;
			showcase.settled = true;
		}

		errand(level, pos, state, showcase, keeper, working, config);
		List<ItemStack> goods = showcase.open && keeper != null ? goods(keeper, config.shops.showcaseItems) : List.of();
		if (state.getValue(ShowcaseBlock.TRADE) != trade) {
			state = state.setValue(ShowcaseBlock.TRADE, trade);
			level.setBlock(pos, state, Block.UPDATE_ALL);
		}

		if (showcase.show(goods)) {
			showcase.setChanged();
			level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
		}
	}

	/**
	 * The goods should be out (working) and aren't, or the other way round: the shopkeeper goes to the front of the
	 * showcase and lays them out or packs them there. Without a shopkeeper that can come (none, at a rally, fainted), or
	 * when it can't get there in time, it happens at once.
	 */
	private static void errand(ServerLevel level, BlockPos pos, BlockState state, ShowcaseBlockEntity showcase, @Nullable Villager keeper,
		boolean working, FairTradeConfig config) {
		if (working == showcase.open) {
			showcase.errandSince = -1;
			return;
		}

		long time = level.getGameTime();
		if (showcase.errandSince < 0) {
			showcase.errandSince = time;
		}

		BlockPos front = pos.relative(state.getValue(ShowcaseBlock.FACING));
		// Off to a rally, or fainted from overwork, it doesn't come: the goods go at once.
		boolean comes = keeper != null && Union.rallying(keeper) == null && Laws.level(keeper) != FatigueMath.Level.COLLAPSED;
		boolean there = comes && keeper.position().closerThan(Vec3.atBottomCenterOf(front), ARRIVED);
		if (!comes || there || time - showcase.errandSince > config.shops.showcaseErrandSeconds * 20L) {
			showcase.open = working;
			showcase.errandSince = -1;
			if (keeper != null && ERRANDS.get(keeper.getUUID()) instanceof Errand sent && sent.showcase().equals(pos)) {
				ERRANDS.remove(keeper.getUUID());
			}

			// Heard only when there was something to lay out or pack.
			if (there && (working ? !goods(keeper, config.shops.showcaseItems).isEmpty() : !showcase.shown().stream().allMatch(ItemStack::isEmpty))) {
				level.playSound(null, pos, working ? SoundEvents.ITEM_FRAME_ADD_ITEM : SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.NEUTRAL, 0.8F, 1.0F);
			}

			return;
		}

		// Making something at its stations, it finishes first (the errand's time runs meanwhile); otherwise the walk to
		// the showcase goes before standing behind the counter (see StayAtShop). On its way to another showcase of the
		// shop, it goes there first.
		Errand other = ERRANDS.get(keeper.getUUID());
		boolean elsewhere = other != null && time < other.until() && !other.showcase().equals(pos);
		if (!elsewhere && keeper.getTradingPlayer() == null && !WorkRoutine.atWork(keeper)) {
			ERRANDS.put(keeper.getUUID(), new Errand(pos.immutable(), time + ERRAND_HOLD));
			keeper.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(front, SPEED, 0));
			keeper.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(pos));
		}
	}

	/** Whether the villager is on its way to lay out or pack a showcase's goods: its counter waits. */
	public static boolean onErrand(Villager villager, long time) {
		Errand errand = ERRANDS.get(villager.getUUID());
		return errand != null && time < errand.until();
	}

	/** Forgets the errands: a new world. */
	public static void clear() {
		ERRANDS.clear();
	}

	/** The look for a profession (a trade of another mod: the plain one). */
	private static ShowcaseTrade trade(Holder<VillagerProfession> profession) {
		return profession.unwrapKey().map(key -> ShowcaseTrade.of(key.identifier().getPath())).orElse(ShowcaseTrade.NONE);
	}

	/** In its working hours (a market day's too), not on a day off or sick leave. */
	static boolean working(Villager keeper, ServerLevel level) {
		if (Laws.dayOff(keeper, level) || Laws.level(keeper) == FatigueMath.Level.COLLAPSED) {
			return false;
		}

		return Laws.scheduledActivity(keeper, level) == Activity.WORK || Laws.marketHours(keeper, level);
	}

	/** The villager working at the station, if it is near. */
	private static Optional<Villager> keeper(ServerLevel level, BlockPos station, FairTradeConfig config) {
		GlobalPos site = GlobalPos.of(level.dimension(), station);
		return level.getEntitiesOfClass(Villager.class, new AABB(station).inflate(config.shops.showcaseKeeperRadius),
			villager -> villager.isAlive() && villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(site::equals).isPresent()).stream().findFirst();
	}

	/** Whether the offer sells something now: not sold out, and not one where the villager buys (pays in emeralds). */
	public static boolean sells(MerchantOffer offer) {
		return !offer.isOutOfStock() && !offer.getResult().isEmpty() && !offer.getResult().is(Items.EMERALD);
	}

	/**
	 * The first goods the villager sells now (see {@link #sells}). A novice that only buys yet shows what it buys
	 * instead, so its showcase still says what the shop deals in.
	 */
	public static List<ItemStack> goods(Villager villager, int count) {
		int slots = Math.min(count, ShowcaseBlockEntity.SLOTS);
		List<ItemStack> goods = new ArrayList<>(slots);
		for (MerchantOffer offer : villager.getOffers()) {
			if (goods.size() < slots && sells(offer)) {
				goods.add(offer.getResult().copyWithCount(1));
			}
		}

		if (goods.isEmpty()) {
			for (MerchantOffer offer : villager.getOffers()) {
				ItemStack wanted = offer.getBaseCostA();
				if (goods.size() < slots && !offer.isOutOfStock() && !wanted.isEmpty() && !wanted.is(Items.EMERALD)) {
					goods.add(wanted.copyWithCount(1));
				}
			}
		}

		return goods;
	}
}
