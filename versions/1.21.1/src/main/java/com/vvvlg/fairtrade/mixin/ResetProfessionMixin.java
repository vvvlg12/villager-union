package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.vvvlg.fairtrade.contract.Contracts;

import net.minecraft.world.entity.ai.behavior.ResetProfession;
import net.minecraft.world.entity.npc.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ResetProfession.class)
public abstract class ResetProfessionMixin {
	// ResetProfession fires a novice with no experience and no job site back to NONE. A hired villager has no
	// job site on purpose while it travels, so it keeps its profession (and offers) until it takes a new one.
	// 1.21.1: the behavior's trigger lambda has no stable name here, so the villager's experience is what is wrapped:
	// the condition "no experience" is false for a hired villager, which ends the check without a reset.
	@WrapOperation(
		method = "*",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/npc/Villager;getVillagerXp()I"
		)
	)
	private static int fairtrade$keepProfessionWhileHired(Villager villager, Operation<Integer> original) {
		return Contracts.isHired(villager) ? 1 : original.call(villager);
	}
}
