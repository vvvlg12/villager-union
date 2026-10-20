package com.vvvlg.fairtrade.ai;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;

import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Behind the counter: where a villager stands to work. Next to its workstation, on the side with a wall close
 * behind it, while the customers' side stays open. While a villager has such a place, vanilla's strolls around
 * the workstation (which put it on top of the workstation, in front of it, anywhere within a few blocks) don't
 * run, and {@link StayAtShop} walks it there. A workstation out in the open, or against a wall, has no such place,
 * and the villager works as in vanilla.
 */
public final class Counter {
	/** How far a wall may be behind the place; farther, and it is no counter but open floor. */
	private static final int MAX_RUN = 6;
	/** The place is looked for again this often, in case the shop was rebuilt. */
	private static final long RECHECK_TICKS = 100L;
	/** After failing to reach its place, the villager strolls as in vanilla for this long. */
	private static final long UNREACHABLE_BACKOFF = 200L;

	/** Not saved: found again after loading. */
	private static final Attachment<Cached> CACHE = Platform.INSTANCE.attachment(FairTrade.id("counter_spot"), null);

	private record Cached(BlockPos anchor, Optional<BlockPos> spot, long until) {
	}

	private Counter() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/** Where the villager stands to work, if its shop has such a place and it is to stand there now. */
	public static Optional<BlockPos> spotOf(Villager villager, ServerLevel level, long timestamp) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.features.stayAtShop || !config.stayAtShop.behindCounter
			|| config.stayAtShop.ignoredProfessions.contains(ShopRuleManager.professionId(villager.getVillagerData().profession()).toString())) {
			return Optional.empty();
		}

		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (site.isEmpty() || !site.get().dimension().equals(level.dimension())) {
			return Optional.empty();
		}

		Optional<Long> unreachableSince = villager.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
		if (unreachableSince.isPresent() && timestamp - unreachableSince.get() < UNREACHABLE_BACKOFF) {
			return Optional.empty();
		}

		BlockPos anchor = site.get().pos();
		long now = level.getGameTime();
		Cached cached = CACHE.get(villager);
		if (cached != null && cached.anchor().equals(anchor) && now < cached.until()) {
			return cached.spot();
		}

		Optional<BlockPos> spot = find(level, anchor);
		CACHE.set(villager, new Cached(anchor, spot, now + RECHECK_TICKS));
		return spot;
	}

	/**
	 * The place behind the workstation: of the free cells beside it, the one with a wall closest behind it. Ties go
	 * to the side with more room for customers in front of the workstation. A workstation on a counter has its
	 * places one lower, on the floor; the cells level with it are the counter's top, not for standing on.
	 */
	public static Optional<BlockPos> find(ServerLevel level, BlockPos anchor) {
		Optional<BlockPos> floor = find(level, anchor, -1);
		return floor.isPresent() ? floor : find(level, anchor, 0);
	}

	/** The place behind the workstation among the free cells beside it this many blocks higher. */
	private static Optional<BlockPos> find(ServerLevel level, BlockPos anchor, int dy) {
		BlockPos best = null;
		int bestBack = MAX_RUN;
		int bestFront = -1;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos spot = anchor.relative(side).above(dy);
			if (!standable(level, spot)) {
				continue;
			}

			int back = freeRun(level, spot, side);
			if (back >= MAX_RUN) {
				// Nothing behind: that's where the customers stand, or open air.
				continue;
			}

			int front = freeRun(level, anchor.relative(side.getOpposite()).atY(spot.getY()), side.getOpposite());
			if (back < bestBack || back == bestBack && front > bestFront) {
				best = spot;
				bestBack = back;
				bestFront = front;
			}
		}

		return Optional.ofNullable(best);
	}

	/** Whether the villager stands on its place. */
	public static boolean isAt(Villager villager, BlockPos spot) {
		double dx = villager.getX() - (spot.getX() + 0.5);
		double dz = villager.getZ() - (spot.getZ() + 0.5);
		return dx * dx + dz * dz < 0.5 * 0.5 && Math.abs(villager.getY() - spot.getY()) < 1.0;
	}

	/** Vanilla's stroll around the workstation, except for a villager with a place behind its counter. */
	public static OneShot<PathfinderMob> unlessBehind(OneShot<PathfinderMob> stroll) {
		return new OneShot<>() {
			@Override
			public boolean trigger(ServerLevel level, PathfinderMob body, long timestamp) {
				return !hasSpot(body, level, timestamp) && stroll.trigger(level, body, timestamp);
			}

			@Override
			public Set<MemoryModuleType<?>> getRequiredMemories() {
				return stroll.getRequiredMemories();
			}

			@Override
			public String debugString() {
				return "UnlessBehindCounter(" + stroll.debugString() + ")";
			}
		};
	}

	/** Vanilla's walk up to the workstation, except for a villager with a place behind its counter. */
	public static BehaviorControl<PathfinderMob> unlessBehind(BehaviorControl<PathfinderMob> stroll) {
		return new BehaviorControl<>() {
			@Override
			public Behavior.Status getStatus() {
				return stroll.getStatus();
			}

			@Override
			public Set<MemoryModuleType<?>> getRequiredMemories() {
				return stroll.getRequiredMemories();
			}

			@Override
			public boolean tryStart(ServerLevel level, PathfinderMob body, long timestamp) {
				return !hasSpot(body, level, timestamp) && stroll.tryStart(level, body, timestamp);
			}

			@Override
			public void tickOrStop(ServerLevel level, PathfinderMob body, long timestamp) {
				stroll.tickOrStop(level, body, timestamp);
			}

			@Override
			public void doStop(ServerLevel level, PathfinderMob body, long timestamp) {
				stroll.doStop(level, body, timestamp);
			}

			@Override
			public String debugString() {
				return "UnlessBehindCounter(" + stroll.debugString() + ")";
			}
		};
	}

	private static boolean hasSpot(PathfinderMob body, ServerLevel level, long timestamp) {
		return body instanceof Villager villager && spotOf(villager, level, timestamp).isPresent();
	}

	/** Room for a villager: nothing solid at its feet (a carpet is no obstacle) or head, something to stand on below. */
	private static boolean standable(ServerLevel level, BlockPos pos) {
		return low(level, pos) && empty(level, pos.above()) && !empty(level, pos.below());
	}

	/** Free cells, feet and head, from pos onwards in that direction, up to {@link #MAX_RUN}. */
	private static int freeRun(ServerLevel level, BlockPos pos, Direction direction) {
		for (int step = 1; step <= MAX_RUN; step++) {
			BlockPos cell = pos.relative(direction, step);
			if (!low(level, cell) || !empty(level, cell.above())) {
				return step - 1;
			}
		}

		return MAX_RUN;
	}

	private static boolean empty(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	/** Nothing in the cell a villager would bump into: empty, or a carpet, a snow layer, a pressure plate. */
	private static boolean low(ServerLevel level, BlockPos pos) {
		VoxelShape shape = level.getBlockState(pos).getCollisionShape(level, pos);
		return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.2;
	}
}
