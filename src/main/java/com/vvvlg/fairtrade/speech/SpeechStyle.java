package com.vvvlg.fairtrade.speech;

import java.util.Map;

/**
 * How a villager's line looks, without the game: the bubble of each kind of line, and the color of each profession's
 * name in chat ("[Librarian] ...").
 */
public final class SpeechStyle {
	/** A name of another mod's profession, or of no profession at all. */
	public static final int OTHER = 0xFFFFFF;
	private static final String VANILLA = "minecraft:";
	private static final Map<String, Integer> PROFESSIONS = Map.ofEntries(
		Map.entry("armorer", 0x9FB4C7),
		Map.entry("butcher", 0xE57373),
		Map.entry("cartographer", 0x64B5F6),
		Map.entry("cleric", 0xBA68C8),
		Map.entry("farmer", 0xAED581),
		Map.entry("fisherman", 0x4DD0E1),
		Map.entry("fletcher", 0xD7A86E),
		Map.entry("leatherworker", 0xC8956B),
		Map.entry("librarian", 0xFFD54F),
		Map.entry("mason", 0xBDBDBD),
		Map.entry("nitwit", 0x9CCC65),
		Map.entry("shepherd", 0xF5F5F5),
		Map.entry("toolsmith", 0x80CBC4),
		Map.entry("weaponsmith", 0xFF8A65),
		Map.entry("none", 0xBCAAA4)
	);

	private SpeechStyle() {
	}

	/** What kind of line it is, which tells how its bubble looks. */
	public enum Look {
		/** Said: paper and ink, like the mod's papers. */
		SAY(0xF1E4C3, 0x2E2418, 1.0F, false),
		/** Shouted at a rally: bigger, red with anger, shaking. */
		CHANT(0xB3261E, 0xFFF4E0, 1.3F, true),
		/** Cheered at a rally for a player: bigger and green. */
		CHEER(0x2E7D32, 0xF1FFE8, 1.2F, false);

		private final int background;
		private final int text;
		private final float scale;
		private final boolean shakes;

		Look(int background, int text, float scale, boolean shakes) {
			this.background = background;
			this.text = text;
			this.scale = scale;
			this.shakes = shakes;
		}

		/** The bubble's color, RGB. */
		public int background() {
			return this.background;
		}

		/** The words' color, RGB. */
		public int text() {
			return this.text;
		}

		/** How much bigger than a name tag. */
		public float scale() {
			return this.scale;
		}

		public boolean shakes() {
			return this.shakes;
		}

		public static Look byOrdinal(int ordinal) {
			Look[] looks = values();
			return ordinal >= 0 && ordinal < looks.length ? looks[ordinal] : SAY;
		}
	}

	/**
	 * The color of a villager's name in chat by its profession ("minecraft:librarian"; "" for none, as the union's
	 * journal writes it); white for another mod's profession.
	 */
	public static int professionColor(String profession) {
		String path = profession.isEmpty() ? "none" : profession.startsWith(VANILLA) ? profession.substring(VANILLA.length()) : null;
		Integer color = path != null ? PROFESSIONS.get(path) : null;
		return color != null ? color : OTHER;
	}

	/** A color with an opacity from 0 to 1, as ARGB. */
	public static int withAlpha(int rgb, double alpha) {
		int a = (int) Math.round(Math.clamp(alpha, 0.0, 1.0) * 255.0);
		return a << 24 | rgb & 0xFFFFFF;
	}
}
