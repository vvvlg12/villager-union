package com.vvvlg.fairtrade.laws;

import java.util.function.Supplier;

import net.minecraft.world.entity.schedule.Activity;

import org.jspecify.annotations.Nullable;

/** Added to Brain by a mixin: lets the laws replace the activity the schedule asks for. */
public interface ScheduleOverride {
	/**
	 * @param override returns the activity to use instead of the schedule's, or null to keep the schedule's
	 */
	void fairtrade$setScheduleOverride(@Nullable Supplier<@Nullable Activity> override);
}
