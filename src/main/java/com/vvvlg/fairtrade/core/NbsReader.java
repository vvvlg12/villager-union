package com.vvvlg.fairtrade.core;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Reads a Note Block Studio song (.nbs, the old format and the new ones up to 5) into a singing fish's score
 * ({@link FishScore} words): the highest tuned note of each tick is the fish's voice, the rest are its band, one part
 * per instrument and chord note. Keys outside the note block's two octaves are moved by octaves into them; custom
 * instruments are left out. Pure Java, so it is tested without the game.
 */
public final class NbsReader {
	/** Note Block Studio's instruments, by their number, as the note block's instruments are named. */
	private static final String[] INSTRUMENTS = {"harp", "bass", "basedrum", "snare", "hat", "guitar", "flute", "bell", "chime", "xylophone",
		"iron_xylophone", "cow_bell", "didgeridoo", "bit", "banjo", "pling"};
	/** Drums keep time; they never carry the tune. */
	private static final Set<String> DRUMS = Set.of("basedrum", "snare", "hat");
	/** A song's band at most, so a crowded file stays light to play. */
	public static final int MAX_PARTS = 12;
	/** The key of a note block's lowest note (F#3) in Note Block Studio's numbering. */
	private static final int LOWEST_KEY = 33;

	private NbsReader() {
	}

	public record Part(String instrument, String notes) {
	}

	/**
	 * A song as the fish sings it.
	 *
	 * @param title     the song's name in the file, or "" for none
	 * @param stepTicks game ticks a step lasts
	 * @param voice     the fish's part
	 * @param parts     the band
	 * @param steps     how many steps it lasts
	 */
	public record Score(String title, int stepTicks, String voice, List<Part> parts, int steps) {
	}

	/** Reads a file's bytes; songs longer than {@code maxTicks} game ticks are cut there. */
	public static Score read(byte[] data, int maxTicks) throws IOException {
		try {
			return parse(ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN), maxTicks);
		} catch (BufferUnderflowException | IllegalArgumentException e) {
			throw new IOException("not a Note Block Studio song", e);
		}
	}

	private static Score parse(ByteBuffer in, int maxTicks) throws IOException {
		int first = Short.toUnsignedInt(in.getShort());
		int version = 0;
		int vanilla = 10;
		if (first == 0) {
			version = Byte.toUnsignedInt(in.get());
			vanilla = Byte.toUnsignedInt(in.get());
			if (version >= 3) {
				in.getShort();
			}
		}

		in.getShort();
		String title = string(in);
		string(in);
		string(in);
		string(in);
		int tempo = Short.toUnsignedInt(in.getShort());
		in.get();
		in.get();
		in.get();
		in.position(in.position() + 4 * 5);
		string(in);
		if (version >= 4) {
			in.get();
			in.get();
			in.getShort();
		}

		int stepTicks = tempo <= 0 ? 2 : Math.clamp(Math.round(2000.0F / tempo), 1, 20);
		int lastTick = Math.max(1, maxTicks / stepTicks) - 1;
		TreeMap<Integer, List<int[]>> ticks = new TreeMap<>();
		int tick = -1;
		while (true) {
			int jump = Short.toUnsignedInt(in.getShort());
			if (jump == 0) {
				break;
			}

			tick += jump;
			while (true) {
				int layerJump = Short.toUnsignedInt(in.getShort());
				if (layerJump == 0) {
					break;
				}

				int instrument = Byte.toUnsignedInt(in.get());
				int key = Byte.toUnsignedInt(in.get());
				if (version >= 4) {
					in.get();
					in.get();
					in.getShort();
				}

				if (tick <= lastTick && instrument < Math.min(vanilla, INSTRUMENTS.length)) {
					ticks.computeIfAbsent(tick, t -> new ArrayList<>()).add(new int[] {instrument, note(key)});
				}
			}
		}

		if (ticks.isEmpty()) {
			throw new IOException("the song has no notes the fish can play");
		}

		int steps = ticks.lastKey() + 1;
		String[] voice = rests(steps);
		Map<String, String[]> parts = new LinkedHashMap<>();
		for (Map.Entry<Integer, List<int[]>> at : ticks.entrySet()) {
			int step = at.getKey();
			List<int[]> notes = at.getValue();
			int[] top = null;
			for (int[] note : notes) {
				if (!DRUMS.contains(INSTRUMENTS[note[0]]) && (top == null || note[1] > top[1])) {
					top = note;
				}
			}

			if (top != null) {
				voice[step] = String.valueOf(top[1]);
			}

			Map<String, Integer> chord = new java.util.HashMap<>();
			for (int[] note : notes) {
				if (note == top) {
					continue;
				}

				String instrument = INSTRUMENTS[note[0]];
				int k = chord.merge(instrument, 1, Integer::sum);
				String key = instrument + "#" + k;
				String[] part = parts.get(key);
				if (part == null) {
					if (parts.size() >= MAX_PARTS) {
						continue;
					}

					part = rests(steps);
					parts.put(key, part);
				}

				part[step] = String.valueOf(note[1]);
			}
		}

		List<Part> band = new ArrayList<>();
		parts.forEach((key, notes) -> band.add(new Part(key.substring(0, key.indexOf('#')), String.join(" ", notes))));
		return new Score(title.strip(), stepTicks, String.join(" ", voice), List.copyOf(band), steps);
	}

	/** A Note Block Studio key as a note block's note, moved by octaves into its two. */
	static int note(int key) {
		int note = key - LOWEST_KEY;
		while (note < FishScore.LOWEST) {
			note += 12;
		}

		while (note > FishScore.HIGHEST) {
			note -= 12;
		}

		return note;
	}

	private static String[] rests(int steps) {
		String[] words = new String[steps];
		Arrays.fill(words, ".");
		return words;
	}

	private static String string(ByteBuffer in) {
		int length = in.getInt();
		if (length < 0 || length > in.remaining()) {
			throw new IllegalArgumentException("bad string length " + length);
		}

		byte[] bytes = new byte[length];
		in.get(bytes);
		return new String(bytes, StandardCharsets.UTF_8);
	}
}
