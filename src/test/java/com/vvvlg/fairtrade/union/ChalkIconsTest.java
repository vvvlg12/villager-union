package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

class ChalkIconsTest {
	private static final List<String> VANILLA = List.of("armorer", "butcher", "cartographer", "cleric", "farmer", "fisherman", "fletcher",
		"leatherworker", "librarian", "mason", "nitwit", "shepherd", "toolsmith", "weaponsmith");

	@Test
	void everyProfessionOfVanillasHasASignOfItsOwn() {
		Set<List<ChalkIcons.Stroke>> seen = new HashSet<>();
		for (String profession : VANILLA) {
			List<ChalkIcons.Stroke> icon = ChalkIcons.profession("minecraft:" + profession);
			assertNotSame(ChalkIcons.UNKNOWN, icon, profession);
			assertTrue(seen.add(icon), profession + " shares its sign");
		}

		List<String> withSigns = new ArrayList<>(VANILLA);
		withSigns.add("none");
		assertEquals(withSigns.stream().sorted().toList(), ChalkIcons.professions());
		// No work yet, another mod's work, or something that isn't a profession at all: a question mark.
		assertSame(ChalkIcons.UNKNOWN, ChalkIcons.profession(""));
		assertSame(ChalkIcons.UNKNOWN, ChalkIcons.profession("minecraft:none"));
		assertSame(ChalkIcons.UNKNOWN, ChalkIcons.profession("mymod:potter"));
		assertSame(ChalkIcons.UNKNOWN, ChalkIcons.profession("librarian"));
		assertSame(ChalkIcons.NITWIT, ChalkIcons.profession("minecraft:nitwit"));
	}

	@Test
	void everySignIsAFewStrokesInsideTheGrid() {
		List<List<ChalkIcons.Stroke>> all = new ArrayList<>();
		for (String profession : ChalkIcons.professions()) {
			all.add(ChalkIcons.profession("minecraft:" + profession));
		}

		for (UnionJournal.Kind kind : UnionJournal.Kind.values()) {
			all.add(ChalkIcons.of(kind));
		}

		all.addAll(ChalkIcons.CAUSES);
		for (List<ChalkIcons.Stroke> icon : all) {
			assertTrue(icon.size() >= ChalkIcons.MIN_STROKES && icon.size() <= ChalkIcons.MAX_STROKES, icon.size() + " strokes: " + icon);
			for (ChalkIcons.Stroke stroke : icon) {
				for (int point : new int[] {stroke.x0(), stroke.y0(), stroke.x1(), stroke.y1()}) {
					assertTrue(point >= 0 && point < ChalkIcons.GRID, "off the grid: " + stroke);
				}

				assertFalse(stroke.x0() == stroke.x1() && stroke.y0() == stroke.y1(), "a stroke of no length: " + stroke);
			}
		}
	}

	@Test
	void everyCauseAndLineOfTheJournalHasItsSign() {
		// A sign for each cause, then one for "from before".
		assertEquals(UnionState.Cause.values().length + 1, ChalkIcons.CAUSES.size());
		assertSame(ChalkIcons.BED, ChalkIcons.CAUSES.get(UnionState.Cause.HOMES.ordinal()));
		assertSame(ChalkIcons.BED, ChalkIcons.of(UnionJournal.Kind.HOMES));
		assertSame(ChalkIcons.LOCK, ChalkIcons.of(UnionJournal.Kind.CELLS));
		assertEquals(8, new HashSet<>(ChalkIcons.CAUSES).size());
	}

	@Test
	void aSignIsDrawnAtAnySize() {
		assertEquals(0, ChalkIcons.scale(0, 8));
		assertEquals(7, ChalkIcons.scale(11, 8));
		assertEquals(11, ChalkIcons.scale(11, 12));
		assertEquals(6, ChalkIcons.scale(6, 12));
		assertEquals(4, ChalkIcons.scale(6, 8));
	}
}
