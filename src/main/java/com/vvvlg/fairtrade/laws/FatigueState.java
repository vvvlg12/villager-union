package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

/**
 * A villager's fatigue, stored on the villager (and saved with it).
 *
 * @param value           0 (rested) to {@link com.vvvlg.fairtrade.core.FatigueMath#MAX}
 * @param collapsed       it collapsed from exhaustion and is on sick leave: in bed, no work, no trading
 * @param sickHoursLeft   in-game hours of sick leave left; a cleric's care makes them pass faster
 */
public record FatigueState(double value, boolean collapsed, double sickHoursLeft) {
	public static final FatigueState RESTED = new FatigueState(0.0, false, 0.0);

	public static final Codec<FatigueState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Codec.DOUBLE.fieldOf("value").forGetter(FatigueState::value),
		Codec.BOOL.optionalFieldOf("collapsed", false).forGetter(FatigueState::collapsed),
		Codec.DOUBLE.optionalFieldOf("sick_hours_left", 0.0).forGetter(FatigueState::sickHoursLeft)
	).apply(i, (format, value, collapsed, sickHoursLeft) -> new FatigueState(value, collapsed, sickHoursLeft)));

	/** Fatigue without sick leave. */
	public static FatigueState of(double value) {
		return new FatigueState(value, false, 0.0);
	}
}
