package com.vvvlg.fairtrade.mixin;

import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Whether a furnace really burns fuel, so a fire a working villager lit for show goes out after it. */
@Mixin(AbstractFurnaceBlockEntity.class)
public interface FurnaceAccessor {
	@Accessor("litTimeRemaining")
	int fairtrade$litTimeRemaining();
}
