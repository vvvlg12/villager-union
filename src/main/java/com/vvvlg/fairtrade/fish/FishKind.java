package com.vvvlg.fairtrade.fish;

import java.util.Locale;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * The kind of fish on a singing fish's plaque: the fish it was crafted from, or the golden one a master fisherman sells
 * now and then. Each sings with its own voice (a note block instrument); the pufferfish puffs up in the chorus.
 *
 * <p>Where its model bends, in sixteenths as the fish faces north (as tools/FishModels.java builds it): the jaw's hinge
 * and the mouth's line, where the head meets the body (the head turns out there) and where the body meets the tail (the tail beats there).
 */
public enum FishKind implements StringRepresentable {
	COD(NoteBlockInstrument.BIT, 3.34F, 8.3F, 11.5F, 6.25F, 4.0F),
	SALMON(NoteBlockInstrument.FLUTE, 3.34F, 8.35F, 11.75F, 6.4F, 4.0F),
	TROPICAL(NoteBlockInstrument.XYLOPHONE, 4.05F, 8.15F, 10.75F, 6.4F, 4.625F),
	PUFFERFISH(NoteBlockInstrument.BANJO, 4.45F, 8.2F, 10.75F, 6.6F, 5.0F),
	GOLDEN(NoteBlockInstrument.BELL, 3.34F, 8.35F, 11.25F, 6.1F, 4.0F);

	private final NoteBlockInstrument voice;
	private final float hinge;
	private final float mouth;
	private final float base;
	private final float middle;
	private final float neck;

	FishKind(NoteBlockInstrument voice, float hinge, float mouth, float base, float middle, float neck) {
		this.voice = voice;
		this.hinge = hinge;
		this.mouth = mouth;
		this.base = base;
		this.middle = middle;
		this.neck = neck;
	}

	public NoteBlockInstrument voice() {
		return this.voice;
	}

	/** Where the jaw hinges (x) and the mouth's line (y). */
	public float hinge() {
		return this.hinge;
	}

	public float mouth() {
		return this.mouth;
	}

	/** Where the body meets the tail (x). */
	public float base() {
		return this.base;
	}

	/** The middle of the body (x): a pufferfish puffs up about it. */
	public float middle() {
		return this.middle;
	}

	/** Where the head meets the body (x): the head turns out about there. */
	public float neck() {
		return this.neck;
	}

	public boolean puffs() {
		return this == PUFFERFISH;
	}

	@Override
	public String getSerializedName() {
		return this.name().toLowerCase(Locale.ROOT);
	}
}
