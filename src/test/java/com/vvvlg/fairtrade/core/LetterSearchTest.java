package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class LetterSearchTest {
	@Test
	void aFewLettersFindTheSetting() {
		assertTrue(LetterSearch.matches("уст", "Усталость за час работы"));
		assertTrue(LetterSearch.matches("УСТАЛ", "Усталость за час работы"));
		assertTrue(LetterSearch.matches("устч", "Усталость за час работы"), "letters in order, across words");
		assertTrue(LetterSearch.matches("fat rate", "Fatigue per hour of work (rate)"));
		assertTrue(LetterSearch.matches("ftg", "Fatigue"));
		assertTrue(LetterSearch.matches("work_rate", "laws.work_rate"), "the setting's key works too");
		assertTrue(LetterSearch.matches("елка", "Ёлка"));
		assertTrue(LetterSearch.matches("", "anything"));
		assertTrue(LetterSearch.matches("  ", "anything"));
	}

	@Test
	void notJustAnyLetters() {
		// The first letter starts a word: "тал" is not the start of "Усталость".
		assertFalse(LetterSearch.matches("тал", "Усталость"));
		assertFalse(LetterSearch.matches("цены", "Усталость за час работы"));
		assertFalse(LetterSearch.matches("fat zzz", "Fatigue rate"), "every word typed must be found");
		assertFalse(LetterSearch.matches("rateq", "rate"));
	}
}
