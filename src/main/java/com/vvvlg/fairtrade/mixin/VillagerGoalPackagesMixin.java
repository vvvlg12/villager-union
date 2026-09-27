package com.vvvlg.fairtrade.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.mojang.datafixers.util.Pair;
import com.vvvlg.fairtrade.ai.StayAtShop;
import com.vvvlg.fairtrade.contract.FollowEmployer;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.laws.NoJobWhileCollapsed;

import java.util.function.BiPredicate;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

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

	// Marks the job site search (the only AcquirePoi in the core package with two memories) so AcquirePoiMixin keeps
	// villagers off other shops' decoration and off workstations bound to someone else.
	@ModifyArg(
		method = "getCorePackage",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/behavior/AcquirePoi;create(Ljava/util/function/Predicate;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;ZLjava/util/Optional;Ljava/util/function/BiPredicate;)Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"
		),
		index = 5
	)
	private static BiPredicate<ServerLevel, BlockPos> fairtrade$markJobSiteSearch(BiPredicate<ServerLevel, BlockPos> validPoi) {
		return new JobSites.Filter(validPoi);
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
