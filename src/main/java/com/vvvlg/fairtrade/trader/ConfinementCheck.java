package com.vvvlg.fairtrade.trader;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.ArrayDeque;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Bounded flood fill over the cells a mob could stand in, using vanilla's own path type classification,
 * so doors, fences, carpets, lava and so on are judged the same way the mob's pathfinding judges them.
 */
public final class ConfinementCheck {
	/** Try the same level first, then a step up, then a step down. */
	private static final int[] STEPS = {0, 1, -1};

	private ConfinementCheck() {
	}

	public static boolean isConfined(Mob mob, int minFreeArea, int nodeLimit) {
		return countStandableCells(mob, minFreeArea, nodeLimit) < minFreeArea;
	}

	/**
	 * Number of standing cells reachable from the mob's position, counting its own cell.
	 * Stops early once {@code stopAt} cells are found or {@code nodeLimit} candidates were examined.
	 */
	public static int countStandableCells(Mob mob, int stopAt, int nodeLimit) {
		return standableCells(mob, stopAt, nodeLimit).size();
	}

	/**
	 * The standing cells reachable from the mob's position (as {@link BlockPos#asLong}), its own included; at most
	 * {@code stopAt} of them, from {@code nodeLimit} candidates at most.
	 */
	public static LongSet standableCells(Mob mob, int stopAt, int nodeLimit) {
		PathfindingContext context = new PathfindingContext(mob.level(), mob);
		boolean canOpenDoors = mob.getNavigation().getNodeEvaluator().canOpenDoors();
		BlockPos start = mob.blockPosition();

		LongSet visited = new LongOpenHashSet();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		visited.add(start.asLong());
		queue.add(start);
		int found = 1;
		int examined = 0;

		while (!queue.isEmpty() && found < stopAt && examined < nodeLimit) {
			BlockPos current = queue.poll();
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				for (int step : STEPS) {
					BlockPos candidate = current.offset(direction.getStepX(), step, direction.getStepZ());
					if (visited.contains(candidate.asLong())) {
						break;
					}

					examined++;
					if (isStandable(context, mob, candidate, canOpenDoors)) {
						visited.add(candidate.asLong());
						queue.add(candidate);
						found++;
						break;
					}
				}
			}
		}

		return visited;
	}

	/** Whether the mob could stand in the cell: on something, with room for its feet and head. */
	public static boolean isStandable(Mob mob, BlockPos pos) {
		return isStandable(new PathfindingContext(mob.level(), mob), mob, pos, mob.getNavigation().getNodeEvaluator().canOpenDoors());
	}

	private static boolean isStandable(PathfindingContext context, Mob mob, BlockPos pos, boolean canOpenDoors) {
		PathType feet = WalkNodeEvaluator.getPathTypeStatic(context, pos.mutable());
		// OPEN here means air above air: the mob would fall, not stand.
		if (feet == PathType.OPEN || !isPassable(mob, feet, canOpenDoors)) {
			return false;
		}

		PathType head = context.getPathTypeFromState(pos.getX(), pos.getY() + 1, pos.getZ());
		return isPassable(mob, head, canOpenDoors);
	}

	private static boolean isPassable(Mob mob, PathType type, boolean canOpenDoors) {
		if (type == PathType.DOOR_WOOD_CLOSED) {
			return canOpenDoors;
		}

		return mob.getPathfindingMalus(type) >= 0.0F;
	}
}
