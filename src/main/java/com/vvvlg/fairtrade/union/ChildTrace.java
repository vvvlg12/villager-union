package com.vvvlg.fairtrade.union;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.UUID;

import net.minecraft.core.UUIDUtil;

/**
 * Who had a hand in a villager being shut in (since 0.4.2): the last player to put a block close to it, or the player
 * who put down the boat or minecart it sits in. A locked-up child is held against this player, and nobody else.
 *
 * @param player  who
 * @param name    their name then, for display while they are offline
 * @param day     the day they did it
 */
public record ChildTrace(UUID player, String name, long day) {
	public static final Codec<ChildTrace> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(ChildTrace::player),
		Codec.STRING.optionalFieldOf("name", "").forGetter(ChildTrace::name),
		Codec.LONG.fieldOf("day").forGetter(ChildTrace::day)
	).apply(i, (format, player, name, day) -> new ChildTrace(player, name, day)));
}
