package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class FishScoreTest {
	private static final String[] SONGS = {"reed_waltz", "glub_boogie", "old_pier_shanty", "bucket_lullaby", "shiny_scales_twist",
		"fishermans_morning", "snowy_scales", "cod_fado", "salmon_leap_jig", "coral_calypso", "fugu_lanterns", "golden_lantern",
		"lighthouse_blues", "sunken_bell_waltz", "kelp_forest_polka", "starfish_serenade", "union_anthem"};

	@Test
	void readsNotesRestsAndHolds() {
		assertArrayEquals(new int[] {0, FishScore.HOLD, FishScore.REST, 24}, FishScore.parse("0 - . | 24"));
		assertArrayEquals(new int[] {FishScore.REST, FishScore.REST}, FishScore.parse("25 x"));
		assertTrue(FishScore.valid("0 - . | 24"));
		assertFalse(FishScore.valid("25"));
		assertFalse(FishScore.valid("la"));
	}

	@Test
	void pitchesAsANoteBlock() {
		assertEquals(0.5F, FishScore.pitch(0), 1.0E-4F);
		assertEquals(1.0F, FishScore.pitch(12), 1.0E-4F);
		assertEquals(2.0F, FishScore.pitch(24), 1.0E-4F);
	}

	@Test
	void holdsAreSungButNotPlayed() {
		int[] voice = FishScore.parse("12 - .");
		assertEquals(12, FishScore.noteAt(voice, 0));
		assertEquals(FishScore.REST, FishScore.noteAt(voice, 1));
		assertTrue(FishScore.sings(voice, 1));
		assertFalse(FishScore.sings(voice, 2));
		assertFalse(FishScore.sings(voice, 3));
	}

	@Test
	void turnsOutSingsAndLiesFlat() {
		int steps = 10;
		int step = 3;
		assertEquals(0.0F, FishScore.turn(0, steps, step));
		assertEquals(1.0F, FishScore.turn(FishScore.LEAD + 5, steps, step));
		assertEquals(0.0F, FishScore.turn(FishScore.showTicks(steps, step), steps, step));
		assertEquals(FishScore.LEAD + steps * step + FishScore.AFTER, FishScore.showTicks(steps, step));
	}

	@Test
	void mouthOpensOnANoteAndShutsOnARest() {
		int[] voice = FishScore.parse("12 . 12 -");
		float lead = FishScore.LEAD;
		assertEquals(0.0F, FishScore.mouth(voice, 4, lead - 1));
		assertTrue(FishScore.mouth(voice, 4, lead + 1) > 0.9F);
		assertEquals(0.0F, FishScore.mouth(voice, 4, lead + 5));
		// A held note stays open to the end of its step.
		assertEquals(1.0F, FishScore.mouth(voice, 4, lead + 11), 1.0E-4F);
		assertTrue(FishScore.mouth(voice, 4, lead + 13) > 0.5F);
	}

	@Test
	void puffsUpInTheChorus() {
		int[] chorus = {2, 4};
		float lead = FishScore.LEAD;
		assertEquals(0.0F, FishScore.puff(chorus, 3, lead + 1));
		assertEquals(1.0F, FishScore.puff(chorus, 3, lead + 6 + 5));
		assertEquals(0.0F, FishScore.puff(chorus, 3, lead + 12 + 10));
		assertTrue(FishScore.chorus(chorus, 3));
		assertFalse(FishScore.chorus(chorus, 4));
	}

	/** The songs the mod brings: every part as long as the voice, the chorus inside the song, notes the fish can sing. */
	@Test
	void theModsSongsFitTogether() throws Exception {
		for (String name : SONGS) {
			String path = "/data/fairtrade/fairtrade/fish_songs/" + name + ".json";
			try (InputStream in = FishScoreTest.class.getResourceAsStream(path)) {
				assertNotNull(in, path);
				JsonObject song = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
				String voice = song.get("voice").getAsString();
				assertTrue(FishScore.valid(voice), name);
				int steps = FishScore.parse(voice).length;
				for (JsonElement part : song.getAsJsonArray("parts")) {
					String notes = part.getAsJsonObject().get("notes").getAsString();
					assertTrue(FishScore.valid(notes), name);
					assertEquals(steps, FishScore.parse(notes).length, name + ": a part isn't as long as the voice");
				}

				for (JsonElement range : song.getAsJsonArray("chorus")) {
					int to = range.getAsJsonArray().get(1).getAsInt();
					assertTrue(to <= steps, name + ": the chorus runs past the song");
				}

				int ticks = steps * (song.has("step") ? song.get("step").getAsInt() : 3) * (song.has("repeat") ? song.get("repeat").getAsInt() : 1);
				assertTrue(ticks >= 200 && ticks <= 320, name + ": " + ticks / 20.0 + " s, not 10 to 16");
			}
		}
	}
}
