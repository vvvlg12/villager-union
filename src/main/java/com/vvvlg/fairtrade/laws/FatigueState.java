package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

/**
 * A villager's fatigue, stored on the villager (and saved with it).
 *
 * @param value      0 (rested) to {@link com.vvvlg.fairtrade.core.FatigueMath#MAX}
 * @param collapsed  it collapsed from exhaustion and rests until it has recovered
 */
public record FatigueState(double value, boolean collapsed) {
	public static final FatigueState RESTED = new FatigueState(0.0, false);

	public static final Codec<FatigueState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.DOUBLE.fieldOf("value").forGetter(FatigueState::value),
		Codec.BOOL.optionalFieldOf("collapsed", false).forGetter(FatigueState::collapsed)
	).apply(i, (format, value, collapsed) -> new FatigueState(value, collapsed)));
}
