package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.laws.BellLocks;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A kept bell, or the block it hangs on, makes no way under the blows of one it is kept from (see {@link BellLocks}). */
@Mixin(BlockBehaviour.BlockStateBase.class)
public abstract class DestroyProgressMixin {
	@Inject(method = "getDestroyProgress", at = @At("RETURN"), cancellable = true)
	private void fairtrade$holdKeptBells(Player player, BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
		if (cir.getReturnValueF() > 0.0F && BellLocks.holds(player, level, pos, (BlockState) (Object) this)) {
			cir.setReturnValue(0.0F);
		}
	}
}
