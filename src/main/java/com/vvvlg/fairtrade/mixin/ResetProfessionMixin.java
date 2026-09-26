package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.contract.Contracts;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.ResetProfession;
import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ResetProfession.class)
public abstract class ResetProfessionMixin {
	// ResetProfession fires a novice with no experience and no job site back to NONE. A hired villager has no
	// job site on purpose while it travels, so it keeps its profession (and offers) until it takes a new one.
	// Target: the behavior's trigger lambda, lambda$create$2(ServerLevel, Villager, long)Z in 26.3 bytecode.
	@Inject(method = "lambda$create$2", at = @At("HEAD"), cancellable = true)
	private static void fairtrade$keepProfessionWhileHired(ServerLevel level, Villager body, long timestamp, CallbackInfoReturnable<Boolean> cir) {
		if (Contracts.isHired(body)) {
			cir.setReturnValue(false);
		}
	}
}
