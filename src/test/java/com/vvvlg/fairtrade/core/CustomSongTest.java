package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class CustomSongTest {
	@Test
	void aTuneSurvivesBeingWrittenDownAndReadBack() {
		CustomSong song = new CustomSong("Cod's Lament", 4, CustomSong.voiceOf(new int[] {12, -1, 14, 16, -1, -1, 24, 0}));
		CustomSong back = CustomSong.parse(song.encode(), 64);
		assertNotNull(back);
		assertEquals(song, back);
		assertEquals("12 . 14 16 . . 24 0", back.voice());
	}

	@Test
	void badLinesAreRefused() {
		assertNull(CustomSong.parse("nonsense", 64));
		assertNull(CustomSong.parse("4|12 14|", 64), "no title");
		assertNull(CustomSong.parse("1|12 14|Fast", 64), "too fast");
		assertNull(CustomSong.parse("11|12 14|Slow", 64), "too slow");
		assertNull(CustomSong.parse("4|12 30|Wild", 64), "a note above the range");
		assertNull(CustomSong.parse("4|12 x|Wild", 64), "not a note");
		assertNull(CustomSong.parse("4|. . .|Silence", 64), "no note at all");
		assertNull(CustomSong.parse("4|12 14 16|Long", 2), "longer than allowed");
		assertNull(CustomSong.parse("4|12 - 14|Holds", 64), "holds are not for composers");
	}

	@Test
	void theTitleIsCleanedAndCut() {
		assertEquals("Fish Song", CustomSong.clean("  Fish   Song  "));
		assertEquals("Fish Song", CustomSong.clean("Fish|Song;\n").replace("FishSong", "Fish Song"));
		assertEquals(CustomSong.TITLE_LENGTH, CustomSong.clean("a".repeat(100)).length());
		assertEquals("", CustomSong.clean("|;\n"));
	}

	@Test
	void aTitleMayHoldTheSeparatorOnlyAsText() {
		CustomSong song = CustomSong.parse("4|12 14|A|B", 64);
		assertNotNull(song);
		assertEquals("AB", song.title());
	}

	@Test
	void differentTunesHaveDifferentIds() {
		CustomSong a = new CustomSong("A", 4, "1 2 3");
		CustomSong b = new CustomSong("A", 4, "1 2 4");
		assertNotEquals(a.id(), b.id());
		assertEquals(a.id(), new CustomSong("A", 4, "1 2 3").id());
	}
}
