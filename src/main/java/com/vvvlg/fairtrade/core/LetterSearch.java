package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Search by letters, not word for word: each word typed matches when its letters appear in that order in the text,
 * starting at the beginning of one of its words. "уст" finds "Усталость", "fat rate" and "ftrt" find "Fatigue rate",
 * "smr" finds "Sick leave" only if it fits. Case, "ё" and punctuation don't matter.
 */
public final class LetterSearch {
	private LetterSearch() {
	}

	/** Whether every word of the query is found in the text; an empty query finds everything. */
	public static boolean matches(String query, String text) {
		List<String> words = words(query);
		if (words.isEmpty()) {
			return true;
		}

		List<String> textWords = words(text);
		String joined = String.join("", textWords);
		List<Integer> starts = new ArrayList<>();
		int at = 0;
		for (String word : textWords) {
			starts.add(at);
			at += word.length();
		}

		for (String word : words) {
			if (!found(word, joined, starts)) {
				return false;
			}
		}

		return true;
	}

	/** The word's first letter at the start of a word of the text, the rest after it in order (across words too). */
	private static boolean found(String word, String joined, List<Integer> starts) {
		for (int start : starts) {
			if (joined.charAt(start) != word.charAt(0)) {
				continue;
			}

			int i = start + 1;
			int matched = 1;
			while (matched < word.length() && i < joined.length()) {
				if (joined.charAt(i) == word.charAt(matched)) {
					matched++;
				}

				i++;
			}

			if (matched == word.length()) {
				return true;
			}
		}

		return false;
	}

	/** Lower case words of letters and digits; "ё" read as "е", the rest (spaces, "_", ".", ":") splits words. */
	static List<String> words(String text) {
		List<String> words = new ArrayList<>();
		StringBuilder word = new StringBuilder();
		for (char c : text.toLowerCase(Locale.ROOT).replace('ё', 'е').toCharArray()) {
			if (Character.isLetterOrDigit(c)) {
				word.append(c);
			} else if (!word.isEmpty()) {
				words.add(word.toString());
				word.setLength(0);
			}
		}

		if (!word.isEmpty()) {
			words.add(word.toString());
		}

		return words;
	}
}
