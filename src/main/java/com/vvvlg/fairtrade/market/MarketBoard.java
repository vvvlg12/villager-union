package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.calendar.VillageNews;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.Compass;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.LocateTraderPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The market board: lists the traders around it and makes the one a player picks glow. Everything is computed
 * when a player uses the board; there is no background scanning.
 */
public final class MarketBoard {
	/** At most this many traders are listed, the nearest ones, to keep the packet small in huge trading halls. */
	public static final int MAX_LISTINGS = 64;
	/** Tier 3 shops of this many different professions around one board earn "The Union Approves". */
	public static final int UNION_PROFESSIONS = 5;

	private static final long OPEN_COOLDOWN_TICKS = 10L;
	private static final long LOCATE_COOLDOWN_TICKS = 5L;
	/** The screen doesn't stop time: allow the player to have moved a little while picking a trader. */
	private static final double REACH_BUFFER = 4.0;

	private static final Map<ServerPlayer, Long> lastOpen = new WeakHashMap<>();
	private static final Map<ServerPlayer, Long> lastLocate = new WeakHashMap<>();
	private static final Map<ResourceKey<VillagerProfession>, Item> icons = new HashMap<>();

	private MarketBoard() {
	}

	/** Result of looking around a board. */
	public record Survey(List<MarketListing> listings, Set<Identifier> topTierProfessions) {
	}

	/** A player used the board at this position. */
	public static void open(ServerPlayer player, BlockPos board) {
		FairTradeConfig config = ConfigManager.get();
		ServerLevel level = player.level();
		if (!config.enabled || !config.features.marketBoard) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.board.disabled"));
			return;
		}

		if (onCooldown(lastOpen, player, OPEN_COOLDOWN_TICKS)) {
			return;
		}

		if (config.marketBoard.requireBell && !hasBell(level, board, config.marketBoard.bellRadius)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.board.no_bell", config.marketBoard.bellRadius));
			return;
		}

		if (!Platform.INSTANCE.canSend(player, MarketBoardPayload.TYPE)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.board.needs_client_mod"));
			return;
		}

