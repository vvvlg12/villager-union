package com.vvvlg.fairtrade.speech;

import java.util.HashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;

/**
 * Picks one of a line's variants at random ("fairtrade.state.away.1" to ".4"), never the one picked the last time for
 * the same line while there are two or more: a villager doesn't say the same thing twice in a row.
 */
public final class LinePicker {
	private final Map<String, Integer> last = new HashMap<>();

	/**
	 * @param key       the line, without its number
	 * @param variants  how many there are
	 * @param random    a number from 0 to just below the bound it is given
	 * @return the variant's number, from 1
	 */
	public int pick(String key, int variants, IntUnaryOperator random) {
		if (variants <= 1) {
			this.last.put(key, 1);
			return 1;
		}

		Integer before = this.last.get(key);
		int choice;
		if (before == null || before < 1 || before > variants) {
			choice = 1 + random.applyAsInt(variants);
		} else {
			// One of the others, all as likely.
			choice = 1 + random.applyAsInt(variants - 1);
			if (choice >= before) {
				choice++;
			}
		}

		this.last.put(key, choice);
		return choice;
	}

	/** Forgets what was said (the server stopped). */
	public void clear() {
		this.last.clear();
	}
}
