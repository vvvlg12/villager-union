package com.vvvlg.fairtrade.trader;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.ArrayDeque;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

/**
 * Bounded flood fill over the cells a mob could stand in, using vanilla's own path type classification,
 * so doors, fences, carpets, lava and so on are judged the same way the mob's pathfinding judges them. On top of it,
 * the mob's body has to fit: path types call a glass pane, iron bars or a chain "open" (they are not full blocks), and
 * a wall of them at face height would otherwise let a villager out that can't pass.
 */
public final class ConfinementCheck {
	/** Try the same level first, then a step up, then a step down. */
	private static final int[] STEPS = {0, 1, -1};
	/** Half the width of the body tested: a villager's (0.6) less a little, so a wall's own cell edge doesn't count. */
	private static final double HALF_WIDTH = 0.29;
	/** The body tested starts this far above the cell's floor: carpets, snow and a step's lower half don't count. */
	private static final double FEET_CLEARANCE = 0.55;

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
					if (isStandable(context, mob, candidate, canOpenDoors) && canMove(mob, current, direction, step)) {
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

	/**
	 * Whether the mob gets from its cell to the next one: a step up needs room for the jump over its head, a step down
	 * room to walk off the edge.
	 */
	private static boolean canMove(Mob mob, BlockPos from, Direction direction, int step) {
		if (step > 0) {
			return fits(mob, from.above());
		}

		return step == 0 || fits(mob, from.relative(direction));
	}

	/** Whether the mob's body (above its feet) has room in the cell: no block in the way, panes and bars included. */
	public static boolean fits(Mob mob, BlockPos pos) {
		return mob.level().noCollision(mob, body(mob, pos));
	}

	/** The middle of the mob's body standing in the cell, from just above its feet to the top of its head. */
	static AABB body(Mob mob, BlockPos pos) {
		double height = Math.max(1.0, mob.getBbHeight() - 0.01);
		return new AABB(pos.getX() + 0.5 - HALF_WIDTH, pos.getY() + FEET_CLEARANCE, pos.getZ() + 0.5 - HALF_WIDTH,
			pos.getX() + 0.5 + HALF_WIDTH, pos.getY() + height, pos.getZ() + 0.5 + HALF_WIDTH);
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
		if (!isPassable(mob, head, canOpenDoors)) {
			return false;
		}

		// A door is a way through, though the mob collides with it shut; anything else has to leave room for the body.
		return isDoor(feet) || isDoor(head) || fits(mob, pos);
	}

	private static boolean isDoor(PathType type) {
		return type == PathType.DOOR_WOOD_CLOSED || type == PathType.DOOR_OPEN;
	}

	private static boolean isPassable(Mob mob, PathType type, boolean canOpenDoors) {
		if (type == PathType.DOOR_WOOD_CLOSED) {
			return canOpenDoors;
		}

		return mob.getPathfindingMalus(type) >= 0.0F;
	}
}
