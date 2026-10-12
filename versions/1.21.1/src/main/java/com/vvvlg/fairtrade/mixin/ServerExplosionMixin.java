package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.laws.BellProtection;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** On 1.21.1 explosions are the one Explosion class (26.x split off ServerExplosion); the same decision point. */
@Mixin(Explosion.class)
public abstract class ServerExplosionMixin {
	// explode: the only shouldBlockExplode call decides every block the explosion destroys, whatever the calculator
	// (creeper, TNT, bed, respawn anchor, wither skull).
	@WrapOperation(
		method = "explode",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/level/ExplosionDamageCalculator;shouldBlockExplode(Lnet/minecraft/world/level/Explosion;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;F)Z"
		)
	)
	private boolean fairtrade$spareOwnedBells(ExplosionDamageCalculator calculator, Explosion explosion, BlockGetter level, BlockPos pos, BlockState state,
		float power, Operation<Boolean> original) {
		return original.call(calculator, explosion, level, pos, state, power) && !BellProtection.isProtected(level, pos, state);
	}
}
