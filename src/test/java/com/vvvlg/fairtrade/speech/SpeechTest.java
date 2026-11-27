package com.vvvlg.fairtrade.speech;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import com.vvvlg.fairtrade.union.UnionState;

import org.junit.jupiter.api.Test;

class SpeechTest {
	@Test
	void aLineIsNeverSaidTwiceInARow() {
		LinePicker picker = new LinePicker();
		Random random = new Random(7);
		Set<Integer> seen = new HashSet<>();
		int before = picker.pick("fairtrade.state.away", 4, random::nextInt);
		for (int i = 0; i < 500; i++) {
			int now = picker.pick("fairtrade.state.away", 4, random::nextInt);
			assertNotEquals(before, now);
			assertTrue(now >= 1 && now <= 4);
			seen.add(now);
			before = now;
		}

		// Every variant comes up.
		assertEquals(Set.of(1, 2, 3, 4), seen);
		// Each line on its own: another line may well start with the same number.
		assertEquals(1, new LinePicker().pick("a", 1, random::nextInt));
		LinePicker two = new LinePicker();
		int first = two.pick("b", 2, bound -> 0);
		assertEquals(1, first);
		assertEquals(2, two.pick("b", 2, bound -> 0));
		assertEquals(1, two.pick("b", 2, bound -> 0));
		// A line with fewer variants than last time still picks one of its own.
		LinePicker shrunk = new LinePicker();
		shrunk.pick("c", 5, bound -> 4);
		assertTrue(shrunk.pick("c", 3, bound -> bound - 1) <= 3);
	}

	@Test
	void aRallyChantsOnlyEverySoOften() {
		assertTrue(ChantSchedule.due(100L, -1L, 6));
		assertFalse(ChantSchedule.due(219L, 100L, 6));
		assertTrue(ChantSchedule.due(220L, 100L, 6));
		// The config can't make it spam: two seconds at least.
		assertFalse(ChantSchedule.due(139L, 100L, 0));
		assertTrue(ChantSchedule.due(140L, 100L, 0));
		// The clock set back: it chants again rather than going quiet for good.
		assertTrue(ChantSchedule.due(50L, 100L, 6));
	}

	@Test
	void sometimesAChorus() {
		// A lone villager: one voice.
		assertEquals(List.of(0), ChantSchedule.voices(1, bound -> 0));
		assertEquals(List.of(), ChantSchedule.voices(0, bound -> 0));
		// Not a chorus (the roll isn't 0): one voice.
		assertEquals(List.of(0), ChantSchedule.voices(6, bound -> bound - 1 == ChantSchedule.CHORUS_ONE_IN - 1 ? 1 : 0));
		Random random = new Random(3);
		int choruses = 0;
		for (int i = 0; i < 2000; i++) {
			List<Integer> voices = ChantSchedule.voices(3, random::nextInt);
			assertTrue(voices.size() >= 1 && voices.size() <= 3);
			assertEquals(0, voices.getFirst());
			for (int v = 1; v < voices.size(); v++) {
				int gap = voices.get(v) - voices.get(v - 1);
				assertTrue(gap >= ChantSchedule.CHORUS_GAP && gap <= ChantSchedule.CHORUS_GAP + ChantSchedule.CHORUS_JITTER, "gap " + gap);
			}

			choruses += voices.size() > 1 ? 1 : 0;
		}

		// About one in four.
		assertTrue(choruses > 380 && choruses < 620, "choruses " + choruses);
		// Never more voices than villagers, nor than the most.
		for (int i = 0; i < 500; i++) {
			assertTrue(ChantSchedule.voices(10, random::nextInt).size() <= ChantSchedule.MAX_CHORUS);
			assertTrue(ChantSchedule.voices(2, random::nextInt).size() <= 2);
		}
	}

