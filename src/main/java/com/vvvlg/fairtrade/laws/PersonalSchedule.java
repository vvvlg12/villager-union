package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.WorkSchedule;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;

/**
 * A villager's own working day, set with a work schedule; stored on the villager. Saved in the same shape as a
 * plain schedule, so schedules saved before "set_by" existed still load.
 *
 * @param setBy      the player who set it; without an owned bell, by default only they (and operators) may change it
 * @param setByName  their name at the time, for messages while they are offline
 */
public record PersonalSchedule(WorkSchedule schedule, Optional<UUID> setBy, String setByName) {
	public static final Codec<PersonalSchedule> CODEC = RecordCodecBuilder.create(i -> i.group(
		WorkSchedule.MAP_CODEC.forGetter(PersonalSchedule::schedule),
		UUIDUtil.CODEC.optionalFieldOf("set_by").forGetter(PersonalSchedule::setBy),
		Codec.STRING.optionalFieldOf("set_by_name", "").forGetter(PersonalSchedule::setByName)
	).apply(i, PersonalSchedule::new));
}
