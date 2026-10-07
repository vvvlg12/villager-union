package com.vvvlg.fairtrade.mixin;

import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.union.Union;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.HarvestFarmland;
import net.minecraft.world.entity.ai.behavior.ShowTradesToPlayer;
import net.minecraft.world.entity.ai.behavior.UseBonemeal;
import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({ShowTradesToPlayer.class, UseBonemeal.class, HarvestFarmland.class})
public abstract class VillagerHandsMixin {
	// Vanilla's work behaviors that take over a villager's hands: showing a player near it its trades (which empties
	// its hands every tick when the player holds nothing it trades for), bone meal, the farmer's harvest. They wait
	// while it goes round its stations (WorkRoutine) with its work in hand. ShowTradesToPlayer asks this every tick too,
	// so one already running stops. A rallying villager keeps its placard up the same way.
	@Inject(method = "checkExtraStartConditions(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/npc/villager/Villager;)Z",
		at = @At("HEAD"), cancellable = true)
	private void fairtrade$notAtWork(ServerLevel level, Villager body, CallbackInfoReturnable<Boolean> cir) {
		if (WorkRoutine.atWork(body) || Union.rallying(body) != null) {
			cir.setReturnValue(false);
		}
	}
}