	@Test
	void aBubbleFadesInAndOutAndShakesWhenChanted() {
		assertEquals(0.0, BubbleMath.alpha(0, 3000), 1.0E-9);
		assertEquals(0.5, BubbleMath.alpha(BubbleMath.FADE_IN / 2, 3000), 1.0E-9);
		assertEquals(1.0, BubbleMath.alpha(1500, 3000), 1.0E-9);
		assertEquals(0.5, BubbleMath.alpha(3000 - BubbleMath.FADE_OUT / 2, 3000), 1.0E-9);
		assertEquals(0.0, BubbleMath.alpha(3000, 3000), 1.0E-9);
		assertEquals(0.0, BubbleMath.alpha(-5, 3000), 1.0E-9);
		for (long age = 0; age < 3000; age += 37) {
			double[] shake = BubbleMath.shake(age);
			assertTrue(Math.abs(shake[0]) <= BubbleMath.SHAKE + 1.0E-9 && Math.abs(shake[1]) <= BubbleMath.SHAKE + 1.0E-9);
		}

		assertNotEquals(BubbleMath.shake(10)[0], BubbleMath.shake(40)[0]);
		assertTrue(BubbleMath.heard(16.0) && !BubbleMath.heard(16.5));
		// About three seconds; a long line a little longer, never for ages.
		assertEquals(BubbleMath.MIN_TICKS, BubbleMath.ticks(5));
		assertTrue(BubbleMath.ticks(60) > BubbleMath.MIN_TICKS);
		assertEquals(BubbleMath.MAX_TICKS, BubbleMath.ticks(500));
	}

	@Test
	void namesAreColoredByProfessionAndBubblesByWhatIsSaid() {
		Set<Integer> colors = new HashSet<>();
		for (String profession : List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher", "leatherworker",
			"librarian", "mason", "nitwit", "shepherd", "toolsmith", "weaponsmith")) {
			int color = SpeechStyle.professionColor("minecraft:" + profession);
			assertNotEquals(SpeechStyle.OTHER, color, profession);
			colors.add(color);
		}

		// Each of its own.
		assertEquals(14, colors.size());
		assertEquals(SpeechStyle.professionColor("minecraft:none"), SpeechStyle.professionColor(""));
		assertEquals(SpeechStyle.OTHER, SpeechStyle.professionColor("mymod:potter"));
		assertEquals(SpeechStyle.OTHER, SpeechStyle.professionColor("librarian"));
		// A chant is bigger than what is said, and shakes.
		assertTrue(SpeechStyle.Look.CHANT.shakes() && !SpeechStyle.Look.SAY.shakes());
		assertTrue(SpeechStyle.Look.CHANT.scale() > SpeechStyle.Look.SAY.scale());
		assertEquals(SpeechStyle.Look.SAY, SpeechStyle.Look.byOrdinal(99));
		assertEquals(0x80123456, SpeechStyle.withAlpha(0xFF123456, 128 / 255.0));
		assertEquals(0x00123456, SpeechStyle.withAlpha(0x123456, -1.0));
		assertTrue(SpeechMode.BOTH.bubbles() && SpeechMode.BOTH.chat() && !SpeechMode.CHAT.bubbles() && !SpeechMode.BUBBLES.chat());
	}

	@Test
	void everyDemandHasItsChants() {
		for (UnionState.Reason reason : UnionState.Reason.values()) {
			// Hits are never a demand: no chants for them.
			assertTrue(!reason.rallies() || SpeechLines.CHANT_TOPICS.contains(reason.key()), reason.key());
		}

		assertTrue(SpeechLines.CHANTS >= 3 && SpeechLines.CHANTS <= 5);
		for (SpeechLines.Family family : SpeechLines.all()) {
			assertTrue(family.prefix().endsWith("."), family.prefix());
			assertTrue(family.variants() >= 3 && family.variants() <= 5, family.prefix());
		}

		assertEquals("fairtrade.union.chant.free.2", SpeechLines.chant("free").key(2));
	}
}
