package com.vvvlg.fairtrade.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.vvvlg.fairtrade.laws.ScheduleOverride;

import java.util.function.Supplier;

import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.schedule.Activity;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Brain.class)
public abstract class BrainMixin implements ScheduleOverride {
	@Unique
	private @Nullable Supplier<@Nullable Activity> fairtrade$scheduleOverride;

	@Override
	public void fairtrade$setScheduleOverride(@Nullable Supplier<@Nullable Activity> override) {
		this.fairtrade$scheduleOverride = override;
	}

	// updateActivityFromSchedule: the only getValue call reads the scheduled activity from the environment timeline.
	@ModifyExpressionValue(
		method = "updateActivityFromSchedule",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/attribute/EnvironmentAttributeSystem;getValue(Lnet/minecraft/world/attribute/EnvironmentAttribute;Lnet/minecraft/world/phys/Vec3;)Ljava/lang/Object;"
		)
	)
	private Object fairtrade$applyLaws(Object scheduled) {
		Supplier<@Nullable Activity> override = this.fairtrade$scheduleOverride;
		if (override != null) {
			Activity activity = override.get();
			if (activity != null) {
				return activity;
			}
		}

		return scheduled;
	}
}
