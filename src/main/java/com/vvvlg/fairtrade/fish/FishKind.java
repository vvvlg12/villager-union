package com.vvvlg.fairtrade.fish;

import java.util.List;
import java.util.Locale;

import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * The kind of fish on a singing fish's plaque: the fish it was crafted from, or the golden one a master fisherman sells
 * now and then. Each comes from its own homeland and sings with its folk instruments (note block ones): its voice, and the
 * band it plays any song with. The pufferfish puffs up in the chorus.
 *
 * <p>Where its model bends, in sixteenths as the fish faces north (as tools/FishModels.java builds it): the jaw's hinge
 * and the mouth's line, where the head meets the body (the head turns out there) and where the body meets the tail (the
 * tail beats there).
 */
public enum FishKind implements StringRepresentable {
	// The North Atlantic's cod, Portugal's bacalhau: a fado guitar over a strummed one.
	COD(NoteBlockInstrument.GUITAR, NoteBlockInstrument.BASS, List.of(NoteBlockInstrument.HARP, NoteBlockInstrument.GUITAR), 3.34F, 8.3F, 11.5F, 6.25F, 4.0F),
	// Scotland's and Ireland's rivers: a tin whistle, a bagpipe's drone, a harp.
	SALMON(NoteBlockInstrument.FLUTE, NoteBlockInstrument.DIDGERIDOO, List.of(NoteBlockInstrument.HARP, NoteBlockInstrument.BELL), 3.34F, 8.35F, 11.75F, 6.4F,
		4.0F),
	// The Caribbean's reefs: a steel pan, a marimba, a cowbell.
	TROPICAL(NoteBlockInstrument.IRON_XYLOPHONE, NoteBlockInstrument.BASS, List.of(NoteBlockInstrument.XYLOPHONE, NoteBlockInstrument.COW_BELL), 4.05F, 8.15F,
		10.75F, 6.4F, 4.625F),
	// Japan's fugu: a shamisen, taiko drums, a shakuhachi flute and a wind chime.
	PUFFERFISH(NoteBlockInstrument.BANJO, NoteBlockInstrument.BASEDRUM, List.of(NoteBlockInstrument.FLUTE, NoteBlockInstrument.CHIME), 4.45F, 8.2F, 10.75F,
		6.6F, 5.0F),
	// China's goldfish: temple bells, a guzheng zither, a dizi flute.
	GOLDEN(NoteBlockInstrument.BELL, NoteBlockInstrument.BASS, List.of(NoteBlockInstrument.HARP, NoteBlockInstrument.FLUTE), 3.34F, 8.35F, 11.25F, 6.1F, 4.0F);

	private final NoteBlockInstrument voice;
	private final NoteBlockInstrument low;
	private final List<NoteBlockInstrument> band;
	private final float hinge;
	private final float mouth;
	private final float base;
	private final float middle;
	private final float neck;

	FishKind(NoteBlockInstrument voice, NoteBlockInstrument low, List<NoteBlockInstrument> band, float hinge, float mouth, float base, float middle, float neck) {
		this.voice = voice;
		this.low = low;
		this.band = band;
		this.hinge = hinge;
		this.mouth = mouth;
		this.base = base;
		this.middle = middle;
		this.neck = neck;
	}

	public NoteBlockInstrument voice() {
		return this.voice;
	}

	/**
	 * An instrument of a song's band as this fish's homeland plays it: the bass by its own low instrument, the tuned parts by
	 * its folk ones (the first tuned part by the first, the next by the second), the drums as they are.
	 *
	 * @param tuned which tuned part this is, from 0
	 */
	public NoteBlockInstrument band(NoteBlockInstrument instrument, int tuned) {
		if (instrument == NoteBlockInstrument.BASS) {
			return this.low;
		}

		return tuned(instrument) ? this.band.get(Math.min(tuned, this.band.size() - 1)) : instrument;
	}

	/** A tuned part of a band: not the bass, not a drum. */
	public static boolean tuned(NoteBlockInstrument instrument) {
		return instrument != NoteBlockInstrument.BASS && instrument != NoteBlockInstrument.BASEDRUM && instrument != NoteBlockInstrument.SNARE
			&& instrument != NoteBlockInstrument.HAT;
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
