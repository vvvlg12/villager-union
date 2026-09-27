package com.vvvlg.fairtrade.leisure;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

/**
 * How long a villager has gone without going out, stored on the villager (and saved with it).
 *
 * @param days        whole days without going out
 * @param day         the in-game day the other fields are about
 * @param awakeTicks  ticks of that day the villager was loaded and awake
 * @param wentOut     it went out that day
 */
public record LeisureState(int days, long day, int awakeTicks, boolean wentOut) {
	public static final Codec<LeisureState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.INT.fieldOf("days").forGetter(LeisureState::days),
		Codec.LONG.fieldOf("day").forGetter(LeisureState::day),
		Codec.INT.optionalFieldOf("awake_ticks", 0).forGetter(LeisureState::awakeTicks),
		Codec.BOOL.optionalFieldOf("went_out", false).forGetter(LeisureState::wentOut)
	).apply(i, (format, days, day, awakeTicks, wentOut) -> new LeisureState(days, day, awakeTicks, wentOut)));

	public static LeisureState fresh(long day) {
		return new LeisureState(0, day, 0, false);
	}
}
