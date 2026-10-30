package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.calendar.BellSignal;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;

/**
 * A bell gives a comparator the phase of its village's day (see {@link BellSignal}). Vanilla's bell has no signal of
 * its own: these two are added to it and stand in for BlockBehaviour's.
 */
@Mixin(BellBlock.class)
public abstract class BellBlockMixin {
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return BellSignal.enabled();
	}

	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return BellSignal.phase(level, pos);
	}
}
