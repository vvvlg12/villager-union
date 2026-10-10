package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.laws.BellProtection;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.Level;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(WitherBoss.class)
public abstract class WitherBossMixin {
	// customServerAiStep: a hurt wither breaks every block around it that canDestroy allows, through this call.
	// (1.21.1 calls it on the entity's Level; 26.x has a ServerLevel in hand.)
	@WrapOperation(
		method = "customServerAiStep",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"
		)
	)
	private boolean fairtrade$spareOwnedBells(Level level, BlockPos pos, boolean drop, Entity breaker, Operation<Boolean> original) {
		if (BellProtection.isProtected(level, pos, level.getBlockState(pos))) {
			return false;
		}

		return original.call(level, pos, drop, breaker);
	}
}
