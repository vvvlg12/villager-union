package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.calendar.BellSignal;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The bell's server tick tells its comparators when its village's day changes phase (see {@link BellSignal}). */
@Mixin(BellBlockEntity.class)
public abstract class BellBlockEntityMixin {
	@Inject(method = "serverTick", at = @At("HEAD"))
	private static void fairtrade$tellComparators(Level level, BlockPos pos, BlockState state, BellBlockEntity entity, CallbackInfo ci) {
		BellSignal.tick(level, pos, state);
	}
}
