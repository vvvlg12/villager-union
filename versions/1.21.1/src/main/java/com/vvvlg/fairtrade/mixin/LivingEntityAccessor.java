package com.vvvlg.fairtrade.mixin;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 1.21.1 keeps who last hurt a living entity in protected fields (26.x has getters); only the 1.21.1 build lists this. */
@Mixin(LivingEntity.class)
public interface LivingEntityAccessor {
	@Accessor("lastHurtByPlayer")
	Player fairtrade$lastHurtByPlayer();

	@Accessor("lastHurtByPlayerTime")
	int fairtrade$lastHurtByPlayerTime();
}
