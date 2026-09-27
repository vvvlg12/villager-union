package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;
import com.vvvlg.fairtrade.core.WorkSchedule;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;

/**
 * The laws of a village, stored on its bell (and saved with it).
 *
 * @param schedule   the working day of every villager that meets at this bell
 * @param owner      the player who claimed the bell; only they can change the laws
 * @param ownerName  the owner's name when they claimed it, for display while they are offline
 */
public record VillageLaws(WorkSchedule schedule, Optional<UUID> owner, String ownerName) {
	public static final Codec<VillageLaws> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		WorkSchedule.CODEC.fieldOf("schedule").forGetter(VillageLaws::schedule),
		UUIDUtil.CODEC.optionalFieldOf("owner").forGetter(VillageLaws::owner),
		Codec.STRING.optionalFieldOf("owner_name", "").forGetter(VillageLaws::ownerName)
	).apply(i, (format, schedule, owner, ownerName) -> new VillageLaws(schedule, owner, ownerName)));

	public boolean isOwner(UUID player) {
		return this.owner.map(player::equals).orElse(false);
	}
}
