package com.vvvlg.fairtrade.ledger;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.blueprint.BlueprintSummary;
import com.vvvlg.fairtrade.calendar.VillageNews;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.market.MarketListing;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.LedgerBookPayload;
import com.vvvlg.fairtrade.shop.rule.ShopCondition;
import com.vvvlg.fairtrade.shop.rule.ShopRule;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.version.ProfessionKeys;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;

import org.jspecify.annotations.Nullable;

/**
 * What the ledger book knows about professions, read from the game's trade lists and the shop rules. Built on the
 * first book opened and kept until the next data pack reload.
 *
 * <p>The 1.21.1 build: this is the shared file with the trades read from VillagerTrades.TRADES (1.21.1 has no trade
 * sets in data packs, so data packs cannot change them).
 */
public final class LedgerCatalog {
	private static final int MAX_LEVEL = 5;
	/** Traders listed in the village tab at most, the nearest ones: each brings its offers and a full report. */
	private static final int MAX_VILLAGERS = 32;
	/** Offers a villager of a level picks from its list: vanilla takes two of them. */
	private static final int OFFERS_PER_LEVEL = 2;

	private static @Nullable List<ProfessionInfo> professions;

	private LedgerCatalog() {
	}

	/** Forgets the catalog: data packs were reloaded or the server stopped. */
	public static void invalidate() {
		professions = null;
	}

	/** The book as it opens for a player, at the given page ("" for the one read last). */
	public static LedgerBookPayload book(ServerPlayer player, String open) {
		FairTradeConfig config = ConfigManager.get();
		List<Integer> prices = List.of(PriceMath.percent(config.pricing.tierBonus.tier1), PriceMath.percent(config.pricing.tierBonus.tier2),
			PriceMath.percent(config.pricing.tierBonus.tier3));
		List<Integer> xp = List.of(PriceMath.percent(config.experience.tier1), PriceMath.percent(config.experience.tier2),
			PriceMath.percent(config.experience.tier3));
		List<BlueprintSummary> blueprints = config.blueprints.enabled ? BlueprintManager.INSTANCE.summaries() : List.of();
		return new LedgerBookPayload(professions(player.serverLevel()), prices, xp, village(player, config), blueprints, open);
	}

	/** The bell near the player, its laws and warehouse, and the traders around, nearest first. */
	static VillageInfo village(ServerPlayer player, FairTradeConfig config) {
		ServerLevel level = player.serverLevel();
		BlockPos pos = player.blockPosition();
		BlockPos bell = Markets.nearestBell(level, pos, config.marketBoard.bellRadius);
		VillageLaws laws = bell != null ? Laws.villageLaws(level, bell) : null;
		List<VillageInfo.Villager> villagers = new ArrayList<>();
		for (MarketListing listing : MarketBoard.survey(level, pos, config).listings()) {
			if (villagers.size() >= MAX_VILLAGERS) {
				break;
			}

			if (level.getEntity(listing.entityId()) instanceof Villager villager) {
				villagers.add(new VillageInfo.Villager(listing, Leisure.mood(villager).ordinal(), Leisure.days(villager),
					InspectService.inspectEntity(villager).lines()));
			}
		}

		return new VillageInfo(
			Optional.ofNullable(bell),
			laws != null && laws.isOwned() ? laws.ownerName() : "",
			laws != null ? laws.council().stream().map(VillageLaws.Member::name).toList() : List.of(),
			laws != null ? Optional.of(laws.schedule()) : Optional.empty(),
			Optional.ofNullable(Markets.view(level, pos, config)),
			bell != null ? Union.report(level, bell) : List.of(),
			villagers,
			VillageNews.ledger(level, bell)
		);
	}

	public static List<ProfessionInfo> professions(ServerLevel level) {
		List<ProfessionInfo> known = professions;
		if (known == null) {
			known = build(level);
			professions = known;
			FairTrade.debug("Ledger catalog: {} professions", known.size());
		}

		return known;
	}

	private static List<ProfessionInfo> build(ServerLevel level) {
		List<ProfessionInfo> list = new ArrayList<>();
		BuiltInRegistries.VILLAGER_PROFESSION.holders()
			.filter(holder -> !holder.is(ProfessionKeys.NONE) && !holder.is(ProfessionKeys.NITWIT))
			.sorted(Comparator.comparing(holder -> holder.key().location()))
			.forEach(holder -> list.add(profession(level, holder)));
		return List.copyOf(list);
	}

	private static ProfessionInfo profession(ServerLevel level, Holder.Reference<VillagerProfession> holder) {
		List<ProfessionInfo.LevelTrades> levels = new ArrayList<>();
		Villager sample = EntityType.VILLAGER.create(level);
		if (sample != null) {
			sample.setVillagerData(sample.getVillagerData().setProfession(holder.value()));
			for (int villagerLevel = 1; villagerLevel <= MAX_LEVEL; villagerLevel++) {
				ProfessionInfo.LevelTrades trades = trades(sample, holder.value(), villagerLevel);
				if (trades != null) {
					levels.add(trades);
				}
			}

			sample.discard();
		}

		return new ProfessionInfo(holder.key().location(), Component.translatable("entity.minecraft.villager." + holder.key().location().getPath()),
			new ItemStack(MarketBoard.workstationIcon(holder)), levels,
			shop(ShopRuleManager.INSTANCE.ruleFor(ShopRuleManager.professionId(holder)).rule()));
	}

	/** Every trade of the level, priced the way vanilla prices it for this villager (the first of its kind). */
	private static ProfessionInfo.@Nullable LevelTrades trades(Villager sample, VillagerProfession profession, int villagerLevel) {
		Int2ObjectMap<VillagerTrades.ItemListing[]> byLevel = VillagerTrades.TRADES.get(profession);
		VillagerTrades.ItemListing[] listings = byLevel != null ? byLevel.get(villagerLevel) : null;
		if (listings == null) {
			return null;
		}

		MerchantOffers offers = new MerchantOffers();
		for (VillagerTrades.ItemListing listing : listings) {
			try {
				MerchantOffer offer = listing.getOffer(sample, sample.getRandom());
				if (offer != null) {
					offers.add(offer);
				}
			} catch (RuntimeException e) {
				// A trade that needs more than this sample villager: left out of the book.
				FairTrade.debug("Ledger catalog skips a trade of {}: {}", profession.name(), e.toString());
			}
		}

		return offers.isEmpty() ? null : new ProfessionInfo.LevelTrades(villagerLevel, Math.min(OFFERS_PER_LEVEL, offers.size()), offers);
	}

	private static ProfessionInfo.ShopRequirements shop(ShopRule rule) {
		List<ProfessionInfo.Scored> scored = new ArrayList<>();
		for (ShopRule.ScoredCondition condition : rule.scored()) {
			scored.add(new ProfessionInfo.Scored(condition.condition().describe(), condition.points(), condition.requiredFor(), condition.fromTier(),
				condition.grantsTier()));
		}

		return new ProfessionInfo.ShopRequirements(rule.required().stream().map(ShopCondition::describe).toList(), scored,
			rule.thresholds().tier2(), rule.thresholds().tier3());
	}
}