		Survey survey = survey(level, board, config);
		FairTrade.debug("{} opened the market board at {}: {} traders, tier 3 professions {}",
			player.getScoreboardName(), board, survey.listings().size(), survey.topTierProfessions());
		Platform.INSTANCE.send(player, new MarketBoardPayload(board, config.marketBoard.radius, survey.listings(),
			Optional.ofNullable(Markets.view(level, board, config)),
			Optional.ofNullable(VillageNews.line(level, Markets.nearestBell(level, board, config.marketBoard.bellRadius)))));
		level.playSound(null, board, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 1.0F);
		if (survey.topTierProfessions().size() >= UNION_PROFESSIONS) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.UNION_APPROVES);
		}
	}

	/** Traders around the board, nearest first. Generates offers of villagers nobody has talked to yet. */
	public static Survey survey(ServerLevel level, BlockPos board, FairTradeConfig config) {
		long started = ModProfiler.start();
		try {
			return surveyNow(level, board, config);
		} finally {
			ModProfiler.stop(ModProfiler.Section.MARKET_BOARD, started);
		}
	}

	private static Survey surveyNow(ServerLevel level, BlockPos board, FairTradeConfig config) {
		int radius = config.marketBoard.radius;
		Vec3 center = Vec3.atCenterOf(board);
		List<Villager> villagers = new ArrayList<>(level.getEntitiesOfClass(
			Villager.class,
			new AABB(board).inflate(radius),
			villager -> isTrader(villager) && horizontalDistanceSqr(villager.position(), center) <= (double) radius * radius
		));
		villagers.sort(Comparator.comparingDouble(villager -> villager.distanceToSqr(center)));

		List<MarketListing> listings = new ArrayList<>();
		Set<Identifier> topTier = new HashSet<>();
		for (Villager villager : villagers.subList(0, Math.min(villagers.size(), MAX_LISTINGS))) {
			TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, false);
			TraderAssessment assessment = StateResolver.resolve(inspection.facts(), config.pricingSettings());
			int tier = inspection.shop() != null ? inspection.shop().tier() : 0;
			Holder<VillagerProfession> profession = villager.getVillagerData().profession();
			if (tier >= 3) {
				topTier.add(ShopRuleManager.professionId(profession));
			}

			listings.add(new MarketListing(
				villager.getId(),
				profession.value().name(),
				Optional.ofNullable(villager.getCustomName()),
				villager.getVillagerData().level(),
				tier,
				assessment.primary().ordinal(),
				villager.blockPosition(),
				new ItemStack(workstationIcon(profession)),
				basePriceOffers(villager),
				Laws.level(villager).ordinal(),
				Union.striking(villager, level)
			));
		}

		return new Survey(listings, topTier);
	}

	public static void locate(ServerPlayer player, LocateTraderPayload payload) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.features.marketBoard || onCooldown(lastLocate, player, LOCATE_COOLDOWN_TICKS)) {
			return;
		}

		ServerLevel level = player.level();
		BlockPos board = payload.board();
		Block boardBlock = FairTradeContent.marketBoard();
		if (boardBlock == null || !player.isWithinBlockInteractionRange(board, REACH_BUFFER) || !level.getBlockState(board).is(boardBlock)) {
			return;
		}

		Entity entity = level.getEntity(payload.entityId());
		int radius = config.marketBoard.radius;
		if (!(entity instanceof Villager villager) || !isTrader(villager)
			|| horizontalDistanceSqr(villager.position(), Vec3.atCenterOf(board)) > (radius + 16.0) * (radius + 16.0)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.board.gone"));
			return;
		}

		int seconds = config.marketBoard.glowSeconds;
		villager.addEffect(new MobEffectInstance(MobEffects.GLOWING, seconds * 20, 0, false, false));
		Vec3 offset = villager.position().subtract(player.position());
		player.sendOverlayMessage(ServerText.tr(
			"fairtrade.board.located",
			villager.getDisplayName(),
			seconds,
			Math.round(offset.horizontalDistance()),
			ServerText.tr("fairtrade.compass." + Compass.of(offset.x, offset.z).key())
		));
		FairTradeAdvancements.award(player, FairTradeAdvancements.WHERE_IS_MY_LIBRARIAN);
	}

	/** Villagers that actually trade: grown-ups with a real profession. */
	static boolean isTrader(Villager villager) {
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		return villager.isAlive() && !villager.isBaby() && !profession.is(VillagerProfession.NONE) && !profession.is(VillagerProfession.NITWIT);
	}

	/**
	 * Copies of the offers at their base price. Generating them for a villager nobody has talked to is the same
	 * thing vanilla does on the first right-click, so it doesn't lock trades: a villager that loses its job site
	 * before its first trade still drops its profession and the offers with it (Villager#setVillagerData).
	 */
	private static MerchantOffers basePriceOffers(Villager villager) {
		MerchantOffers copy = new MerchantOffers();
		for (MerchantOffer offer : villager.getOffers()) {
			MerchantOffer base = offer.copy();
			// Drops reputation and Fair Trade modifiers left from an ongoing trade; demand still counts.
			base.setSpecialPriceDiff(0);
			copy.add(base);
		}

		return copy;
	}

	/** The block of the profession's workstation, e.g. a lectern for librarians. */
	public static Item workstationIcon(Holder<VillagerProfession> profession) {
		ResourceKey<VillagerProfession> key = profession.unwrapKey().orElse(VillagerProfession.NONE);
		return icons.computeIfAbsent(key, k -> BuiltInRegistries.POINT_OF_INTEREST_TYPE.listElements()
			.filter(type -> profession.value().heldJobSite().test(type))
			.flatMap(type -> type.value().matchingStates().stream())
			.map(state -> state.getBlock().asItem())
			.filter(item -> item != Items.AIR)
			.findFirst()
			.orElse(Items.EMERALD));
	}

	private static boolean hasBell(ServerLevel level, BlockPos board, int radius) {
		return level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), board, radius, PoiManager.Occupancy.ANY).isPresent();
	}

	private static double horizontalDistanceSqr(Vec3 a, Vec3 b) {
		double dx = a.x - b.x;
		double dz = a.z - b.z;
		return dx * dx + dz * dz;
	}

	private static boolean onCooldown(Map<ServerPlayer, Long> lastUse, ServerPlayer player, long cooldown) {
		long now = player.level().getGameTime();
		Long last = lastUse.get(player);
		if (last != null && now - last < cooldown && now >= last) {
			return true;
		}

		lastUse.put(player, now);
		return false;
	}
}
