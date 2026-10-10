package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class UnionMathTest {
	private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000a1e5");
	private static final UUID STEVE = UUID.fromString("00000000-0000-0000-0000-0000000057e5");
	private static final UUID PRISONER = UUID.fromString("00000000-0000-0000-0000-000000000c11");
	private static final FairTradeConfig.Rallies CONFIG = new FairTradeConfig.Rallies();

	private static UnionState offend(UnionState state, UUID player, UnionState.Reason reason, int points, long day) {
		return UnionMath.offend(state, player, player == ALEX ? "Alex" : "Steve", reason, points, day);
	}

	@Test
	void grievancesAddUpAndFade() {
		UnionState state = offend(UnionState.EMPTY.withRally(Optional.empty()), ALEX, UnionState.Reason.PRISONERS, 3, 5L);
		state = offend(state, ALEX, UnionState.Reason.KILLING, 5, 5L);
		assertEquals(8, state.grievance(ALEX).points());
		assertEquals(Set.of(UnionState.Reason.PRISONERS, UnionState.Reason.KILLING), state.grievance(ALEX).reasons());

		// Brought to day 5 first, then three quiet days.
		state = UnionMath.newDay(new UnionState(5L, state.grievances(), Optional.empty(), 0L), 8L, CONFIG);
		assertEquals(5, state.grievance(ALEX).points());
		assertEquals(8L, state.day());
		// The clock set back changes nothing.
		assertEquals(5, UnionMath.newDay(state, 6L, CONFIG).grievance(ALEX).points());
		// Fully faded: forgotten, reasons and all.
		state = UnionMath.newDay(state, 20L, CONFIG);
		assertTrue(state.grievances().isEmpty());
	}

	@Test
	void anOffenceTodayDoesNotFadeTheSameDay() {
		UnionState state = new UnionState(9L, Map.of(), Optional.empty(), 0L);
		state = offend(state, ALEX, UnionState.Reason.PRISONERS, 3, 10L);
		assertEquals(3, UnionMath.newDay(state, 10L, CONFIG).grievance(ALEX).points());
		assertEquals(2, UnionMath.newDay(state, 11L, CONFIG).grievance(ALEX).points());
	}

	@Test
	void pointsAreCapped() {
		UnionState state = UnionState.EMPTY;
		for (int i = 0; i < 50; i++) {
			state = offend(state, ALEX, UnionState.Reason.KILLING, 5, 1L);
		}

		assertEquals(UnionMath.MAX_POINTS, state.grievance(ALEX).points());
	}

	@Test
	void theRallyIsAgainstTheWorstOffender() {
		UnionState state = offend(UnionState.EMPTY, STEVE, UnionState.Reason.PRISONERS, 9, 1L);
		assertEquals(Optional.empty(), UnionMath.culprit(state, 1L, CONFIG));
		state = offend(state, ALEX, UnionState.Reason.KILLING, 10, 1L);
		state = offend(state, STEVE, UnionState.Reason.PRISONERS, 3, 1L);
		assertEquals(Optional.of(STEVE), UnionMath.culprit(state, 1L, CONFIG));

		state = UnionMath.plan(state, STEVE, 1L);
		UnionState.Rally rally = state.rally().orElseThrow();
		assertEquals(STEVE, rally.culprit());
		assertEquals("Steve", rally.culpritName());
		assertEquals(2L, rally.day());
		assertFalse(rally.active());
		assertEquals(Set.of(UnionState.Reason.PRISONERS), rally.demands());
		// One rally at a time.
		assertEquals(Optional.empty(), UnionMath.culprit(state, 1L, CONFIG));
	}

	@Test
	void aPlannedRallyIsOffOnceTheGrievanceFades() {
		UnionState state = offend(new UnionState(1L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.KILLING, 10, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		assertTrue(UnionMath.newDay(state, 2L, CONFIG).rally().isEmpty());
		// Going on, it stays till it ends.
		state = state.withRally(state.rally().map(r -> r.started(2L, Optional.empty())));
		assertTrue(UnionMath.newDay(state, 2L, CONFIG).rally().isPresent());
	}

	@Test
	void metDemandsForgiveEverything() {
		UnionState state = offend(UnionState.EMPTY, ALEX, UnionState.Reason.PRISONERS, 12, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		state = UnionMath.end(state, UnionMath.Outcome.MET, 2L, CONFIG);
		assertTrue(state.rally().isEmpty());
		assertFalse(state.grievances().containsKey(ALEX));
		assertEquals(2L + CONFIG.cooldownDays, state.nextRallyDay());
	}

	@Test
	void payingForgivesHalf() {
		UnionState state = offend(UnionState.EMPTY, ALEX, UnionState.Reason.KILLING, 15, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		state = UnionMath.end(state, UnionMath.Outcome.PAID, 2L, CONFIG);
		assertEquals(7, state.grievance(ALEX).points());
		assertEquals(0, state.grievance(ALEX).ignored());
		assertEquals(Set.of(UnionState.Reason.KILLING), state.grievance(ALEX).reasons());
		// The break before the next rally.
		state = offend(state, ALEX, UnionState.Reason.KILLING, 5, 2L);
		assertEquals(Optional.empty(), UnionMath.culprit(state, 4L, CONFIG));
		assertEquals(Optional.of(ALEX), UnionMath.culprit(state, 5L, CONFIG));
	}

	@Test
	void threeIgnoredRalliesStartABoycott() {
		UnionState state = offend(new UnionState(1L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.PRISONERS, 60, 1L);
		long day = 1L;
		for (int rally = 1; rally <= 3; rally++) {
			Optional<UUID> culprit = UnionMath.culprit(state, day, CONFIG);
			assertEquals(Optional.of(ALEX), culprit, "rally " + rally);
			state = UnionMath.plan(state, ALEX, day);
			day++;
			state = UnionMath.newDay(state, day, CONFIG);
			state = UnionMath.end(state, UnionMath.Outcome.IGNORED, day, CONFIG);
			assertEquals(rally, state.grievance(ALEX).ignored());
			assertEquals(rally == 3, state.grievance(ALEX).boycotted(day), "rally " + rally);
			day = state.nextRallyDay();
			state = UnionMath.newDay(state, day, CONFIG);
		}

		// Boycotted: no more rallies against Alex meanwhile, and only Alex is boycotted.
		assertEquals(Optional.empty(), UnionMath.culprit(state, day, CONFIG));
		assertFalse(state.grievance(STEVE).boycotted(day));
		assertTrue(UnionMath.boycottDaysLeft(state, ALEX, day) > 0);

		// It runs out: half forgiven, the count starts again.
		int points = state.grievance(ALEX).points();
		long until = state.grievance(ALEX).boycottUntil();
		state = UnionMath.newDay(state, until, CONFIG);
		assertFalse(state.grievance(ALEX).boycotted(until));
		assertEquals(0, state.grievance(ALEX).ignored());
		assertEquals((points - (int) (until - day) * CONFIG.forgivePerDay) / 2, state.grievance(ALEX).points());
	}

	@Test
	void puttingThingsRightEndsABoycott() {
		UnionState state = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 3, 9L));
		assertTrue(state.grievance(ALEX).boycotted(5L));
		state = UnionMath.forgive(state, ALEX);
		assertFalse(state.grievance(ALEX).boycotted(5L));
		assertTrue(state.grievances().isEmpty());
	}

	@Test
	void placardsShowTheDemandsSlogansAndSometimesTheFace() {
		Random random = new Random(42L);
		Map<String, Integer> counts = new HashMap<>();
		for (int i = 0; i < 2000; i++) {
			UUID villager = new UUID(random.nextLong(), random.nextLong());
			String picture = UnionMath.placardPicture(villager, Set.of(UnionState.Reason.PRISONERS), true, false);
			// The same villager, the same placard.
			assertEquals(picture, UnionMath.placardPicture(villager, Set.of(UnionState.Reason.PRISONERS), true, false));
			assertFalse(UnionMath.placardPicture(villager, Set.of(UnionState.Reason.PRISONERS), false, false).equals(UnionMath.CULPRIT_PICTURE));
			counts.merge(picture, 1, Integer::sum);
		}

		assertEquals(Set.of("prisoners", "emerald", "fist", UnionMath.CULPRIT_PICTURE), counts.keySet());
		// About one in five shows the face; the demand is on more placards than either slogan.
		assertTrue(counts.get(UnionMath.CULPRIT_PICTURE) > 300 && counts.get(UnionMath.CULPRIT_PICTURE) < 500, counts.toString());
		assertTrue(counts.get("prisoners") > counts.get("emerald") && counts.get("prisoners") > counts.get("fist"), counts.toString());
		// No demands: slogans only.
		assertTrue(UnionMath.SLOGANS.contains(UnionMath.placardPicture(ALEX, Set.of(), false, false)));

		// A promise broken: about two in five.
		int angry = 0;
		for (int i = 0; i < 2000; i++) {
			UUID villager = new UUID(random.nextLong(), random.nextLong());
			if (UnionMath.placardPicture(villager, Set.of(UnionState.Reason.PRISONERS), true, true).equals(UnionMath.CULPRIT_PICTURE)) {
				angry++;
			}
		}

		assertTrue(angry > 700 && angry < 900, "faces: " + angry);
	}

	private static final UUID PETITION = UUID.fromString("00000000-0000-0000-0000-0000000be71e");

	/** A rally planned against Alex on day 4 (for day 5), with its petition handed over. */
	private static UnionState petitioned(UnionState.Reason reason) {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, reason, 12, 4L);
		return UnionMath.handPetition(UnionMath.plan(state, ALEX, 4L), PETITION);
	}

	@Test
	void onlyTheCulpritAnswersTheirOwnPetitionOnce() {
		UnionState state = petitioned(UnionState.Reason.PRISONERS);
		assertTrue(UnionMath.answerable(state, PETITION, ALEX).isPresent());
		assertTrue(UnionMath.answerable(state, PETITION, STEVE).isEmpty());
		assertTrue(UnionMath.answerable(state, UUID.randomUUID(), ALEX).isEmpty());
		assertTrue(UnionMath.answerable(UnionMath.sign(state, 4L, 2), PETITION, ALEX).isEmpty());
		assertTrue(UnionMath.answerable(UnionMath.refuse(state), PETITION, ALEX).isEmpty());
		// Too late once the rally is on.
		UnionState going = state.withRally(state.rally().map(r -> r.started(5L, Optional.empty())));
		assertTrue(UnionMath.answerable(going, PETITION, ALEX).isEmpty());
	}

	@Test
	void signingPutsTheRallyOffTillTheDeadlineAndKeepingForgives() {
		UnionState state = UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2);
		UnionState.Rally rally = state.rally().orElseThrow();
		assertTrue(rally.signed());
		assertEquals(6L, rally.day());
		assertEquals(6L, rally.petition().orElseThrow().deadline());
		assertFalse(UnionMath.kept(rally, false, 5L));
		// Put right before the deadline: kept at once.
		assertTrue(UnionMath.kept(rally, true, 5L));
		UnionState kept = UnionMath.end(state, UnionMath.Outcome.KEPT, 5L, CONFIG);
		assertEquals(0, kept.grievance(ALEX).points());
		assertTrue(kept.rally().isEmpty());

		// While the promise holds, a grievance fading under the threshold doesn't call the rally off.
		FairTradeConfig.Rallies forgiving = new FairTradeConfig.Rallies();
		forgiving.forgivePerDay = 10;
		assertTrue(UnionMath.newDay(state, 6L, forgiving).rally().isPresent());
	}

	@Test
	void aKillingIsForgivenOnlyAtTheDeadline() {
		UnionState state = UnionMath.sign(petitioned(UnionState.Reason.KILLING), 4L, 2);
		UnionState.Rally rally = state.rally().orElseThrow();
		assertFalse(UnionMath.kept(rally, true, 5L));
		assertTrue(UnionMath.kept(rally, true, 6L));
	}

	@Test
	void aNewOffenceBreaksThePromiseAndTheRallyIsAngrier() {
		UnionState state = UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2);
		state = offend(state, ALEX, UnionState.Reason.PRISONERS, 3, 5L);
		UnionState.Rally rally = state.rally().orElseThrow();
		// The rally doesn't wait for the deadline any more, and keeping the rest no longer helps.
		assertEquals(5L, rally.day());
		assertFalse(rally.signed());
		assertTrue(rally.promised());
		assertFalse(UnionMath.kept(rally, true, 5L));

		// Somebody else's offence breaks nothing.
		UnionState other = offend(UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2), STEVE, UnionState.Reason.KILLING, 5, 5L);
		assertTrue(other.rally().orElseThrow().signed());

		UnionState.Rally going = rally.started(5L, Optional.empty());
		assertTrue(going.promiseBroken());
		assertEquals(CONFIG.payoff * 2, UnionMath.payoff(going, CONFIG));
		UnionState ignored = UnionMath.end(state.withRally(Optional.of(going)), UnionMath.Outcome.IGNORED, 5L, CONFIG);
		assertEquals(2, ignored.grievance(ALEX).ignored());
	}

	@Test
	void aPromiseNotKeptByTheDeadlineMakesAnAngrierRallyToo() {
		UnionState state = UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2);
		UnionState.Rally going = state.rally().orElseThrow().started(6L, Optional.empty());
		assertTrue(going.promiseBroken());
		assertEquals(CONFIG.payoff * 2, UnionMath.payoff(going, CONFIG));
	}

	@Test
	void refusingKeepsTheRallyAsPlanned() {
		UnionState state = UnionMath.refuse(petitioned(UnionState.Reason.PRISONERS));
		UnionState.Rally rally = state.rally().orElseThrow();
		assertEquals(UnionState.Petition.Status.REFUSED, rally.petition().orElseThrow().status());
		assertEquals(5L, rally.day());
		assertFalse(rally.promised());
		UnionState.Rally going = rally.started(5L, Optional.empty());
		assertFalse(going.promiseBroken());
		assertEquals(CONFIG.payoff, UnionMath.payoff(going, CONFIG));
		assertEquals(1, UnionMath.end(state.withRally(Optional.of(going)), UnionMath.Outcome.IGNORED, 5L, CONFIG).grievance(ALEX).ignored());
	}

	@Test
	void savedAndLoaded() {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 7L), ALEX, UnionState.Reason.PRISONERS, 12, 4L);
		state = offend(state, STEVE, UnionState.Reason.OVERWORK, 3, 4L);
		state = UnionMath.plan(state, ALEX, 4L);
		state = state.withRally(state.rally().map(r -> r.started(5L, Optional.of(PRISONER))));

		var json = UnionState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		assertEquals(1, json.getAsJsonObject().get("format").getAsInt());
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(state, loaded);
		assertEquals(Optional.of(PRISONER), loaded.activeRally().orElseThrow().prisoner());

		// With a signed petition.
		UnionState signed = UnionMath.sign(petitioned(UnionState.Reason.OVERWORK), 4L, 3);
		UnionState reloaded = UnionState.CODEC.parse(JsonOps.INSTANCE, UnionState.CODEC.encodeStart(JsonOps.INSTANCE, signed).getOrThrow()).getOrThrow();
		assertEquals(signed, reloaded);
		assertEquals(new UnionState.Petition(PETITION, UnionState.Petition.Status.SIGNED, 7L), reloaded.rally().orElseThrow().petition().orElseThrow());
	}
}
