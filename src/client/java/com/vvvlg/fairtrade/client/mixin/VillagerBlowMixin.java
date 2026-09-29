package com.vvvlg.fairtrade.client.mixin;

import com.vvvlg.fairtrade.client.crafting.WorkBlows;
import com.vvvlg.fairtrade.crafting.WorkAnimation;

import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
public abstract class VillagerBlowMixin {
	// The server's blow at the work; the rest of the villager's events go on to vanilla.
	@Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
	private void fairtrade$blow(byte id, CallbackInfo ci) {
		if (id == WorkAnimation.BLOW) {
			WorkBlows.blow((Villager) (Object) this);
			ci.cancel();
		}
	}
}
