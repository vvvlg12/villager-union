package com.vvvlg.fairtrade.calendar;

import com.google.common.collect.ImmutableMap;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.union.RallyBehavior;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Part of the villager's meeting activity, which the schedule gives it in the working hours of a market day (see
 * {@code Laws}): it takes a place in a ring round the bell, a little wider than a rally's, and stands there to trade,
 * looking at a player close by, or else at the bell. Vanilla's meeting behaviors (chats, strolls) wait meanwhile
 * ({@link NotAtMarket}).
 */
public final class MarketBehavior extends Behavior<Villager> {
	/** Priority in the meeting package: before vanilla's walk to the bell and its chats. */
	public static final int PRIORITY = 1;
	private static final float SPEED = 0.5F;
	/** The ring of stalls round the bell, in blocks: wider than a rally's, so the villagers don't block each other. */
	private static final int RING = 6;
	/** Heights tried for a place, up and down from the bell's. */
	private static final int CLIMB = 2;
	/** A player this close gets looked at. */
	private static final double WATCH_RANGE = 8.0;
	/** Close enough to its place to stand. */
	private static final double ARRIVED = 1.5;
	/** Ticks to get to its place; after that it trades where it stands. */
	private static final int WALK_TICKS = 20 * 40;

	private @Nullable BlockPos place;
	private int ticks;

	public MarketBehavior() {
		super(ImmutableMap.of(
			MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED,
			MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED
		), 20 * 60 * 60);
	}

	/** At the market now: a market day's working hours, at its village's bell. */
	static boolean atMarket(ServerLevel level, Villager villager) {
		return Laws.marketHours(villager, level) && Laws.bellOf(villager, level) != null;
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		return atMarket(level, villager) && villager.getTradingPlayer() == null;
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long timestamp) {
		return atMarket(level, villager);
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long timestamp) {
		BlockPos bell = Laws.bellOf(villager, level);
		this.place = bell != null ? RallyBehavior.placeNear(villager, bell, RING, RallyBehavior.startAngle(villager), CLIMB) : null;
		this.ticks = 0;
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long timestamp) {
		this.ticks++;
		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null || this.place == null || villager.getTradingPlayer() != null) {
			return;
		}

		boolean arrived = villager.position().closerThan(Vec3.atBottomCenterOf(this.place), ARRIVED);
		if (!arrived && this.ticks < WALK_TICKS) {
			if (!villager.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET)) {
				villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(this.place, SPEED, 0));
			}

			return;
		}

		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		Player watched = level.getNearestPlayer(villager, WATCH_RANGE);
		if (watched != null && !watched.isSpectator()) {
			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(watched, true));
		} else {
			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(bell));
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long timestamp) {
		this.place = null;
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
	}
}
