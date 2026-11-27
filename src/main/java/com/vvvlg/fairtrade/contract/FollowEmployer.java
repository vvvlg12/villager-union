package com.vvvlg.fairtrade.contract;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.debug.ModProfiler;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Part of the villager's core activity, so it runs whatever the schedule says. Does nothing unless the villager is
 * hired. A hired villager walks after its employer and teleports next to them when left too far behind, the way a
 * tamed wolf does.
 * <p>
 * Vanilla's own job search keeps running: AcquirePoi picks a free workstation (priority 6), GoToPotentialJobSite
 * walks there (7) and AssignProfessionFromJobSite claims it (10), all in one tick when the villager already stands
 * next to it. This behavior runs in between (9): a picked workstation the contract doesn't allow is released before
 * it can be claimed. Allowed is a job site within {@link #CLAIM_RADIUS} of the employer that isn't the one the
 * villager left when hired; claiming it fulfils the contract.
 */
public final class FollowEmployer {
	/** Priority in the core package: after the job search picks a site (6-8), before it is claimed (10). */
	public static final int PRIORITY = 9;
	/** A free job site this close to the employer may be taken, which ends the contract. */
	public static final double CLAIM_RADIUS = 8.0;
	private static final int FOLLOW_INTERVAL = 5;
	/** Ticks between refreshes of the time the employer was last seen (a minute): it is saved data, so not every tick. */
	private static final long SEEN_INTERVAL = 1200L;
	/** Start walking after the employer beyond this distance. */
	private static final double FOLLOW_DISTANCE = 4.0;
	/** Stop this close to the employer. */
	private static final int CLOSE_ENOUGH = 2;

	private FollowEmployer() {
	}

	public static OneShot<Villager> create(float speedModifier) {
		return BehaviorBuilder.create(i -> i.group(
				i.registered(MemoryModuleType.WALK_TARGET),
				i.registered(MemoryModuleType.LOOK_TARGET),
				i.registered(MemoryModuleType.JOB_SITE),
				i.registered(MemoryModuleType.POTENTIAL_JOB_SITE)
			)
			.apply(i, (walkTarget, lookTarget, jobSite, potentialJobSite) -> (level, villager, timestamp) -> ModProfiler.time(ModProfiler.Section.FOLLOW_EMPLOYER, () -> {
				// Villagers without a contract have no attachments at all: this is a null check.
				Employment employment = Contracts.employment(villager);
				FairTradeConfig config = ConfigManager.get();
				if (employment == null || !config.enabled || !config.features.contract) {
					return false;
				}

				ServerPlayer employer = level.getServer().getPlayerList().getPlayer(employment.employer());
				boolean present = employer != null && employer.level() == level && employer.isAlive() && !employer.isSpectator();

				// An employer who never comes back must not keep the villager jobless for good.
				long now = level.getGameTime();
				if (present ? now - employment.lastSeen() >= SEEN_INTERVAL : employment.lastSeen() == 0) {
					employment = employment.seenAt(now);
					Contracts.EMPLOYMENT.set(villager, employment);
				} else if (!present && employment.lapsed(now, config.contract.absentDays)) {
					FairTrade.debug("contract of {} lapsed: its employer has been away", villager);
					Contracts.end(villager);
					return false;
				}

				// Claimed last tick (only allowed sites get that far), or some other way: check it anyway.
				Optional<GlobalPos> claimed = i.tryGet(jobSite);
				if (claimed.isPresent()) {
					if (present && mayClaim(claimed.get(), employment, employer, level)) {
						Contracts.fulfil(villager, level, employment);
					} else {
						handBack(villager, level, employment);
					}

					return true;
				}

				Optional<GlobalPos> potential = i.tryGet(potentialJobSite);
				if (potential.isPresent() && !(present && mayClaim(potential.get(), employment, employer, level))) {
					// Same cleanup as GoToPotentialJobSite#stop: give the ticket back, forget the site.
					villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
					villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
					villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
					potential = Optional.empty();
				}

				// Wait for an absent employer; let vanilla walk to a job site next to a present one.
				if (!present || potential.isPresent() || (timestamp + villager.getId()) % FOLLOW_INTERVAL != 0) {
					return false;
				}

				double distance = villager.distanceTo(employer);
				if (distance > config.contract.teleportDistance) {
					if (!villager.isPassenger() && !villager.isLeashed()) {
						teleportNear(villager, employer);
					}

					return true;
				}

				if (distance > FOLLOW_DISTANCE && !isFollowing(i.tryGet(walkTarget), employer)) {
					walkTarget.set(new WalkTarget(new EntityTracker(employer, false), speedModifier, CLOSE_ENOUGH));
					lookTarget.set(new EntityTracker(employer, true));
				}

				return true;
			})));
	}

	private static boolean mayClaim(GlobalPos site, Employment employment, ServerPlayer employer, ServerLevel level) {
		return site.dimension().equals(level.dimension())
			&& employment.formerJobSite().map(former -> !former.equals(site)).orElse(true)
			&& site.pos().distToCenterSqr(employer.position()) <= CLAIM_RADIUS * CLAIM_RADIUS;
	}

	/**
	 * Undoes a claim the contract doesn't allow: the workstation is released, and if claiming it gave an unemployed
	 * villager a profession, that is undone too (with a changed profession vanilla drops the offers, as always).
	 */
	private static void handBack(Villager villager, ServerLevel level, Employment employment) {
		// Release while the profession still matches the workstation: releasePoi checks that.
		villager.releasePoi(MemoryModuleType.JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
		if (!villager.getVillagerData().profession().is(employment.profession())) {
			villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), employment.profession()));
			villager.refreshBrain(level);
		}
	}

	private static boolean isFollowing(Optional<WalkTarget> target, ServerPlayer employer) {
		return target.map(t -> t.getTarget() instanceof EntityTracker tracker && tracker.getEntity() == employer).orElse(false);
	}

	/** Same spot search as TamableAnimal#teleportToAroundBlockPos: 2-3 blocks from the employer, on solid ground. */
	private static void teleportNear(Villager villager, ServerPlayer employer) {
		if (villager.isSleeping()) {
			villager.stopSleeping();
		}

		BlockPos center = employer.blockPosition();
		RandomSource random = villager.getRandom();
		for (int attempt = 0; attempt < 10; attempt++) {
			int dx = random.nextIntBetweenInclusive(-3, 3);
			int dz = random.nextIntBetweenInclusive(-3, 3);
			if (Math.abs(dx) < 2 && Math.abs(dz) < 2) {
				continue;
			}

			BlockPos pos = center.offset(dx, random.nextIntBetweenInclusive(-1, 1), dz);
			if (canTeleportTo(villager, pos)) {
				villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, villager.getYRot(), villager.getXRot());
				villager.getNavigation().stop();
				villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
				return;
			}
		}
	}

	private static boolean canTeleportTo(Villager villager, BlockPos pos) {
		if (WalkNodeEvaluator.getPathTypeStatic(villager, pos) != PathType.WALKABLE) {
			return false;
		}

		if (villager.level().getBlockState(pos.below()).getBlock() instanceof LeavesBlock) {
			return false;
		}

		BlockPos delta = pos.subtract(villager.blockPosition());
		return villager.level().noCollision(villager, villager.getBoundingBox().move(delta));
	}
}
