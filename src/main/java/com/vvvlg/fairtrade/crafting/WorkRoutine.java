package com.vvvlg.fairtrade.crafting;

import com.google.common.collect.ImmutableMap;
import com.vvvlg.fairtrade.config.ConfigManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Part of the WORK activity: while a villager makes something (see {@link Crafting}) and a player is near enough to
 * see it, it goes round the stations of its trade ({@link WorkSteps}), holds what it works on and makes the sounds
 * of the work, over and over until the thing is made. It holds its walk target all the while, so the other work
 * behaviors (strolls, standing behind the counter) leave it alone. Only looks: the making itself goes on in
 * {@link Crafting#tick} whether anyone watches or not.
 */
public final class WorkRoutine extends Behavior<Villager> {
	/** How far from its workstation a villager looks for its stations. */
	private static final int REACH = 6;
	private static final int HEIGHT = 2;
	/** Nobody to watch farther away than this: the villager just stands at its counter. */
	private static final double WATCHED_WITHIN = 48.0;
	/** A station it can't get to in this long is skipped. */
	private static final int WALK_TICKS = 200;
	private static final float SPEED = 0.5F;

	private final List<Planned> plan = new ArrayList<>();
	private int step;
	private boolean arrived;
	private int ticks;

	/** A step with the station found for it in this shop. */
	private record Planned(WorkSteps.Step step, BlockPos station, BlockPos stand) {
	}

	public WorkRoutine() {
		super(ImmutableMap.of(
			MemoryModuleType.JOB_SITE, MemoryStatus.VALUE_PRESENT,
			MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED,
			MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED
		), 20 * 60 * 30);
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		return (level.getGameTime() + villager.getId()) % 20 == 0 && this.wanted(level, villager) && this.planFor(level, villager);
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long timestamp) {
		return (timestamp + villager.getId()) % 20 != 0 || this.wanted(level, villager);
	}

	/** Making something, not trading, working at its shop, and somebody near enough to see it. */
	private boolean wanted(ServerLevel level, Villager villager) {
		return Crafting.enabled() && ConfigManager.get().crafting.animations && !Crafting.jobs(villager).isEmpty()
			&& villager.getTradingPlayer() == null && level.hasNearbyAlivePlayer(villager.getX(), villager.getY(), villager.getZ(), WATCHED_WITHIN)
			&& Crafting.working(villager, level);
	}

	/** Finds the stations of the villager's steps around its workstation; false if there is nowhere to work. */
	private boolean planFor(ServerLevel level, Villager villager) {
		this.plan.clear();
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (site.isEmpty() || !site.get().dimension().equals(level.dimension())) {
			return false;
		}

		BlockPos workstation = site.get().pos();
		String profession = villager.getVillagerData().profession().unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		for (WorkSteps.Step step : WorkSteps.of(profession)) {
			BlockPos station = step.station() == null ? workstation : this.nearest(level, workstation, villager.blockPosition(), step);
			BlockPos stand = station != null ? standBy(level, station) : null;
			if (stand != null) {
				this.plan.add(new Planned(step, station, stand));
			}
		}

		return !this.plan.isEmpty();
	}

	private @Nullable BlockPos nearest(ServerLevel level, BlockPos workstation, BlockPos from, WorkSteps.Step step) {
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		for (BlockPos pos : BlockPos.betweenClosed(workstation.offset(-REACH, -HEIGHT, -REACH), workstation.offset(REACH, HEIGHT, REACH))) {
			BlockState state = level.getBlockState(pos);
			if (step.station().test(state)) {
				double distance = pos.distSqr(from);
				if (distance < bestDistance) {
					best = pos.immutable();
					bestDistance = distance;
				}
			}
		}

		return best;
	}

	/** A free cell beside the station, with ground under it and room for a villager, where it can stand to work. */
	private static @Nullable BlockPos standBy(ServerLevel level, BlockPos station) {
		for (int dy : new int[] {0, -1, 1}) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos stand = station.relative(side).above(dy);
				if (level.getBlockState(stand).getCollisionShape(level, stand).isEmpty()
					&& level.getBlockState(stand.above()).getCollisionShape(level, stand.above()).isEmpty()
					&& level.getFluidState(stand).isEmpty()
					&& level.getBlockState(stand.below()).isFaceSturdy(level, stand.below(), Direction.UP)) {
					return stand;
				}
			}
		}

		return null;
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long timestamp) {
		// Whatever it works on stays with it if it dies.
		villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
		this.step = 0;
		this.begin(villager);
	}

	private void begin(Villager villager) {
		this.arrived = false;
		this.ticks = 0;
		Planned planned = this.plan.get(this.step);
		villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(planned.stand(), SPEED, 0));
		villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(planned.station()));
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long timestamp) {
		Planned planned = this.plan.get(this.step);
		villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(planned.station()));
		if (!this.arrived) {
			if (villager.position().distanceToSqr(Vec3.atBottomCenterOf(planned.stand())) < 0.8) {
				this.arrived = true;
				this.ticks = 0;
				if (planned.step().holds() != null) {
					hold(villager, new ItemStack(planned.step().holds()));
				}
			} else if (++this.ticks > WALK_TICKS) {
				this.next(villager);
				return;
			}

			// Kept set: while it is there, other behaviors don't send it elsewhere.
			villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(planned.stand(), SPEED, 0));
			return;
		}

		villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(planned.stand(), SPEED, 0));
		planned.step().effect().play(level, villager, planned.station(), this.ticks);
		if (++this.ticks >= planned.step().ticks()) {
			if (planned.step().makesResult()) {
				hold(villager, result(villager));
			}

			this.next(villager);
		}
	}

	private void next(Villager villager) {
		this.step = (this.step + 1) % this.plan.size();
		this.begin(villager);
	}

	/** What the villager is making: the goods of the offer it works on. */
	private static ItemStack result(Villager villager) {
		List<CraftingState.Job> jobs = Crafting.jobs(villager);
		MerchantOffers offers = villager.getOffers();
		if (jobs.isEmpty() || jobs.getFirst().offer() >= offers.size()) {
			return ItemStack.EMPTY;
		}

		return offers.get(jobs.getFirst().offer()).getResult().copy();
	}

	private static void hold(Villager villager, ItemStack stack) {
		villager.setItemSlot(EquipmentSlot.MAINHAND, stack);
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long timestamp) {
		if (villager.getTradingPlayer() == null) {
			hold(villager, ItemStack.EMPTY);
		}

		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
	}
}
