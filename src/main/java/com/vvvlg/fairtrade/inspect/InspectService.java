package com.vvvlg.fairtrade.inspect;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.contract.Employment;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.crafting.WorkSteps;
import com.vvvlg.fairtrade.jobsite.DecorProtection;
import com.vvvlg.fairtrade.jobsite.JobSite;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.jobsite.LedgerBinding;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.trader.Workstations;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/** Inspection of traders and workstations, shared by /fairtrade inspect and the ledger. */
public final class InspectService {
	public static final double LOOK_RANGE = 8.0;

	private InspectService() {
	}

	/**
	 * @param success whether anything was inspected; on failure {@code lines} holds the reason
	 * @param shop    the evaluated shop, if any, for the ledger's highlight
	 */
	public record Result(boolean success, List<Component> lines, @Nullable ShopEvaluation shop) {
		static Result failure(Component reason) {
			return new Result(false, List.of(reason), null);
		}
	}

	/** Inspects the villager or workstation the player is looking at. */
	public static Result inspectLookTarget(ServerPlayer player) {
		HitResult blockHit = player.pick(LOOK_RANGE, 1.0F, false);
		Entity entity = lookedAtEntity(player, blockHit);
		if (entity != null) {
			return inspectEntity(entity);
		}

		if (blockHit instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			return inspectBlock(player.level(), hit.getBlockPos());
		}

		return Result.failure(ServerText.tr("fairtrade.inspect.nothing", (int) LOOK_RANGE));
	}

	public static Result inspectEntity(Entity entity) {
		return inspectEntity(entity, true);
	}

	/**
	 * @param freshShop look the shop over again even if a recent look is still valid: the command does, the ledger
	 *                  (a click a player can repeat fast) takes the recent look
	 */
	public static Result inspectEntity(Entity entity, boolean freshShop) {
		FairTradeConfig config = ConfigManager.get();
		if (entity instanceof Villager villager && villager.level() instanceof ServerLevel level) {
			return inspectVillager(villager, level, config, freshShop);
		}

		if (entity instanceof WanderingTrader trader) {
			InspectReport report = new InspectReport().header(trader.getDisplayName());
			if (!config.pricing.affectWanderingTrader) {
				report.line(ServerText.tr("fairtrade.inspect.wanderer_ignored").withStyle(ChatFormatting.GRAY));
			} else {
				TraderFacts facts = TraderInspector.inspectWanderer(trader, config);
				report.state(StateResolver.resolve(facts, config.pricingSettings()), 1.0).wandererFacts(facts, config);
			}

			return new Result(true, report.lines(), null);
		}

		return Result.failure(ServerText.tr("fairtrade.inspect.not_trader"));
	}

	private static Result inspectVillager(Villager villager, ServerLevel level, FairTradeConfig config, boolean freshShop) {
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		Component title = Component.empty().append(villager.getDisplayName()).append(", ").append(profession.value().name());
		InspectReport report = new InspectReport().header(title);
		Employment employment = Contracts.employment(villager);
		if (employment != null) {
			ServerPlayer employer = level.getServer().getPlayerList().getPlayer(employment.employer());
			Component name = employer != null ? employer.getDisplayName() : Component.literal(employment.employer().toString());
			report.line(ServerText.tr("fairtrade.inspect.hired", name).withStyle(ChatFormatting.AQUA));
		}

		if (villager.isBaby() || profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
			report.line(ServerText.tr("fairtrade.inspect.does_not_trade").withStyle(ChatFormatting.GRAY));
			return new Result(true, report.lines(), null);
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, freshShop);
		TraderAssessment assessment = StateResolver.resolve(inspection.facts(), config.pricingSettings());
		report.state(assessment, TradeController.experienceMultiplier(assessment, config)).rivals(villager, level, assessment, config).laws(villager, level, config).leisure(villager, config)
			.calendar(villager, level, config)
			.market(villager, level, config)
			.facts(inspection, config);
		Component union = Union.villagerLine(villager, level);
		if (union != null) {
			report.line(union);
		}

		villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
			.filter(site -> site.dimension().equals(level.dimension()))
			.ifPresent(site -> jobSite(report, level, site.pos()));
		if (inspection.shop() != null) {
			report.shop(inspection.shop());
			protectedDecor(report, level, inspection.shop());
			making(report, level, villager);
			Component order = Orders.report(level, villager);
			if (order != null) {
				report.line(order);
			}
		}

		return new Result(true, report.lines(), inspection.shop());
	}

