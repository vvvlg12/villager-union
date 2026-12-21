package com.vvvlg.fairtrade.fish;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.FishScore;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;

/**
 * A song a singing fish knows, from a datapack file data/&lt;namespace&gt;/fairtrade/fish_songs/&lt;name&gt;.json (see
 * {@link FishSongs}). The fish sings the voice with its own instrument (its kind's), the other parts play along.
 *
 * @param title   the song's name as players see it: a translation key, or the name itself
 * @param step    game ticks a step lasts (20 a second)
 * @param holiday a holiday's id: the song is sung only while that holiday is on, and before the others; "" for always
 * @param voice   the fish's part, in {@link FishScore} words
 * @param parts   the band
 * @param chorus  the chorus, as ranges of steps [from, to): the tail beats hard and a pufferfish puffs up
 * @param repeat  how many times the whole song is sung through, 1 to 4
 * @param home    the kind of fish whose homeland's song it is ("pufferfish"), or "": a crafted fish sings its own
 * @param local   whether a fish plays it with its homeland's band (the mod's songs); a song file keeps its own instruments
 * @param sheet   a song a deluxe fish only knows once it learned it from a sheet of music
 */
public record FishSong(String title, int step, String holiday, String voice, List<Part> parts, List<List<Integer>> chorus, int repeat, String home,
	boolean local, boolean sheet) {
	/**
	 * One instrument of the band.
	 *
	 * @param instrument a note block instrument's name ("bass", "harp", "basedrum"); one this game does not have is left out
	 * @param notes      its steps, in {@link FishScore} words (a hold is a rest here)
	 * @param volume     0 to 1, of the fish's own loudness
	 */
	public record Part(String instrument, String notes, float volume) {
		public static final Codec<Part> CODEC = RecordCodecBuilder.<Part>create(i -> i.group(
			Codec.STRING.fieldOf("instrument").forGetter(Part::instrument),
			Codec.STRING.fieldOf("notes").forGetter(Part::notes),
			Codec.floatRange(0.0F, 1.0F).optionalFieldOf("volume", 0.7F).forGetter(Part::volume)
		).apply(i, Part::new)).validate(part -> FishScore.valid(part.notes()) ? DataResult.success(part)
			: DataResult.error(() -> "notes must be numbers 0 to 24, '.', '-' or '|': " + part.notes()));

		/** The instrument, or empty when this game has no such one. */
		public Optional<NoteBlockInstrument> sound() {
			return FishSong.instrument(this.instrument);
		}
	}

	public static final Codec<FishSong> CODEC = RecordCodecBuilder.<FishSong>create(i -> i.group(
		Codec.STRING.fieldOf("title").forGetter(FishSong::title),
		Codec.intRange(1, 20).optionalFieldOf("step", 3).forGetter(FishSong::step),
		Codec.STRING.optionalFieldOf("holiday", "").forGetter(FishSong::holiday),
		Codec.STRING.fieldOf("voice").forGetter(FishSong::voice),
		Part.CODEC.listOf().optionalFieldOf("parts", List.of()).forGetter(FishSong::parts),
		Codec.INT.listOf(2, 2).listOf().optionalFieldOf("chorus", List.of()).forGetter(FishSong::chorus),
		Codec.intRange(1, 4).optionalFieldOf("repeat", 1).forGetter(FishSong::repeat),
		Codec.STRING.optionalFieldOf("home", "").forGetter(FishSong::home),
		Codec.BOOL.optionalFieldOf("local", true).forGetter(FishSong::local),
		Codec.BOOL.optionalFieldOf("sheet", false).forGetter(FishSong::sheet)
	).apply(i, FishSong::new)).validate(song -> FishScore.valid(song.voice()) ? DataResult.success(song)
		: DataResult.error(() -> "voice must be numbers 0 to 24, '.', '-' or '|': " + song.voice()));

	/** The voice as the fish sings it, every time through. */
	public String sungVoice() {
		return String.join(" | ", java.util.Collections.nCopies(this.repeat, this.voice));
	}

	/** The chorus ranges, flat: from, to, from, to; every time through. */
	public int[] chorusSteps() {
		int[] once = this.chorus.stream().flatMap(List::stream).mapToInt(Integer::intValue).toArray();
		int[] all = new int[once.length * this.repeat];
		for (int time = 0; time < this.repeat; time++) {
			for (int i = 0; i < once.length; i++) {
				all[time * once.length + i] = once[i] + time * this.length();
			}
		}

		return all;
	}

	/** How many steps the song lasts, every time through. */
	public int steps() {
		return this.length() * this.repeat;
	}

	/** How many steps one time through lasts: its longest part. */
	public int length() {
		int longest = FishScore.parse(this.voice).length;
		for (Part part : this.parts) {
			longest = Math.max(longest, FishScore.parse(part.notes()).length);
		}

		return longest;
	}

	/** A note block instrument by its name, if this game has it. */
	public static Optional<NoteBlockInstrument> instrument(String name) {
		String wanted = name.toLowerCase(Locale.ROOT);
		return Arrays.stream(NoteBlockInstrument.values()).filter(instrument -> instrument.getSerializedName().equals(wanted)).findFirst();
	}
}
