package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.laws.BellMemory;

import java.util.List;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * A bell's drops: the bell item remembers the village (see {@link BellMemory}). Every way a block drops goes through
 * here, a player's pick and an explosion alike; the bell doesn't have drops of its own.
 */
@Mixin(BlockBehaviour.class)
public abstract class BlockDropsMixin {
	@Inject(method = "getDrops", at = @At("RETURN"))
	private void fairtrade$bellRemembersVillage(BlockState state, LootParams.Builder params, CallbackInfoReturnable<List<ItemStack>> cir) {
		if (state.is(Blocks.BELL)) {
			BellMemory.dropped(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY), params.getLevel(), cir.getReturnValue());
		}
	}
}
