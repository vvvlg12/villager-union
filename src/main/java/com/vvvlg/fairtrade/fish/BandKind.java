package com.vvvlg.fairtrade.fish;

import java.util.Locale;

import net.minecraft.util.StringRepresentable;

/** The members of the wall band: each plays its own part when a singing fish near it sings. */
public enum BandKind implements StringRepresentable {
	/** Drums: a bass drum and a snare. */
	CRAB,
	/** The bass, under the song's tune. */
	FROG,
	/** Cymbals and a chime. */
	TURTLE;

	@Override
	public String getSerializedName() {
		return this.name().toLowerCase(Locale.ROOT);
	}
}
