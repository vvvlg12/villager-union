package com.vvvlg.fairtrade.core;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * A tune a player wrote on the composer screen: a name, how fast it goes and one voice (a note, or a rest, for each step).
 * It is kept as one line of text (step, voice, title) on the sheet and in a deluxe fish's memory, so it needs no file.
 *
 * @param title the name, at most {@link #TITLE_LENGTH} characters of letters, digits, spaces and simple marks
 * @param step  game ticks a step lasts
 * @param voice the voice in {@link FishScore} words: a note 0 to 24 or "." for each step
 */
public record CustomSong(String title, int step, String voice) {
	public static final int TITLE_LENGTH = 24;
	public static final int MIN_STEP = 2;
	public static final int MAX_STEP = 10;
	private static final char SEPARATOR = '|';

	/** The notes of a grid, as the voice: one word a step, and "." for a step with no note. */
	public static String voiceOf(int[] notes) {
		StringBuilder text = new StringBuilder();
		for (int i = 0; i < notes.length; i++) {
			if (i > 0) {
				text.append(' ');
			}

			text.append(notes[i] >= FishScore.LOWEST && notes[i] <= FishScore.HIGHEST ? Integer.toString(notes[i]) : ".");
		}

		return text.toString();
	}

	/** The title with the characters a line of text or a chat could not carry taken out, cut to length. */
	public static String clean(String title) {
		StringBuilder text = new StringBuilder();
		for (char c : title.toCharArray()) {
			if (Character.isLetterOrDigit(c) || c == ' ' || c == '\'' || c == '-' || c == '!' || c == '?' || c == ',' || c == '.') {
				text.append(c);
			}
		}

		String clean = text.toString().strip().replaceAll(" {2,}", " ");
		return clean.length() > TITLE_LENGTH ? clean.substring(0, TITLE_LENGTH).strip() : clean;
	}

	/** One line of text: step, voice, title. */
	public String encode() {
		return this.step + String.valueOf(SEPARATOR) + this.voice + SEPARATOR + this.title;
	}

	/**
	 * A tune from its line, or null if the line is no good: a step outside its range, a voice that is not made of notes and
	 * rests, one longer than {@code maxSteps} or with no note at all, or no title.
	 */
	public static @Nullable CustomSong parse(String line, int maxSteps) {
		String[] parts = line.split("\\|", 3);
		if (parts.length != 3) {
			return null;
		}

		int step;
		try {
			step = Integer.parseInt(parts[0].trim());
		} catch (NumberFormatException e) {
			return null;
		}

		String voice = parts[1].trim();
		String title = clean(parts[2]);
		if (step < MIN_STEP || step > MAX_STEP || title.isEmpty() || !FishScore.valid(voice) || voice.contains("-") || voice.indexOf(SEPARATOR) >= 0) {
			return null;
		}

		String[] words = voice.split("\\s+");
		boolean any = false;
		for (String word : words) {
			if (!word.equals(".")) {
				any = true;
			}
		}

		return words.length > maxSteps || !any ? null : new CustomSong(title, step, voice);
	}

	/** A short id for the tune: the same tune always has the same one. */
	public String id() {
		return String.format(Locale.ROOT, "%08x", this.encode().hashCode());
	}
}
