package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.contract.Contracts;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityMixin {
	// Boats and minecarts pick up mobs through startRiding(vehicle), which asks canRide unless forced.
	// A hired villager walks: it can't be shoved into a boat on the way (commands still force it).
	@Inject(method = "canRide", at = @At("HEAD"), cancellable = true)
	private void fairtrade$hiredVillagersWalk(Entity vehicle, CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof Villager villager && Contracts.isHired(villager)) {
			cir.setReturnValue(false);
		}
	}
}
