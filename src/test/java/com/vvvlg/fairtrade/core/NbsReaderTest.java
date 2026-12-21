package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class NbsReaderTest {
	/** Builds a little song in Note Block Studio's newest format (5). Notes: {tick, instrument, key}, sorted by tick. */
	private static byte[] song(String name, int tempo, int[]... notes) {
		Out out = new Out();
		out.shortLe(0);
		out.out.write(5);
		out.out.write(16);
		out.shortLe(notes.length == 0 ? 0 : notes[notes.length - 1][0] + 1);
		out.shortLe(4);
		out.string(name);
		out.string("");
		out.string("");
		out.string("");
		out.shortLe(tempo);
		out.out.write(0);
		out.out.write(10);
		out.out.write(4);
		for (int i = 0; i < 5; i++) {
			out.intLe(0);
		}

		out.string("");
		out.out.write(0);
		out.out.write(0);
		out.shortLe(0);
		int tick = -1;
		int i = 0;
		while (i < notes.length) {
			out.shortLe(notes[i][0] - tick);
			tick = notes[i][0];
			int layer = -1;
			int at = 0;
			while (i < notes.length && notes[i][0] == tick) {
				out.shortLe(at - layer);
				layer = at++;
				out.out.write(notes[i][1]);
				out.out.write(notes[i][2]);
				out.out.write(100);
				out.out.write(100);
				out.shortLe(0);
				i++;
			}

			out.shortLe(0);
		}

		out.shortLe(0);
		return out.out.toByteArray();
	}

	@Test
	void readsTheTuneAndTheBand() throws IOException {
		// Tempo 10 ticks a second: a step of two game ticks. A harp tune, a bass under it, a snare and a custom instrument.
		byte[] data = song("Pier Song", 1000, new int[] {0, 0, 45}, new int[] {0, 1, 33}, new int[] {0, 3, 40}, new int[] {2, 0, 47},
			new int[] {3, 16, 50}, new int[] {4, 0, 30});
		NbsReader.Score score = NbsReader.read(data, 6000);
		assertEquals("Pier Song", score.title());
		assertEquals(2, score.stepTicks());
		assertEquals(5, score.steps());
		assertEquals("12 . 14 . 9", score.voice(), "the highest tuned note is the voice; a key below the block's is moved an octave up");
		assertEquals(2, score.parts().size());
		assertEquals("bass", score.parts().get(0).instrument());
		assertEquals("0 . . . .", score.parts().get(0).notes());
		assertEquals("snare", score.parts().get(1).instrument());
		assertTrue(FishScore.valid(score.voice()));
	}

	@Test
	void cutsLongSongs() throws IOException {
		NbsReader.Score score = NbsReader.read(song("", 500, new int[] {0, 0, 40}, new int[] {100, 0, 41}), 40);
		assertEquals(1, score.steps(), "a song past the longest is cut there");
	}

	@Test
	void turnsAwayWhatIsNoSong() {
		assertThrows(IOException.class, () -> NbsReader.read(new byte[] {1, 2, 3}, 6000));
		assertThrows(IOException.class, () -> NbsReader.read(song("Empty", 1000), 6000));
	}

	private static final class Out {
		final ByteArrayOutputStream out = new ByteArrayOutputStream();

		void shortLe(int value) {
			this.out.write(value & 0xFF);
			this.out.write(value >> 8 & 0xFF);
		}

		void intLe(int value) {
			this.shortLe(value & 0xFFFF);
			this.shortLe(value >>> 16);
		}

		void string(String text) {
			byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
			this.intLe(bytes.length);
			this.out.write(bytes, 0, bytes.length);
		}
	}
}
