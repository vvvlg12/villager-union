package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * Version of the data the mod saves in the world (contracts, village laws, schedules, fatigue). Written into every
 * saved record as "format", so a future version can tell old data apart and migrate it. Data saved before the
 * field existed reads as version 1.
 */
public final class DataFormat {
	public static final int VERSION = 1;

	private DataFormat() {
	}

	/** The "format" field of a record codec: written as {@link #VERSION}, read and ignored for now. */
	public static <T> RecordCodecBuilder<T, Integer> field() {
		return Codec.INT.optionalFieldOf("format", 1).forGetter(value -> VERSION);
	}
}
