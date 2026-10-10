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

/**
 * Lets village laws decide what a villager's schedule asks for, 1.21.1 version: here the scheduled activity comes
 * from Schedule.getActivityAt(time of day), where 26.x reads it from the environment attributes.
 */
@Mixin(Brain.class)
public abstract class BrainMixin implements ScheduleOverride {
	@Unique
	private @Nullable Supplier<@Nullable Activity> fairtrade$scheduleOverride;

	@Override
	public void fairtrade$setScheduleOverride(@Nullable Supplier<@Nullable Activity> override) {
		this.fairtrade$scheduleOverride = override;
	}

	// updateActivityFromSchedule: the only getActivityAt call reads the scheduled activity.
	@ModifyExpressionValue(
		method = "updateActivityFromSchedule",
		at = @At(
			value = "INVOKE",
			target = "Lnet/minecraft/world/entity/schedule/Schedule;getActivityAt(I)Lnet/minecraft/world/entity/schedule/Activity;"
		)
	)
	private Activity fairtrade$applyLaws(Activity scheduled) {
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
