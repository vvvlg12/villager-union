package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.core.TrustMath.Standing;
import com.vvvlg.fairtrade.core.TrustMath.Step;
import com.vvvlg.fairtrade.core.TrustMath.Village;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class TrustMathTest {
	/**
	 * Bonds count for 0.6, a grievance point takes 2; 3 to 8 friends; deeds up to 40; steps from -20, 10, 25, 50, 75 with a
	 * margin of 3; deeds fade by 0.5 a day after 5 days away; 8 old trades are one deed, 15 at the most.
	 */
	private static final TrustMath MATH = new TrustMath(0.6, 2.0, 3, 8, 40.0, -20.0, 10.0, 25.0, 50.0, 75.0, 3.0, 5, 0.5, 8, 15.0);

	@Test
	void bondsAreTheMeanOfTheBestFriends() {
		// A village of ten asks for eight friends, and only the best eight count.
		assertEquals(100.0, MATH.bonds(List.of(100.0, 100.0, 100.0, 100.0, 100.0, 100.0, 100.0, 100.0, 0.0, 0.0), 10));
		assertEquals(50.0, MATH.bonds(List.of(100.0, 100.0, 100.0, 100.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), 10));
		// A village of three asks for all three.
		assertEquals(60.0, MATH.bonds(List.of(90.0, 60.0, 30.0), 3));
		// A "village" of one can never give more than a third.
		assertEquals(100.0 / 3.0, MATH.bonds(List.of(100.0), 1), 1e-9);
		// Nobody known, nothing.
		assertEquals(0.0, MATH.bonds(List.of(), 5));
		assertEquals(0.0, MATH.bonds(List.of(0.0, 0.0), 0));
	}

	@Test
	void trustIsBondsAndDeedsLessGrievances() {
		assertEquals(0.0, MATH.trust(0.0, 0.0, 0));
		assertEquals(30.0, MATH.trust(50.0, 0.0, 0), 1e-9);
		assertEquals(45.0, MATH.trust(50.0, 15.0, 0), 1e-9);
		assertEquals(25.0, MATH.trust(50.0, 15.0, 10), 1e-9);
		// Deeds past the cap count as the cap: the top step cannot be had without real friends.
		assertEquals(40.0, MATH.trust(0.0, 500.0, 0));
		assertTrue(MATH.trust(57.0, 40.0, 0) < 75.0);
		assertTrue(MATH.trust(59.0, 40.0, 0) >= 75.0);
	}

	@Test
	void stepsFollowTrust() {
		assertEquals(Step.OUTCAST, MATH.step(-20.1));
		assertEquals(Step.STRANGER, MATH.step(-20.0));
		assertEquals(Step.STRANGER, MATH.step(9.9));
		assertEquals(Step.ACQUAINTANCE, MATH.step(10.0));
		assertEquals(Step.REGULAR, MATH.step(25.0));
		assertEquals(Step.ONE_OF_US, MATH.step(50.0));
		assertEquals(Step.KEEPER, MATH.step(75.0));
		assertEquals(Step.KEEPER, MATH.step(500.0));
	}

	@Test
	void aStepIsLostOnlyPastTheMargin() {
		// Gained at the threshold at once.
		assertEquals(Step.REGULAR, MATH.step(25.0, Step.ACQUAINTANCE, 0.0, 0));
		assertEquals(Step.KEEPER, MATH.step(80.0, Step.STRANGER, 0.0, 0));
		// Kept a little below it.
		assertEquals(Step.REGULAR, MATH.step(23.0, Step.REGULAR, 0.0, 5));
		assertEquals(Step.ACQUAINTANCE, MATH.step(21.9, Step.REGULAR, 0.0, 5));
		// A long fall goes all the way down.
		assertEquals(Step.STRANGER, MATH.step(0.0, Step.KEEPER, 0.0, 30));
		assertEquals(Step.OUTCAST, MATH.step(-40.0, Step.REGULAR, 0.0, 40));
		// Just under two thresholds: the margin holds at the lower one.
		assertEquals(Step.ONE_OF_US, MATH.step(48.0, Step.KEEPER, 0.0, 5));
	}

	@Test
	void theVillageDoesNotForgetAFace() {
		// Trust faded with nothing held against the player: still an acquaintance.
		assertEquals(Step.ACQUAINTANCE, MATH.step(2.0, Step.REGULAR, 0.0, 0));
		assertEquals(Step.ACQUAINTANCE, MATH.step(0.0, Step.ACQUAINTANCE, 0.0, 0));
		// With a grievance or bad deeds the face is no help.
		assertEquals(Step.STRANGER, MATH.step(2.0, Step.REGULAR, 0.0, 1));
		assertEquals(Step.STRANGER, MATH.step(2.0, Step.REGULAR, -1.0, 0));
		// A stranger was never known.
		assertEquals(Step.STRANGER, MATH.step(2.0, Step.STRANGER, 0.0, 0));
	}

	@Test
	void progressRunsFromOneThresholdToTheNext() {
		assertEquals(0.0, MATH.progress(10.0, Step.ACQUAINTANCE));
		assertEquals(0.5, MATH.progress(17.5, Step.ACQUAINTANCE), 1e-9);
		assertEquals(1.0, MATH.progress(100.0, Step.KEEPER));
		// A step kept by the margin shows an empty bar, not a negative one.
		assertEquals(0.0, MATH.progress(23.0, Step.REGULAR));
		assertEquals(0.5, MATH.progress(-35.0, Step.OUTCAST), 1e-9);
		// A newcomer is no way to an acquaintance yet; a stranger with something held against him neither.
		assertEquals(0.0, MATH.progress(0.0, Step.STRANGER));
		assertEquals(0.0, MATH.progress(-12.0, Step.STRANGER));
		assertEquals(0.5, MATH.progress(5.0, Step.STRANGER), 1e-9);
	}

	@Test
	void deedsFadeWhileThePlayerIsAway() {
		Standing standing = new Standing("Ann", 10.0, 0.0, -1L, Step.ACQUAINTANCE, 20L);
		assertSame(standing, MATH.faded(standing, 25));
		assertEquals(9.5, MATH.faded(standing, 26).deeds());
		assertEquals(0.0, MATH.faded(standing, 1000).deeds());
		// Bad deeds fade too, toward nothing, never past it.
		Standing bad = new Standing("Bob", -4.0, 0.0, -1L, Step.STRANGER, 20L);
		assertEquals(-3.0, MATH.faded(bad, 27).deeds());
		assertEquals(0.0, MATH.faded(bad, 1000).deeds());
		// In two steps or in one, the same.
		Standing once = MATH.faded(standing, 30);
		assertSame(once, MATH.faded(once, 30));
		assertEquals(MATH.faded(standing, 34).deeds(), MATH.faded(once, 34).deeds());
		// A visit stops the fading and starts the count again.
		Standing visited = MATH.visited(standing, 30);
		assertEquals(7.5, visited.deeds());
		assertEquals(30, visited.lastVisitDay());
		assertSame(visited, MATH.faded(visited, 35));
		assertSame(visited, MATH.visited(visited, 30));
		// An undated standing does not fade.
		Standing undated = new Standing("Cy", 10.0, 0.0, -1L, Step.STRANGER, -1L);
		assertSame(undated, MATH.faded(undated, 1000));
	}

	@Test
	void deedsStayWithinTheirBounds() {
		assertEquals(40.0, MATH.deed(Standing.NONE, 500.0).deeds());
		assertEquals(TrustMath.DEEDS_FLOOR, MATH.deed(Standing.NONE, -500.0).deeds());
		assertEquals(3.0, MATH.deed(MATH.deed(Standing.NONE, 5.0), -2.0).deeds());
	}

	@Test
	void oldTradesGiveAStart() {
		assertEquals(0.0, MATH.patronDeeds(7));
		assertEquals(1.0, MATH.patronDeeds(8));
		assertEquals(12.0, MATH.patronDeeds(100));
		assertEquals(15.0, MATH.patronDeeds(120));
		assertEquals(15.0, MATH.patronDeeds(100000));
		// 120 old trades: an acquaintance at once.
		assertEquals(Step.ACQUAINTANCE, MATH.step(MATH.trust(0.0, MATH.patronDeeds(120), 0)));
	}

	@Test
	void aVillageKeepsOnlyWhatIsWorthKeeping() {
		Village village = Village.NEW.with("a", new Standing("Ann", 5.0, 0.0, -1L, Step.STRANGER, 3L));
		assertEquals(1, village.players().size());
		// A stranger with nothing to their name is not kept.
		village = village.with("a", Standing.NONE.withName("Ann"));
		assertTrue(village.players().isEmpty());
		// Past the limit the least known of the others goes.
		for (int i = 0; i < TrustMath.MAX_PLAYERS; i++) {
			village = village.with("p" + i, new Standing("", 1.0 + i, 0.0, -1L, Step.STRANGER, 0L));
		}

		village = village.with("new", new Standing("", 0.5, 0.0, -1L, Step.STRANGER, 0L));
		assertEquals(TrustMath.MAX_PLAYERS, village.players().size());
		assertTrue(village.players().containsKey("new"));
		assertFalse(village.players().containsKey("p0"));
	}

	@Test
	void aShortCountDoesNotLowerWhatIsKnown() {
		Village village = Village.NEW.counted(6, false);
		assertEquals(6, village.adults());
		// A part of the village out of sight: the count stays.
		assertSame(village, village.counted(4, false));
		assertEquals(8, village.counted(8, false).adults());
		// The whole village in sight: what is seen is what there is.
		assertEquals(4, village.counted(4, true).adults());
		// A villager that died is one fewer at once.
		assertEquals(5, village.lost().adults());
		assertSame(Village.NEW, Village.NEW.lost());
	}

	@Test
	void aMovedBellKeepsTheBetterStandingAndAddsNothingUp() {
		Village here = new Village(false, 2, Map.of("a", new Standing("", 5.0, 30.0, 9L, Step.ACQUAINTANCE, 9L),
			"b", new Standing("Bo", 3.0, 0.0, 10L, Step.STRANGER, 10L)));
		Village brought = new Village(true, 6, Map.of("a", new Standing("Ann", 12.0, 20.0, 10L, Step.REGULAR, 10L),
			"c", new Standing("Cy", 1.0, 5.0, 8L, Step.STRANGER, 8L)));
		Village merged = MATH.merge(here, brought, 10L);
		assertTrue(merged.seeded());
		assertEquals(6, merged.adults());
		assertEquals(3, merged.players().size());
		// The larger of each, not the sum; the name from the later visit.
		assertEquals(new Standing("Ann", 12.0, 30.0, 10L, Step.REGULAR, 10L), merged.standing("a"));
		assertEquals(brought.standing("c"), merged.standing("c"));
		// Merging the same memory again changes nothing.
		assertEquals(merged, MATH.merge(merged, brought, 10L));
	}

	@Test
	void aMovedBellWipesNoBadDeeds() {
		Village clean = new Village(true, 4, Map.of("a", new Standing("Ann", 20.0, 10.0, 10L, Step.REGULAR, 10L)));
		Village bad = new Village(true, 4, Map.of("a", new Standing("Ann", -30.0, 0.0, 10L, Step.OUTCAST, 10L)));
		for (Village merged : List.of(MATH.merge(clean, bad, 10L), MATH.merge(bad, clean, 10L))) {
			assertEquals(-30.0, merged.standing("a").deeds());
			assertEquals(Step.OUTCAST, merged.standing("a").step());
		}
	}

	@Test
	void whatFadedHasFadedBeforeTwoMemoriesMeet() {
		// Away 25 days, 5 of grace: 10 of the 12 deeds are gone.
		Village old = new Village(true, 4, Map.of("a", new Standing("Ann", 12.0, 0.0, 0L, Step.STRANGER, 0L)));
		assertEquals(2.0, MATH.merge(Village.NEW, old, 25L).standing("a").deeds(), 1e-9);
	}

	@Test
	void theDayABellWasFoundGoneIsKept() {
		Village village = new Village(true, 3, Map.of()).goneSince(14L);
		assertEquals(14L, village.counted(5, false).goneDay());
		assertEquals(14L, village.lost().goneDay());
		JsonElement json = Village.CODEC.encodeStart(JsonOps.INSTANCE, village).getOrThrow();
		assertEquals(village, Village.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertEquals(-1L, village.goneSince(-1L).goneDay());
	}

	@Test
	void aPenanceAsksForWhatTheVillageLacks() {
		TrustMath.Penance penance = TrustMath.penance(List.of("minecraft:wheat", "minecraft:paper", "minecraft:coal", "minecraft:iron_ingot"), 24, 1,
			"minecraft:emerald");
		assertEquals(Map.of("minecraft:wheat", 8, "minecraft:paper", 8, "minecraft:coal", 8), penance.need());
		// A fall again during the scar: twice as much; nothing lacking: emeralds.
		assertEquals(Map.of("minecraft:emerald", 48), TrustMath.penance(List.of(), 24, 2, "minecraft:emerald").need());
		assertEquals(Map.of("minecraft:wheat", 3, "minecraft:paper", 2), TrustMath.penance(List.of("minecraft:wheat", "minecraft:paper"), 5, 1, "e").need());
	}

	@Test
	void aPenanceIsDoneWhenEverythingIsBrought() {
		TrustMath.Penance penance = new TrustMath.Penance(Map.of("a", 5, "b", 2), Map.of());
		penance = penance.brought("a", 64);
		assertEquals(0, penance.missing("a"));
		assertEquals(2, penance.missing("b"));
		assertSame(penance, penance.brought("c", 3));
		assertFalse(penance.done());
		assertTrue(penance.brought("b", 2).done());
	}

	@Test
	void aScarAndAPenanceAreKeptAndCarried() {
		Village village = new Village(true, 3, Map.of()).withScar("a", 30L).withPenance("b", new TrustMath.Penance(Map.of("x", 4), Map.of()));
		assertTrue(village.scarred("a", 29L));
		assertFalse(village.scarred("a", 30L));
		assertEquals(village.scars(), village.counted(5, false).with("c", new Standing("", 3.0, 0.0, -1L, Step.STRANGER, 0L)).scars());
		JsonElement json = Village.CODEC.encodeStart(JsonOps.INSTANCE, village).getOrThrow();
		assertEquals(village, Village.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		Village merged = MATH.merge(Village.NEW.withScar("a", 40L), village, 10L);
		assertEquals(40L, merged.scars().get("a"));
		assertEquals(village.penances(), merged.penances());
		assertTrue(village.withScar("a", -1L).scars().isEmpty());
	}

	@Test
	void parcelsAreCountedByTheDayAndNeverAddedUp() {
		Village village = new Village(true, 3, Map.of()).withGift("a", 10L).withGift("a", 10L).withGift("b", 10L);
		assertEquals(2, village.giftsOn("a", 10L));
		assertEquals(0, village.giftsOn("a", 11L));
		assertEquals(0, village.giftsOn("c", 10L));
		JsonElement json = Village.CODEC.encodeStart(JsonOps.INSTANCE, village).getOrThrow();
		assertEquals(village, Village.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		// Other changes keep them.
		assertEquals(2, village.counted(5, false).withScar("a", 20L).lost().giftsOn("a", 10L));
		// Two memories of one player: the larger count of a day, the later of two days.
		assertEquals(2, MATH.merge(Village.NEW.withGift("a", 10L), village, 10L).giftsOn("a", 10L));
		assertEquals(1, MATH.merge(village, Village.NEW.withGift("a", 11L), 11L).giftsOn("a", 11L));
		// A new day forgets the days before.
		Village next = village.withGift("b", 11L);
		assertEquals(1, next.giftsOn("b", 11L));
		assertFalse(next.gifts().containsKey("a"));
	}

	@Test
	void anOldKeeperStartsFromAFloorThatFades() {
		Village village = Village.NEW.withRegard("a", "Ann", 50.0, 10L);
		Standing standing = village.standing("a");
		assertEquals(50.0, MATH.trust(standing, 0));
		// Not added to what is earned: 0.6 * 50 + 10 is under the floor, 0.6 * 90 + 10 is past it.
		assertEquals(50.0, MATH.trust(standing.withBonds(50.0, 10L).withDeeds(10.0), 0), 1e-9);
		assertEquals(64.0, MATH.trust(standing.withBonds(90.0, 10L).withDeeds(10.0), 0), 1e-9);
		// Bad deeds and grievances take from it.
		assertEquals(40.0, MATH.trust(standing.withDeeds(-10.0), 0), 1e-9);
		assertEquals(40.0, MATH.trust(standing, 5), 1e-9);
		// Without a floor, trust is what is earned.
		assertEquals(MATH.trust(50.0, 15.0, 3), MATH.trust(new Standing("", 15.0, 50.0, 1L, Step.STRANGER, 1L), 3), 1e-9);
		// It fades as good deeds do, and is gone in the end.
		assertEquals(50.0, MATH.faded(standing, 15L).floor());
		assertEquals(45.0, MATH.faded(standing, 25L).floor());
		assertEquals(0.0, MATH.faded(standing, 1000L).floor());
		assertEquals(50.0, MATH.visited(standing, 12L).floor());
		// Never lowered, and nothing is remembered for no regard at all.
		assertSame(village, village.withRegard("a", "Ann", 25.0, 12L));
		assertSame(Village.NEW, Village.NEW.withRegard("b", "Bo", 0.0, 10L));
		// Kept through a save, other changes and a move to another bell.
		JsonElement json = Village.CODEC.encodeStart(JsonOps.INSTANCE, village).getOrThrow();
		assertEquals(village, Village.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertEquals(50.0, standing.withName("Anne").withStep(Step.ONE_OF_US).withDeeds(1.0).withBonds(2.0, 11L).floor());
		assertEquals(50.0, MATH.merge(Village.NEW.with("a", new Standing("Ann", 3.0, 0.0, 10L, Step.STRANGER, 10L)), village, 10L).standing("a").floor());
	}

	@Test
	void aVillageIsSavedWithItsFormatAndReadBack() {
		Village village = new Village(true, 6, Map.of("a", new Standing("Ann", 7.5, 42.0, 12L, Step.REGULAR, 11L)));
		JsonElement json = Village.CODEC.encodeStart(JsonOps.INSTANCE, village).getOrThrow();
		assertEquals(DataFormat.VERSION, json.getAsJsonObject().get("format").getAsInt());
		assertEquals(village, Village.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		// Data with nothing in it reads as a village that knows nobody.
		assertEquals(Village.NEW, Village.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
		// A step this version does not know reads as a stranger.
		JsonObject odd = new JsonObject();
		odd.addProperty("step", "emperor");
		assertEquals(Step.STRANGER, Standing.CODEC.parse(JsonOps.INSTANCE, odd).getOrThrow().step());
	}
}
