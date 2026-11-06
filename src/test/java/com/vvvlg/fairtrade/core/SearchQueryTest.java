package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class SearchQueryTest {
	private static final List<String> LIBRARIAN = List.of("Librarian", "Bob", "Enchanted Book", "Emerald", "Book", "Mending");

	@Test
	void emptyQueryMatchesEverything() {
		assertTrue(SearchQuery.parse("").matches(LIBRARIAN));
		assertTrue(SearchQuery.parse("   ").matches(List.of()));
		assertTrue(SearchQuery.parse("").isEmpty());
	}

	@Test
	void caseInsensitivePartialWords() {
		assertTrue(SearchQuery.parse("mend").matches(LIBRARIAN));
		assertTrue(SearchQuery.parse("MENDING").matches(LIBRARIAN));
		assertFalse(SearchQuery.parse("efficiency").matches(LIBRARIAN));
	}

	@Test
	void everyWordMustMatchSomewhere() {
		assertTrue(SearchQuery.parse("mend lib").matches(LIBRARIAN));
		assertFalse(SearchQuery.parse("mend smith").matches(LIBRARIAN));
	}

	@Test
	void russianTextAndYo() {
		List<String> texts = List.of("Библиотекарь", "Починка", "Зачарованная книга");
		assertTrue(SearchQuery.parse("починка").matches(texts));
		assertTrue(SearchQuery.parse("ПОЧИН").matches(texts));
		assertTrue(SearchQuery.parse("Шёлковое").matches(List.of("Шелковое касание")));
		assertTrue(SearchQuery.parse("шелковое").matches(List.of("Шёлковое касание")));
	}

	@Test
	void matchesAnyHighlightsSingleOffers() {
		SearchQuery query = SearchQuery.parse("mend lib");
		assertTrue(query.matchesAny("Mending"));
		assertFalse(query.matchesAny("Paper"));
	}

	@Test
	void lettersInOrderFindAWordToo() {
		assertTrue(SearchQuery.parse("mndng").matches(LIBRARIAN));
		assertTrue(SearchQuery.parse("ench bk").matches(LIBRARIAN));
		assertTrue(SearchQuery.parse("бблт").matches(List.of("Библиотекарь")));
		assertFalse(SearchQuery.parse("ndng").matches(LIBRARIAN), "the first letter starts a word");
	}
}
