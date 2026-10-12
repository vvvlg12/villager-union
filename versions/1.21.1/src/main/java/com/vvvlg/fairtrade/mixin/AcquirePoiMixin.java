package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.datafixers.util.Pair;
import com.vvvlg.fairtrade.jobsite.JobSiteSearch;
import com.vvvlg.fairtrade.jobsite.JobSites;

import java.util.function.Predicate;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.AcquirePoi;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AcquirePoi.class)
public abstract class AcquirePoiMixin {
	// The villager's job site search (marked by VillagerGoalPackagesMixin; beds and meeting points are left alone)
	// skips workstations that are another shop's decoration or bound to another villager. The only candidate search
	// sits in the behavior's trigger lambda. Filtering here, before vanilla keeps the 5 closest, lets a villager
	// surrounded by decoration still find a free workstation farther away.
	// 1.21.1: the mark is on the POI type predicate (JobSiteSearch), the lambda's own arguments are the level and mob.
	@WrapOperation(
		method = "*",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/village/poi/PoiManager;findAllClosestFirstWithType(Ljava/util/function/Predicate;Ljava/util/function/Predicate;Lnet/minecraft/core/BlockPos;ILnet/minecraft/world/entity/ai/village/poi/PoiManager$Occupancy;)Ljava/util/stream/Stream;"
		)
	)
	private static Stream<Pair<Holder<PoiType>, BlockPos>> fairtrade$skipTakenSites(
		PoiManager poiManager, Predicate<Holder<PoiType>> type, Predicate<BlockPos> filter, BlockPos center, int radius, PoiManager.Occupancy occupancy,
		Operation<Stream<Pair<Holder<PoiType>, BlockPos>>> original,
		@Local(argsOnly = true) ServerLevel level,
		@Local(argsOnly = true) PathfinderMob body
	) {
		Predicate<BlockPos> sites = type instanceof JobSiteSearch ? pos -> JobSites.mayAcquire(level, body, pos) && filter.test(pos) : filter;
		return original.call(poiManager, type, sites, center, radius, occupancy);
	}
}
