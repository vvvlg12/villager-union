package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.List;

/**
 * A singing fish's song as notes in steps, and how the fish moves to it (no Minecraft here, so it is tested on its own).
 *
 * <p>A part is written as words, one a step: a number is a note block note (0 to 24, F#3 to F#5), "." a rest, "-"
 * holds the note before (the fish keeps its mouth open; an instrument just stays quiet); "|" between bars is skipped.
 *
 * <p>The fish's moves, all in game ticks from the press: it turns out from the plaque ({@link #LEAD} ticks), sings,
 * then turns back ({@link #AFTER} ticks). Its mouth opens on each note and stays open on a held one; its tail beats
 * hard where it is not singing and in the chorus, and lightly while it sings; a pufferfish puffs up in the chorus.
 */
public final class FishScore {
	public static final int REST = -1;
	public static final int HOLD = -2;
	public static final int LOWEST = 0;
	public static final int HIGHEST = 24;
	/** Ticks the fish takes to turn out before the first note, and to turn back after the last. */
	public static final int LEAD = 8;
	public static final int AFTER = 10;
	/** A dead battery: the fish only twitches, this many ticks. */
	public static final int TWITCH = 14;
	/** Ticks a pufferfish takes to puff up or go down. */
	private static final float PUFF_TICKS = 4.0F;

	private FishScore() {
	}

	/** The steps of a part; a word that is no note is a rest. */
	public static int[] parse(String text) {
		List<Integer> steps = new ArrayList<>();
		for (String word : text.trim().split("\\s+")) {
			if (word.isEmpty() || word.equals("|")) {
				continue;
			}

			if (word.equals("-")) {
				steps.add(HOLD);
				continue;
			}

			int note;
			try {
				note = Integer.parseInt(word);
			} catch (NumberFormatException e) {
				note = REST;
			}

			steps.add(note >= LOWEST && note <= HIGHEST ? note : REST);
		}

		return steps.stream().mapToInt(Integer::intValue).toArray();
	}

	/** Whether every word of the part is a note, a rest, a hold or a bar line: for checking a song's file. */
	public static boolean valid(String text) {
		for (String word : text.trim().split("\\s+")) {
			if (word.isEmpty() || word.equals("|") || word.equals("-") || word.equals(".")) {
				continue;
			}

			try {
				int note = Integer.parseInt(word);
				if (note < LOWEST || note > HIGHEST) {
					return false;
				}
			} catch (NumberFormatException e) {
				return false;
			}
		}

		return true;
	}

	/** A note block note's pitch, as the note block plays it: 0.5 to 2. */
	public static float pitch(int note) {
		return (float) Math.pow(2.0, (note - 12) / 12.0);
	}

	/** The note at a step, or REST past the end or on a hold. */
	public static int noteAt(int[] part, int step) {
		return step >= 0 && step < part.length && part[step] >= 0 ? part[step] : REST;
	}

	/** Whether the voice sings at a step: a note or a held one. */
	public static boolean sings(int[] voice, int step) {
		return step >= 0 && step < voice.length && voice[step] != REST;
	}

	/** Whether a step is in the chorus: ranges of steps, from (inclusive) and to (exclusive), in pairs. */
	public static boolean chorus(int[] ranges, int step) {
		for (int i = 0; i + 1 < ranges.length; i += 2) {
			if (step >= ranges[i] && step < ranges[i + 1]) {
				return true;
			}
		}

		return false;
	}

	/** How long the whole show lasts, from the press until the fish lies flat again. */
	public static int showTicks(int steps, int stepTicks) {
		return LEAD + steps * stepTicks + AFTER;
	}

	/** How far the fish has turned out, 0 (flat on the plaque) to 1, ticks after the press. */
	public static float turn(float ticks, int steps, int stepTicks) {
		float song = steps * (float) stepTicks;
		if (ticks <= 0.0F) {
			return 0.0F;
		}

		if (ticks < LEAD) {
			return ease(ticks / LEAD);
		}

		if (ticks < LEAD + song) {
			return 1.0F;
		}

		return ticks < LEAD + song + AFTER ? 1.0F - ease((ticks - LEAD - song) / AFTER) : 0.0F;
	}

	/** How wide the mouth is open, 0 to 1. A note opens it at once and it closes over the step; a held note keeps it open. */
	public static float mouth(int[] voice, int stepTicks, float ticks) {
		float sung = ticks - LEAD;
		if (sung < 0.0F || stepTicks <= 0) {
			return 0.0F;
		}

		int step = (int) Math.floor(sung / stepTicks);
		if (step >= voice.length) {
			return 0.0F;
		}

		float within = (sung - step * (float) stepTicks) / stepTicks;
		int word = voice[step];
		if (word == REST) {
			return 0.0F;
		}

		if (word == HOLD) {
			return 0.7F + 0.08F * (float) Math.sin(sung * 1.7);
		}

		boolean held = step + 1 < voice.length && voice[step + 1] == HOLD;
		float open = Math.min(1.0F, within / 0.2F);
		return held ? open : open * (1.0F - 0.75F * Math.max(0.0F, within - 0.2F) / 0.8F);
	}

	/** The tail's beat, -1 to 1: hard where the fish rests or in the chorus, light while it sings, none before or after. */
	public static float tail(int[] voice, int[] chorus, int stepTicks, float ticks) {
		float sung = ticks - LEAD;
		if (sung < 0.0F || stepTicks <= 0) {
			return 0.0F;
		}

		int step = (int) Math.floor(sung / stepTicks);
		if (step >= voice.length) {
			return 0.0F;
		}

		float strength = !sings(voice, step) || chorus(chorus, step) ? 1.0F : 0.3F;
		return strength * (float) Math.sin(sung * 0.85);
	}

	/** How puffed up a pufferfish is, 0 to 1: up over a few ticks as the chorus starts, down as it ends. */
	public static float puff(int[] chorus, int stepTicks, float ticks) {
		float sung = ticks - LEAD;
		float best = 0.0F;
		for (int i = 0; i + 1 < chorus.length; i += 2) {
			float from = chorus[i] * (float) stepTicks;
			float to = chorus[i + 1] * (float) stepTicks;
			if (sung >= from && sung < to) {
				best = Math.max(best, Math.min(1.0F, (sung - from) / PUFF_TICKS));
			} else if (sung >= to) {
				best = Math.max(best, Math.max(0.0F, 1.0F - (sung - to) / PUFF_TICKS));
			}
		}

		return best;
	}

	/** A twitch of a fish with a dead battery: a small turn out and back. */
	public static float twitchTurn(float ticks) {
		return ticks <= 0.0F || ticks >= TWITCH ? 0.0F : 0.3F * (float) Math.sin(Math.PI * ticks / TWITCH);
	}

	/** A twitch's tail: a couple of weak flaps. */
	public static float twitchTail(float ticks) {
		return ticks <= 0.0F || ticks >= TWITCH ? 0.0F : (1.0F - ticks / TWITCH) * (float) Math.sin(ticks * 1.6);
	}

	private static float ease(float t) {
		float c = Math.max(0.0F, Math.min(1.0F, t));
		return c * c * (3.0F - 2.0F * c);
	}
}
