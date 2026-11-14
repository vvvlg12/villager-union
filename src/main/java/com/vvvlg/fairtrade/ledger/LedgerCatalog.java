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
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import org.jspecify.annotations.Nullable;

/**
 * What the ledger book knows about professions, read from the server's trade sets (data packs can change them) and
 * shop rules. Built on the first book opened and kept until the next data pack reload.
 */
public final class LedgerCatalog {
	private static final int MAX_LEVEL = 5;
	/** Traders listed in the village tab at most, the nearest ones: each brings its offers and a full report. */
	private static final int MAX_VILLAGERS = 32;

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
		return new LedgerBookPayload(professions(player.level()), prices, xp, village(player, config), blueprints, open);
	}

	/** The bell near the player, its laws and warehouse, and the traders around, nearest first. */
	static VillageInfo village(ServerPlayer player, FairTradeConfig config) {
		ServerLevel level = player.level();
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
					InspectService.inspectEntity(villager, false).lines()));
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
		level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION).listElements()
			.filter(holder -> !holder.is(VillagerProfession.NONE) && !holder.is(VillagerProfession.NITWIT))
			.sorted(Comparator.comparing(holder -> holder.key().identifier()))
			.forEach(holder -> list.add(profession(level, holder)));
		return List.copyOf(list);
	}

	private static ProfessionInfo profession(ServerLevel level, Holder.Reference<VillagerProfession> holder) {
		List<ProfessionInfo.LevelTrades> levels = new ArrayList<>();
		Villager sample = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (sample != null) {
			sample.setVillagerData(sample.getVillagerData().withProfession(level.registryAccess(), holder.key()));
			for (int villagerLevel = 1; villagerLevel <= MAX_LEVEL; villagerLevel++) {
				ProfessionInfo.LevelTrades trades = trades(level, sample, holder.value(), villagerLevel);
				if (trades != null) {
					levels.add(trades);
				}
			}

			sample.discard();
		}

		return new ProfessionInfo(holder.key().identifier(), holder.value().name(), new ItemStack(MarketBoard.workstationIcon(holder)), levels,
			shop(ShopRuleManager.INSTANCE.ruleFor(ShopRuleManager.professionId(holder)).rule()));
	}

	/** Every trade of the level, priced the way vanilla prices it for this villager (the first of its kind). */
	private static ProfessionInfo.@Nullable LevelTrades trades(ServerLevel level, Villager sample, VillagerProfession profession, int villagerLevel) {
		var key = profession.getTrades(villagerLevel);
		Optional<TradeSet> set = key != null ? level.registryAccess().lookupOrThrow(Registries.TRADE_SET).getOptional(key) : Optional.empty();
		if (set.isEmpty()) {
			return null;
		}

		LootContext context = new LootContext.Builder(new LootParams.Builder(level)
			.withParameter(LootContextParams.ORIGIN, sample.position())
			.withParameter(LootContextParams.THIS_ENTITY, sample)
			.withParameter(LootContextParams.ADDITIONAL_COST_COMPONENT_ALLOWED, Unit.INSTANCE)
			.create(LootContextParamSets.VILLAGER_TRADE))
			.create(set.get().randomSequence());
		MerchantOffers offers = new MerchantOffers();
		for (Holder<VillagerTrade> trade : VersionBridge.trades(set.get())) {
			try {
				MerchantOffer offer = trade.value().getOffer(context);
				if (offer != null) {
					offers.add(offer);
				}
			} catch (RuntimeException e) {
				// A data pack's trade that needs more than this sample villager: left out of the book.
				FairTrade.debug("Ledger catalog skips a trade of {}: {}", profession.name().getString(), e.toString());
			}
		}

		return offers.isEmpty() ? null : new ProfessionInfo.LevelTrades(villagerLevel, Math.min(set.get().calculateNumberOfTrades(context), offers.size()), offers);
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