	/**
	 * What the villager can't make in its shop as it stands, and what comes out worse: "can't make an iron sword:
	 * there's no forge I can get to". Offers that take the same round are looked at once.
	 */
	private static void making(InspectReport report, ServerLevel level, Villager villager) {
		if (!Crafting.enabled() || !ConfigManager.get().crafting.stationsMatter || !villager.onGround()) {
			return;
		}

		Map<List<WorkSteps.Step>, Crafting.Lacks> rounds = new HashMap<>();
		Set<Item> seen = new HashSet<>();
		for (MerchantOffer offer : villager.getOffers()) {
			Item item = offer.getResult().getItem();
			if (Markets.isPurchase(offer) || !seen.add(item)) {
				continue;
			}

			List<WorkSteps.Step> round = WorkSteps.of(WorkRoutine.professionOf(villager), item);
			Crafting.Lacks lacks = rounds.computeIfAbsent(round, steps -> Crafting.lacks(level, villager, item));
			Component name = offer.getResult().getHoverName();
			if (lacks.key() != null) {
				report.line(ServerText.tr("fairtrade.inspect.cannot_make", name, Crafting.need(lacks.key())).withStyle(ChatFormatting.RED));
			} else if (!lacks.flaws().isEmpty()) {
				Component flaws = ComponentUtils.formatList(lacks.flaws(), Component.literal(", "),
					flaw -> ServerText.tr("fairtrade.crafting.flaw." + flaw.flaw()));
				report.line(ServerText.tr("fairtrade.inspect.makes_worse", name, flaws).withStyle(ChatFormatting.GOLD));
			}
		}
	}

	/** Who owns the shop at this workstation, and whether the ledger bound a villager to it. */
	private static void jobSite(InspectReport report, ServerLevel level, BlockPos pos) {
		JobSite site = JobSites.get(level, pos);
		if (site == null) {
			return;
		}

		if (site.owner().isPresent()) {
			report.line(ServerText.tr("fairtrade.inspect.shop_owner", site.ownerName()));
		}

		if (site.bound().isPresent()) {
			report.line(ServerText.tr("fairtrade.inspect.bound").withStyle(ChatFormatting.GRAY));
		}
	}

	/** Workstations this shop counts as decoration: villagers leave them alone. */
	private static void protectedDecor(InspectReport report, ServerLevel level, ShopEvaluation shop) {
		int count = DecorProtection.protectedIn(level, shop);
		if (count > 0) {
			report.line(ServerText.tr("fairtrade.inspect.protected_decor", count).withStyle(ChatFormatting.GRAY));
		}
	}

	public static Result inspectBlock(ServerLevel level, BlockPos pos) {
		Optional<Holder<PoiType>> poiType = level.getPoiManager().getType(pos);
		if (poiType.isEmpty() || !poiType.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE)) {
			return Result.failure(ServerText.tr("fairtrade.inspect.not_workstation"));
		}

		Villager owner = Workstations.findOwner(level, pos);
		Optional<Holder<VillagerProfession>> profession = owner != null
			? Optional.of(owner.getVillagerData().profession())
			: Workstations.professionFor(poiType.get());
		if (profession.isEmpty()) {
			return Result.failure(ServerText.tr("fairtrade.inspect.not_workstation"));
		}

		Component title = Component.empty().append(level.getBlockState(pos).getBlock().getName()).append(", ").append(profession.get().value().name());
		InspectReport report = new InspectReport().header(title);
		ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, pos, profession.get(), true);
		if (owner != null) {
			FairTradeConfig config = ConfigManager.get();
			TraderAssessment assessment = StateResolver.resolve(TraderInspector.inspect(owner, level, config, false).facts(), config.pricingSettings());
			report.line(ServerText.tr("fairtrade.inspect.owner", owner.getDisplayName(), InspectReport.stateName(assessment.primary())));
		} else {
			report.line(ServerText.tr("fairtrade.inspect.no_owner").withStyle(ChatFormatting.GRAY));
			DecorProtection.decorOf(level, pos).ifPresent(anchor -> report.line(
				ServerText.tr("fairtrade.inspect.decor_of", anchor.getX(), anchor.getY(), anchor.getZ()).withStyle(ChatFormatting.YELLOW)));
		}

		jobSite(report, level, pos);
		report.shop(shop);
		if (owner != null) {
			protectedDecor(report, level, shop);
		}

		if (LedgerBinding.enabled() && ConfigManager.get().messages.tips) {
			report.line(ServerText.tr("fairtrade.inspect.bind_tip").withStyle(ChatFormatting.DARK_GRAY));
		}

		return new Result(true, report.lines(), shop);
	}

	private static @Nullable Entity lookedAtEntity(ServerPlayer player, HitResult blockHit) {
		Vec3 eye = player.getEyePosition();
		Vec3 view = player.getViewVector(1.0F);
		Vec3 end = eye.add(view.scale(LOOK_RANGE));
		double maxDistanceSqr = blockHit.getType() == HitResult.Type.MISS
			? LOOK_RANGE * LOOK_RANGE
			: eye.distanceToSqr(blockHit.getLocation());
		AABB searchBox = player.getBoundingBox().expandTowards(view.scale(LOOK_RANGE)).inflate(1.0);
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(
			player, eye, end, searchBox, entity -> entity instanceof AbstractVillager && !entity.isSpectator(), maxDistanceSqr
		);
		return hit == null ? null : hit.getEntity();
	}
}
