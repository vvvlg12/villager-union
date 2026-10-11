package com.vvvlg.fairtrade.union;

import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * How a line of the union tablet's journal is written: the lang key of each kind of entry, and how it names the villager
 * it is about. Russian names the villager differently after "with" and as the one something was done to ("traded with
 * a locked up librarian", "hit a librarian"), so each of vanilla's professions has a key for each form; another mod's
 * profession goes by its own name, in a form that needs no case.
 */
public final class JournalWords {
	/** Vanilla's professions, by their path. */
	private static final Set<String> PROFESSIONS = Set.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher",
		"leatherworker", "librarian", "mason", "nitwit", "shepherd", "toolsmith", "weaponsmith", "none");
	private static final String VANILLA = "minecraft:";

	private JournalWords() {
	}

	/** How a line names the villager it is about. */
	public enum Form {
		/** After "with": traded with a librarian locked up. */
		WITH("with"),
		/** As the one something was done to: hit a librarian. */
		WHOM("whom"),
		/** As the one something is for (Russian's dative): freedom to the librarian. */
		TO("to"),
		/** The line doesn't name anybody. */
		NONE("");

		private final String key;

		Form(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	/** The lang key of the line, with the villager's name (in the kind's form) as its argument when it has one. */
	public static String key(UnionJournal.Kind kind) {
		return "fairtrade.journal." + kind.key();
	}

	/** How the line of this kind names the villager. */
	public static Form form(UnionJournal.Kind kind) {
		return switch (kind) {
			case CELLS, BOATS -> Form.WITH;
			case OVERWORK, KILLING, HIT, HOMES -> Form.WHOM;
			default -> Form.NONE;
		};
	}

	/**
	 * The lang key of the villager's name in the form: a child, a profession of vanilla's ("minecraft:librarian"), a
	 * villager of no profession (""); null for another mod's profession, see {@link #otherKey}.
	 */
	public static @Nullable String whoKey(String who, Form form) {
		if (form == Form.NONE) {
			return null;
		}

		if (who.equals(UnionJournal.Entry.CHILD)) {
			return "fairtrade.journal.who.child." + form.key();
		}

		String path = who.isEmpty() ? "none" : who.startsWith(VANILLA) ? who.substring(VANILLA.length()) : null;
		return path != null && PROFESSIONS.contains(path) ? "fairtrade.journal.who." + path + "." + form.key() : null;
	}

	/** The lang key for another mod's profession in the form, with the profession's own name as its argument. */
	public static String otherKey(Form form) {
		return "fairtrade.journal.who.other." + form.key();
	}

	/** The lang key the profession's own name has: "entity.mymod.villager.potter" for "mymod:potter". */
	public static String professionKey(String who) {
		int colon = who.indexOf(':');
		return colon < 0 ? "entity.minecraft.villager." + who : "entity." + who.substring(0, colon) + ".villager." + who.substring(colon + 1);
	}

	/** How many times, after the line: " ×3"; nothing for once. */
	public static String times(int count) {
		return count > 1 ? " ×" + count : "";
	}

	/** A change of points as creative shows it: "+3", "-1", "0". */
	public static String signed(int delta) {
		return delta > 0 ? "+" + delta : Integer.toString(delta);
	}
}
