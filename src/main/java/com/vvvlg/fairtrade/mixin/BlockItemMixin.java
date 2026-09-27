package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.jobsite.JobSites;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
	// Whoever places a workstation owns the shop around it. placeBlock gets the context with the final position.
	@Inject(method = "placeBlock", at = @At("RETURN"))
	private void fairtrade$rememberWhoPlaced(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> cir) {
		if (cir.getReturnValueZ() && context.getPlayer() instanceof ServerPlayer player && context.getLevel() instanceof ServerLevel level) {
			JobSites.placed(level, context.getClickedPos(), player);
		}
	}
}
