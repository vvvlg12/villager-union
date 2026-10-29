package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/** Collects the facts about a trader that decide its state. */
public final class TraderInspector {
	private TraderInspector() {
	}

	/**
	 * @param anchor     the villager's job site in the current dimension, or null
	 * @param shop       evaluation of that job site, or null without one
	 * @param distance   distance from the villager to the anchor center, or +infinity
	 * @param scheduled  activity the villager's schedule asks for right now
	 */
	public record Inspection(TraderFacts facts, @Nullable BlockPos anchor, @Nullable ShopEvaluation shop, double distance, Activity scheduled) {
	}

	/**
	 * @param freshShop re-evaluate the shop even if a cached evaluation is still valid
	 */
	public static Inspection inspect(Villager villager, ServerLevel level, FairTradeConfig config, boolean freshShop) {
		boolean inVehicle = villager.isPassenger();
		boolean confined = !inVehicle && isConfined(villager, config);

		Optional<GlobalPos> jobSite = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		BlockPos anchor = jobSite
			.filter(pos -> pos.dimension().equals(level.dimension()))
			.map(GlobalPos::pos)
			.orElse(null);

		ShopEvaluation shop = null;
		double distance = Double.POSITIVE_INFINITY;
		if (anchor != null) {
			shop = ShopRegistry.INSTANCE.get(level, anchor, villager.getVillagerData().profession(), freshShop);
			distance = Math.sqrt(villager.position().distanceToSqr(Vec3.atCenterOf(anchor)));
		}

		boolean hasShop = shop != null && shop.tier() >= 1;
		Activity scheduled = Laws.scheduledActivity(villager, level);
		// On a market day the working hours are spent at the bell: there the villager is at its shop too.
		boolean market = Laws.marketHours(villager, level);
		boolean workHours = scheduled == Activity.WORK || market;
		// A villager going round the stations of its trade is at its shop, the far ones too (a library's back wall).
		boolean atShop = distance <= config.detection.atShopRadius || WorkRoutine.atWork(villager) && distance <= Crafting.WORKPLACE
			|| market && Laws.atMarket(villager, level);

		int tier = hasShop ? shop.tier() : 0;
		int pricedTier = hasShop && !config.pricing.villageHouseDiscount ? shop.score().earnedTier() : tier;
		TraderFacts facts = new TraderFacts(inVehicle, confined, hasShop, tier, workHours, atShop, pricedTier);
		return new Inspection(facts, anchor, shop, distance, scheduled);
	}

	/** Facts for a wandering trader: no shop, no schedule, only vehicle and confinement. */
	public static TraderFacts inspectWanderer(Mob trader, FairTradeConfig config) {
		boolean inVehicle = trader.isPassenger();
		return TraderFacts.wanderer(inVehicle, !inVehicle && isConfined(trader, config));
	}

	private static boolean isConfined(Mob mob, FairTradeConfig config) {
		return ConfinementCheck.isConfined(mob, config.detection.minFreeArea, config.detection.floodFillLimit);
	}
}
