package com.vvvlg.fairtrade.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.util.Pair;
import com.vvvlg.fairtrade.ai.StayAtShop;
import com.vvvlg.fairtrade.contract.FollowEmployer;
import com.vvvlg.fairtrade.laws.NoJobWhileCollapsed;

import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(VillagerGoalPackages.class)
public abstract class VillagerGoalPackagesMixin {
	// The core package runs in every activity. FollowEmployer sits between vanilla's job search picking a site
	// (priorities 6-8) and claiming it (10), so a site the contract doesn't allow is dropped before the claim.
	// NoJobWhileCollapsed works the same way for villagers that collapsed from exhaustion.
	@ModifyReturnValue(method = "getCorePackage", at = @At("RETURN"))
	private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> fairtrade$addFollowEmployer(
		ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original
	) {
		return ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
			.addAll(original)
			.add(Pair.of(FollowEmployer.PRIORITY, FollowEmployer.create(0.6F)))
			.add(Pair.of(NoJobWhileCollapsed.PRIORITY, NoJobWhileCollapsed.create()))
			.build();
	}

	// Same priority as vanilla's own "walk back to the job site" (SetWalkTargetFromBlockMemory, priority 2).
	@ModifyReturnValue(method = "getWorkPackage", at = @At("RETURN"))
	private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> fairtrade$addStayAtShop(
		ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original
	) {
		return ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
			.addAll(original)
			.add(Pair.of(2, StayAtShop.create(0.5F)))
			.build();
	}
}
