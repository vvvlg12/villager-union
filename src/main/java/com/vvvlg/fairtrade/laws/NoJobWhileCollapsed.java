package com.vvvlg.fairtrade.laws;

import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * A villager that collapsed and lost its job doesn't look for a new one until it has recovered, or it would claim
 * the workstation it just left right away. Core package, priority 9: after vanilla picks a potential job site
 * (6-8) and before it claims it (10).
 */
public final class NoJobWhileCollapsed {
	public static final int PRIORITY = 9;

	private NoJobWhileCollapsed() {
	}

	public static OneShot<Villager> create() {
		return BehaviorBuilder.create(i -> i.group(i.present(MemoryModuleType.POTENTIAL_JOB_SITE))
			.apply(i, potentialJobSite -> (level, villager, timestamp) -> {
				if (!Laws.fatigueApplies(villager) || !Laws.fatigue(villager).collapsed()) {
					return false;
				}

				// Same cleanup as GoToPotentialJobSite#stop: give the ticket back, forget the site.
				villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
				villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
				villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
				return true;
			}));
	}
}
