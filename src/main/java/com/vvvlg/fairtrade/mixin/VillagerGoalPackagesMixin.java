package com.vvvlg.fairtrade.mixin;

import com.google.common.collect.ImmutableList;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Pair;
import com.vvvlg.fairtrade.ai.Counter;
import com.vvvlg.fairtrade.ai.Gates;
import com.vvvlg.fairtrade.ai.StayAtShop;
import com.vvvlg.fairtrade.calendar.MarketBehavior;
import com.vvvlg.fairtrade.calendar.NotAtMarket;
import com.vvvlg.fairtrade.contract.FollowEmployer;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.laws.NoJobWhileCollapsed;
import com.vvvlg.fairtrade.union.NotWhileRallying;
import com.vvvlg.fairtrade.union.RallyBehavior;

import java.util.function.BiPredicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.VillagerGoalPackages;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(VillagerGoalPackages.class)
public abstract class VillagerGoalPackagesMixin {
	// The core package runs in every activity. FollowEmployer sits between vanilla's job search picking a site
	// (priorities 6-8) and claiming it (10), so a site the contract doesn't allow is dropped before the claim.
	// NoJobWhileCollapsed works the same way for villagers that collapsed from exhaustion. Gates opens fence gates
	// next to vanilla's InteractWithDoor.
	@ModifyReturnValue(method = "getCorePackage", at = @At("RETURN"))
	private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> fairtrade$addFollowEmployer(
		ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original
	) {
		return ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
			.addAll(original)
			.add(Pair.of(FollowEmployer.PRIORITY, FollowEmployer.create(0.6F)))
			.add(Pair.of(NoJobWhileCollapsed.PRIORITY, NoJobWhileCollapsed.create()))
			.add(Pair.of(Gates.PRIORITY, Gates.create()))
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

	// Vanilla's work strolls around the workstation put a villager anywhere near it, on top of it too. A villager
	// with a place behind its counter skips them and StayAtShop keeps it there (see Counter).
	@WrapOperation(
		method = "getWorkPackage",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/behavior/StrollAroundPoi;create(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;FI)Lnet/minecraft/world/entity/ai/behavior/OneShot;"
		)
	)
	private static OneShot<PathfinderMob> fairtrade$strollAroundUnlessBehindCounter(
		MemoryModuleType<GlobalPos> memory, float speedModifier, int maxDistance, Operation<OneShot<PathfinderMob>> original
	) {
		return Counter.unlessBehind(original.call(memory, speedModifier, maxDistance));
	}

	@WrapOperation(
		method = "getWorkPackage",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/ai/behavior/StrollToPoi;create(Lnet/minecraft/world/entity/ai/memory/MemoryModuleType;FII)Lnet/minecraft/world/entity/ai/behavior/BehaviorControl;"
		)
	)
	private static BehaviorControl<PathfinderMob> fairtrade$strollToUnlessBehindCounter(
		MemoryModuleType<GlobalPos> memory, float speedModifier, int closeEnough, int maxDistance, Operation<BehaviorControl<PathfinderMob>> original
	) {
		return Counter.unlessBehind(original.call(memory, speedModifier, closeEnough, maxDistance));
	}

	// StayAtShop: same priority as vanilla's own "walk back to the job site" (SetWalkTargetFromBlockMemory, priority 2).
	// WorkRoutine before it: a villager making something goes round its stations instead.
	@ModifyReturnValue(method = "getWorkPackage", at = @At("RETURN"))
	private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> fairtrade$addStayAtShop(
		ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original
	) {
		return ImmutableList.<Pair<Integer, ? extends BehaviorControl<? super Villager>>>builder()
			.addAll(original)
			.add(Pair.of(2, StayAtShop.create(0.5F)))
			.add(Pair.of(1, new WorkRoutine()))
			.build();
	}

	// On a market day the schedule says meet in the working hours (see Laws); MarketBehavior takes the villager to its
	// stall round the bell, and vanilla's meeting behaviors (walk to the bell, chats) wait; the schedule update (99) runs.
	@ModifyReturnValue(method = "getMeetPackage", at = @At("RETURN"))
	private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> fairtrade$addMarket(
		ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original
	) {
		ImmutableList.Builder<Pair<Integer, ? extends BehaviorControl<? super Villager>>> builder = ImmutableList.builder();
		for (Pair<Integer, ? extends BehaviorControl<? super Villager>> entry : original) {
			builder.add(entry.getFirst() < 99 ? Pair.of(entry.getFirst(), new NotAtMarket(entry.getSecond())) : entry);
		}

		return builder.add(Pair.of(MarketBehavior.PRIORITY, new MarketBehavior())).build();
	}

	// A rallying villager's schedule says idle (see Laws); RallyBehavior takes it to the rally, before the strolls.
	// Vanilla's idle behaviors (chats, strolls, trades shown, the look around) wait till the rally is over; the schedule
	// update (99) still runs.
	@ModifyReturnValue(method = "getIdlePackage", at = @At("RETURN"))
	private static ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> fairtrade$addRally(
		ImmutableList<Pair<Integer, ? extends BehaviorControl<? super Villager>>> original
	) {
		ImmutableList.Builder<Pair<Integer, ? extends BehaviorControl<? super Villager>>> builder = ImmutableList.builder();
		for (Pair<Integer, ? extends BehaviorControl<? super Villager>> entry : original) {
			if (entry.getFirst() < 99) {
				builder.add(Pair.of(entry.getFirst(), new NotWhileRallying(entry.getSecond())));
			} else {
				builder.add(entry);
			}
		}

		return builder.add(Pair.of(RallyBehavior.PRIORITY, new RallyBehavior())).build();
	}
}
