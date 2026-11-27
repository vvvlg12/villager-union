package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Optional;

/**
 * Version of the data the mod saves in the world (contracts, village laws, schedules, fatigue). Written into every
 * saved record as "format", so a future version can tell old data apart and migrate it. Data saved before the
 * field existed reads as version 1. Version 2 (0.4.2): a union grievance tells hits (HITS) apart from killings.
 */
public final class DataFormat {
	public static final int VERSION = 2;

	private DataFormat() {
	}

	/**
	 * The "format" field of a record codec: always written as {@link #VERSION} (an optional field with a default would
	 * be left out when it equals the default), read and ignored for now; missing means version 1.
	 */
	public static <T> RecordCodecBuilder<T, Optional<Integer>> field() {
		return Codec.INT.optionalFieldOf("format").forGetter(value -> Optional.of(VERSION));
	}
}
