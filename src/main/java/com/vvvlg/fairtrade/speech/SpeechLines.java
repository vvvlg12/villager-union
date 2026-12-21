package com.vvvlg.fairtrade.speech;

import java.util.List;
import java.util.stream.Stream;

/**
 * The villagers' lines said often enough to have a few ways of saying them: each a lang key with its number after it
 * (".1" to the count), one picked at random, never the same twice in a row ({@link LinePicker}).
 */
public final class SpeechLines {
	/** A family of lines: the key up to the number, with its dot ("fairtrade.order.busy."), and how many there are. */
	public record Family(String prefix, int variants) {
		public String key(int variant) {
			return this.prefix + variant;
		}
	}

	public static final Family MASTERED = new Family("fairtrade.order.mastered.", 3);
	/** The singing fish woke a villager up; sung too often for a villager's liking. */
	public static final Family FISH_WOKEN = new Family("fairtrade.fish.woken.", 4);
	public static final Family FISH_ANNOYED = new Family("fairtrade.fish.annoyed.", 4);
	/** The village's protest against a singing fish: the warning the night before, the chants, the cheer once it is gone. */
	public static final Family FISH_PROTEST_TOMORROW = new Family("fairtrade.fish.protest.tomorrow.", 3);
	public static final Family FISH_PROTEST = new Family("fairtrade.fish.protest.chant.", 6);
	public static final Family FISH_PROTEST_WON = new Family("fairtrade.fish.protest.won.", 3);
	/** A villager's favourite song: glad to hear it, asking for it (the song's title as an argument), glad it was played. */
	public static final Family FISH_FAVORITE = new Family("fairtrade.fish.favorite.", 4);
	public static final Family FISH_REQUEST = new Family("fairtrade.fish.request.", 3);
	public static final Family FISH_REQUEST_DONE = new Family("fairtrade.fish.request_done.", 3);
	/** A villager woken by a fish's morning song that isn't its favourite. */
	public static final Family FISH_ALARM = new Family("fairtrade.fish.alarm.grumble.", 3);
	/** A villager who hates singing fish, at any song. */
	public static final Family FISH_HATER = new Family("fairtrade.fish.hater.", 4);
	/** The elder handing a village's bell to a player. */
	public static final Family HANDOVER = new Family("fairtrade.elder.handover.", 3);
	public static final Family BUSY = new Family("fairtrade.order.busy.", 3);
	public static final Family BREAK_OVER = new Family("fairtrade.order.break_over.", 3);
	public static final Family ON_BREAK = new Family("fairtrade.order.on_break.", 3);
	public static final Family STRIKING = new Family("fairtrade.union.striking.", 3);
	public static final Family BOYCOTTING = new Family("fairtrade.union.boycotting.", 3);
	public static final Family REFUSAL = new Family("fairtrade.petition.refusal.", 4);
	public static final Family THANKS = new Family("fairtrade.union.thanks.speech.thanks.", 3);
	public static final Family CRAFTING_STARTED = new Family("fairtrade.crafting.started.", 3);
	public static final Family CRAFTING_BUSY = new Family("fairtrade.crafting.busy.", 3);
	/** A master asked to repair something (0.5.1). */
	public static final Family REPAIR_NETHERITE = new Family("fairtrade.repair.netherite.", 5);
	public static final Family REPAIR_NOT_MINE = new Family("fairtrade.repair.not_mine.", 5);
	public static final Family REPAIR_NOT_WORN = new Family("fairtrade.repair.not_worn.", 5);
	public static final Family REPAIR_TOO_GREEN = new Family("fairtrade.repair.too_green.", 5);
	public static final Family REPAIR_STEP = new Family("fairtrade.repair.step.", 5);
	public static final Family REPAIR_NO_SHOP = new Family("fairtrade.repair.no_shop.", 5);
	public static final Family REPAIR_BUSY = new Family("fairtrade.repair.busy.", 5);
	public static final Family REPAIR_QUOTE = new Family("fairtrade.repair.quote.", 5);
	public static final Family REPAIR_NO_EMERALDS = new Family("fairtrade.repair.no_emeralds.", 5);
	public static final Family REPAIR_TAKEN = new Family("fairtrade.repair.taken.", 5);
	public static final Family REPAIR_NOT_HERE = new Family("fairtrade.repair.not_here.", 5);
	public static final Family REPAIR_CALLED_OFF = new Family("fairtrade.repair.called_off.", 5);
	public static final Family REPAIR_NOT_READY = new Family("fairtrade.repair.not_ready.", 5);
	public static final Family REPAIR_DONE = new Family("fairtrade.repair.done.", 5);
	/** Greetings in words (0.5.1), with the gesture: no neutral line, the gesture says it. */
	public static final Family GREET_BOW = new Family("fairtrade.greeting.bow.", 8);
	public static final Family GREET_NOD = new Family("fairtrade.greeting.nod.", 8);
	public static final Family GREET_COLD = new Family("fairtrade.greeting.cold.", 8);
	/** The keeper's tip about a cheaper offer (0.5.1). */
	public static final Family TIP = new Family("fairtrade.perks.tip.", 5);
	/** Rally chants: one family for each demand, and for a broken promise and a rally of thanks. */
	public static final int CHANTS = 4;
	public static final List<String> CHANT_TOPICS = List.of("prisoners", "killing", "overwork", "children", "homes", "broken", "thanks");
	/** Chants naming the villager they are for, in Russian's dative ("Свободу библиотекарю!"). */
	public static final List<String> PERSONAL_TOPICS = List.of("free", "bed", "station");
	/** Trade feedback, one family for each state of a villager ({@code TraderState}'s key). */
	public static final int STATE_LINES = 4;

	private SpeechLines() {
	}

	public static Family chant(String topic) {
		return new Family("fairtrade.union.chant." + topic + ".", CHANTS);
	}

	public static Family state(String state) {
		return new Family("fairtrade.state." + state + ".", STATE_LINES);
	}

	/** Every family of fixed lines, for the lang files' test. */
	public static List<Family> all() {
		List<Family> fixed = List.of(MASTERED, HANDOVER, BUSY, BREAK_OVER, ON_BREAK, STRIKING, BOYCOTTING, REFUSAL, THANKS, CRAFTING_STARTED, CRAFTING_BUSY,
			REPAIR_NETHERITE, REPAIR_NOT_MINE, REPAIR_NOT_WORN, REPAIR_TOO_GREEN, REPAIR_STEP, REPAIR_NO_SHOP, REPAIR_BUSY, REPAIR_QUOTE, REPAIR_NO_EMERALDS,
			REPAIR_TAKEN, REPAIR_NOT_HERE, REPAIR_CALLED_OFF, REPAIR_NOT_READY, REPAIR_DONE, GREET_BOW, GREET_NOD, GREET_COLD, TIP);
		return Stream.concat(fixed.stream(), Stream.concat(CHANT_TOPICS.stream(), PERSONAL_TOPICS.stream()).map(SpeechLines::chant)).toList();
	}
}
