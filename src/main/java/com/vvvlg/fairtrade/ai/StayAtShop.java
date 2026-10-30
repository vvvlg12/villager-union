package com.vvvlg.fairtrade.ai;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.ShopSigns;
import com.vvvlg.fairtrade.content.Showcases;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Part of the WORK activity: a villager whose shop has a place behind the counter (see {@link Counter}) walks
 * there and stays; one with a valid shop without such a place that wandered beyond the at-shop radius walks back
 * to its workstation. It only steps in while no other behavior has a walk target, so vanilla work (restocking
 * at the workstation, farmers harvesting) keeps priority, and unlike vanilla's SetWalkTargetFromBlockMemory it
 * never gives up the job site when the way back is blocked.
 */
public final class StayAtShop {
	/** Each villager checks once per second, spread over ticks by entity id. */
	private static final int CHECK_INTERVAL = 20;
	/** After a failed path, leave the villager alone for 10 seconds. */
	private static final long UNREACHABLE_BACKOFF = 200L;
	/** Every 20 seconds a villager at work wakes the shop signs round its workstation that the world put up. */
	private static final int WAKE_SIGNS_INTERVAL = 400;

	private StayAtShop() {
	}

	public static OneShot<Villager> create(float speedModifier) {
		return BehaviorBuilder.create(i -> i.group(
				i.absent(MemoryModuleType.WALK_TARGET),
				i.present(MemoryModuleType.JOB_SITE),
				i.registered(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)
			)
			.apply(i, (walkTarget, jobSite, cantReachSince) -> (level, villager, timestamp) -> ModProfiler.time(ModProfiler.Section.STAY_AT_SHOP, () -> {
				if ((timestamp + villager.getId()) % WAKE_SIGNS_INTERVAL == 0 && i.<GlobalPos>get(jobSite).dimension().equals(level.dimension())) {
					ShopSigns.wake(level, i.<GlobalPos>get(jobSite).pos());
				}

				if ((timestamp + villager.getId()) % CHECK_INTERVAL != 0) {
					return false;
				}

				FairTradeConfig config = ConfigManager.get();
				// On its way to lay out or pack its showcase's goods: the counter waits.
				if (Showcases.onErrand(villager, timestamp)) {
					return false;
				}

				if (!config.enabled || !config.features.stayAtShop) {
					return false;
				}

				// A shop with a place behind the counter: the villager stands there, not just somewhere near.
				Optional<BlockPos> spot = Counter.spotOf(villager, level, timestamp);
				if (spot.isPresent()) {
					if (Counter.isAt(villager, spot.get())) {
						return false;
					}

					walkTarget.set(new WalkTarget(spot.get(), speedModifier, 0));
					return true;
				}

				GlobalPos site = i.get(jobSite);
				double radius = config.detection.atShopRadius;
				if (!site.dimension().equals(level.dimension()) || site.pos().distToCenterSqr(villager.position()) <= radius * radius) {
					return false;
				}

				Optional<Long> unreachableSince = i.tryGet(cantReachSince);
				if (unreachableSince.isPresent() && timestamp - unreachableSince.get() < UNREACHABLE_BACKOFF) {
					return false;
				}

				Holder<VillagerProfession> profession = villager.getVillagerData().profession();
				if (config.stayAtShop.ignoredProfessions.contains(ShopRuleManager.professionId(profession).toString())) {
					return false;
				}

				if (ShopRegistry.INSTANCE.get(level, site.pos(), profession, false).tier() < 1) {
					return false;
				}

				walkTarget.set(new WalkTarget(site.pos(), speedModifier, 1));
				return true;
			})));
	}
}
