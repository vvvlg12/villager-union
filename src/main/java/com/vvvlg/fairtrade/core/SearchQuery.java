package com.vvvlg.fairtrade.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Case-insensitive search over a few texts, e.g. the market board filter: every word of the query has to
 * appear in one of the texts, so "mend lib" finds a librarian selling Mending.
 */
public final class SearchQuery {
	private final List<String> words;

	private SearchQuery(List<String> words) {
		this.words = words;
	}

	public static SearchQuery parse(String query) {
		String normalized = normalize(query);
		return new SearchQuery(normalized.isEmpty() ? List.of() : Arrays.asList(normalized.split("\\s+")));
	}

	public boolean isEmpty() {
		return this.words.isEmpty();
	}

	/** True if every word of the query occurs in at least one of the texts. An empty query matches anything. */
	public boolean matches(List<String> texts) {
		List<String> normalized = texts.stream().map(SearchQuery::normalize).toList();
		return this.words.stream().allMatch(word -> normalized.stream().anyMatch(text -> text.contains(word)));
	}

	/** True if a single text contains any word of the query, to highlight what matched. */
	public boolean matchesAny(String text) {
		String normalized = normalize(text);
		return this.words.stream().anyMatch(normalized::contains);
	}

	private static String normalize(String text) {
		// Russian "ё" is often typed as "е".
		return text.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
	}
}
