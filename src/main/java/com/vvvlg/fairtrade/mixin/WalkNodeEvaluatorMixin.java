package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.ai.Gates;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WalkNodeEvaluator.class)
public abstract class WalkNodeEvaluatorMixin {
	// getPathTypeWithinMobBB: the type of each block the mob would occupy; a closed wooden door then becomes
	// WALKABLE_DOOR for a mob that opens doors. A closed gate a villager may open (Gates) is such a door to it; for
	// every other mob a gate stays a fence. The first getPathType call is that block's; the others check rails.
	@WrapOperation(
		method = "getPathTypeWithinMobBB",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/pathfinder/WalkNodeEvaluator;getPathType(Lnet/minecraft/world/level/pathfinder/PathfindingContext;III)Lnet/minecraft/world/level/pathfinder/PathType;",
			ordinal = 0
		)
	)
	private PathType fairtrade$gateAsDoor(WalkNodeEvaluator evaluator, PathfindingContext context, int x, int y, int z, Operation<PathType> original) {
		PathType type = original.call(evaluator, context, x, y, z);
		if (type == PathType.FENCE && Gates.passable(((NodeEvaluatorAccessor) evaluator).fairtrade$getMob(), context.level(), new BlockPos(x, y, z))) {
			return PathType.DOOR_WOOD_CLOSED;
		}

		return type;
	}
}
