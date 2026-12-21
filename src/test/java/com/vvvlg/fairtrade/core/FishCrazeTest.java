package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

class FishCrazeTest {
	private static final long DAY = 24000L;

	@Test
	void oneSongHoldsForTheWholeCraze() {
		for (long day = 0; day < 60; day += 3) {
			int first = FishCraze.hit(day * DAY, 3, 9, 7L);
			assertEquals(first, FishCraze.hit(day * DAY + 5000, 3, 9, 7L));
			assertEquals(first, FishCraze.hit((day + 2) * DAY + 23999, 3, 9, 7L));
		}
	}

	@Test
	void theCrazeChangesAndNeverRepeatsInARow() {
		Set<Integer> seen = new HashSet<>();
		int last = -1;
		for (long period = 0; period < 200; period++) {
			int hit = FishCraze.hit(period * 3 * DAY, 3, 5, 11L);
			assertTrue(hit >= 0 && hit < 5);
			assertNotEquals(last, hit, "the same hit twice in a row at period " + period);
			seen.add(hit);
			last = hit;
		}

		assertEquals(5, seen.size(), "every song gets its turn");
	}

	@Test
	void noSongsNoHitAndOneSongIsAlwaysTheHit() {
		assertEquals(-1, FishCraze.hit(0, 3, 0, 1L));
		assertEquals(0, FishCraze.hit(12345 * DAY, 3, 1, 1L));
	}

	@Test
	void worldsHaveTheirOwnCrazes() {
		int differ = 0;
		for (long period = 0; period < 40; period++) {
			if (FishCraze.hit(period * 3 * DAY, 3, 9, 1L) != FishCraze.hit(period * 3 * DAY, 3, 9, 2L)) {
				differ++;
			}
		}

		assertTrue(differ > 10, "two seeds give the same crazes");
	}

	@Test
	void fishDayFallsEveryFewDaysForAWhile() {
		assertTrue(FishCraze.fishDay(7 * DAY + 6000, 7, 6000, 3000));
		assertTrue(FishCraze.fishDay(7 * DAY + 8999, 7, 6000, 3000));
		assertFalse(FishCraze.fishDay(7 * DAY + 9000, 7, 6000, 3000));
		assertFalse(FishCraze.fishDay(7 * DAY + 5999, 7, 6000, 3000));
		assertFalse(FishCraze.fishDay(8 * DAY + 6000, 7, 6000, 3000));
		assertTrue(FishCraze.fishDay(14 * DAY + 7000, 7, 6000, 3000));
		assertFalse(FishCraze.fishDay(7 * DAY + 6000, 0, 6000, 3000), "every 0 days is never");
		assertEquals(7, FishCraze.day(7 * DAY + 100));
	}
}
