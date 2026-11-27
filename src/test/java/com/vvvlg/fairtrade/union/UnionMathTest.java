package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.HashMap;
import java.util.List;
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
	void aPlannedRallyIsOffOnceTheGrievanceFadesAway() {
		UnionState state = offend(new UnionState(1L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.KILLING, 10, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		// The bug: a grievance just at the threshold faded under it overnight, and the rally promised for tomorrow was off.
		assertTrue(UnionMath.newDay(state, 2L, CONFIG).rally().isPresent());
		// Faded away to nothing (a forgiving village), it is off.
		FairTradeConfig.Rallies forgiving = new FairTradeConfig.Rallies();
		forgiving.forgivePerDay = 10;
		assertTrue(UnionMath.newDay(state, 2L, forgiving).rally().isEmpty());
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
		assertEquals(CONFIG.payoff * 2, UnionMath.payoff(UnionState.EMPTY, going, 5L, CONFIG));
		UnionState ignored = UnionMath.end(state.withRally(Optional.of(going)), UnionMath.Outcome.IGNORED, 5L, CONFIG);
		assertEquals(2, ignored.grievance(ALEX).ignored());
	}

	@Test
	void aPromiseNotKeptByTheDeadlineMakesAnAngrierRallyToo() {
		UnionState state = UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2);
		UnionState.Rally going = state.rally().orElseThrow().started(6L, Optional.empty());
		assertTrue(going.promiseBroken());
		assertEquals(CONFIG.payoff * 2, UnionMath.payoff(UnionState.EMPTY, going, 5L, CONFIG));
	}

	@Test
	void aPayoffNeverCostsMoreThanOneStack() {
		UnionState state = UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2);
		UnionState.Rally going = state.rally().orElseThrow().started(6L, Optional.empty());
		assertTrue(going.promiseBroken());
		FairTradeConfig.Rallies dear = new FairTradeConfig.Rallies();
		dear.payoff = 64;
		assertEquals(UnionMath.MAX_PAYOFF, UnionMath.payoff(UnionState.EMPTY, going, 5L, dear));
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
		assertEquals(CONFIG.payoff, UnionMath.payoff(UnionState.EMPTY, going, 5L, CONFIG));
		assertEquals(1, UnionMath.end(state.withRally(Optional.of(going)), UnionMath.Outcome.IGNORED, 5L, CONFIG).grievance(ALEX).ignored());
	}

	@Test
	void savedAndLoaded() {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 7L), ALEX, UnionState.Reason.PRISONERS, 12, 4L);
		state = offend(state, STEVE, UnionState.Reason.OVERWORK, 3, 4L);
		state = UnionMath.plan(state, ALEX, 4L);
		state = state.withRally(state.rally().map(r -> r.started(5L, Optional.of(PRISONER))));

		var json = UnionState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		assertEquals(2, json.getAsJsonObject().get("format").getAsInt());
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(state, loaded);
		assertEquals(Optional.of(PRISONER), loaded.activeRally().orElseThrow().prisoner());

		// With a signed petition.
		UnionState signed = UnionMath.sign(petitioned(UnionState.Reason.OVERWORK), 4L, 3);
		UnionState reloaded = UnionState.CODEC.parse(JsonOps.INSTANCE, UnionState.CODEC.encodeStart(JsonOps.INSTANCE, signed).getOrThrow()).getOrThrow();
		assertEquals(signed, reloaded);
		assertEquals(new UnionState.Petition(PETITION, UnionState.Petition.Status.SIGNED, 7L), reloaded.rally().orElseThrow().petition().orElseThrow());
	}

	private static UnionState traded(UnionState state, UUID player, int times) {
		for (int i = 0; i < times; i++) {
			state = UnionMath.traded(state, player, player == ALEX ? "Alex" : "Steve");
		}

		return state;
	}

	@Test
	void theVillageThanksWhoTradesWithItMost() {
		int enough = CONFIG.thanksMinTrades;
		UnionState state = traded(UnionState.EMPTY, STEVE, enough - 1);
		assertEquals(enough - 1, state.patron(STEVE).trades());
		assertEquals("Steve", state.patron(STEVE).name());
		// Not enough trades yet.
		assertEquals(Optional.empty(), UnionMath.patron(state, 1L, CONFIG));

		state = traded(state, ALEX, enough);
		assertEquals(Optional.of(ALEX), UnionMath.patron(state, 1L, CONFIG));
		state = traded(state, STEVE, 2);
		assertEquals(Optional.of(STEVE), UnionMath.patron(state, 1L, CONFIG));
		// Equal: whoever traded first.
		state = traded(state, ALEX, 1);
		assertEquals(Optional.of(STEVE), UnionMath.patron(state, 1L, CONFIG));

		FairTradeConfig.Rallies off = new FairTradeConfig.Rallies();
		off.thanks = false;
		assertEquals(Optional.empty(), UnionMath.patron(state, 1L, off));
	}

	@Test
	void noThanksWhileTheVillageHoldsAnythingAgainstAnybody() {
		UnionState state = traded(UnionState.EMPTY, ALEX, CONFIG.thanksMinTrades);
		assertTrue(UnionMath.patron(state, 1L, CONFIG).isPresent());

		// Even a little against somebody else.
		assertEquals(Optional.empty(), UnionMath.patron(offend(state, STEVE, UnionState.Reason.PRISONERS, 1, 1L), 1L, CONFIG));
		// A rally planned.
		UnionState rally = UnionMath.plan(offend(state, STEVE, UnionState.Reason.KILLING, 10, 1L), STEVE, 1L);
		assertEquals(Optional.empty(), UnionMath.patron(rally.withGrievance(STEVE, UnionState.Grievance.NONE), 1L, CONFIG));
		// Rallies ignored, with the points faded.
		UnionState ignored = state.withGrievance(STEVE, new UnionState.Grievance("Steve", 0, Set.of(), 1L, 1, 0L));
		assertEquals(Optional.empty(), UnionMath.patron(ignored, 1L, CONFIG));
		// Thanking somebody already, or before next_thanks_day.
		assertEquals(Optional.empty(), UnionMath.patron(UnionMath.thank(state, ALEX, "Alex", 1L, 100L), 1L, CONFIG));
		assertEquals(Optional.empty(), UnionMath.patron(state.withThanks(Optional.empty(), 3L), 2L, CONFIG));
		assertEquals(Optional.of(ALEX), UnionMath.patron(state.withThanks(Optional.empty(), 3L), 3L, CONFIG));
	}

	@Test
	void aDayOfThanksComesNowAndThen() {
		long seed = 0x1234_5678_9ABCL;
		int days = 0;
		for (long day = 0; day < 2000; day++) {
			assertFalse(UnionMath.thanksDay(seed, day, 0));
			assertTrue(UnionMath.thanksDay(seed, day, 100));
			// The same all day long.
			assertEquals(UnionMath.thanksDay(seed, day, 20), UnionMath.thanksDay(seed, day, 20));
			if (UnionMath.thanksDay(seed, day, 20)) {
				days++;
			}
		}

		assertTrue(days > 300 && days < 500, "days of thanks in 2000 at 20%: " + days);

		// Villages don't all pick the same days.
		int same = 0;
		for (long day = 0; day < 200; day++) {
			if (UnionMath.thanksDay(seed, day, 50) == UnionMath.thanksDay(seed + 1, day, 50)) {
				same++;
			}
		}

		assertTrue(same < 150, "days alike for two villages: " + same);
	}

	@Test
	void theGiftStartsTheCountAnew() {
		UnionState state = traded(traded(UnionState.EMPTY, ALEX, CONFIG.thanksMinTrades), STEVE, 3);
		state = UnionMath.thank(state, ALEX, "Alex", 5L, 1000L);
		assertEquals(new UnionState.Thanks(ALEX, "Alex", 5L, 1000L), state.thanks().orElseThrow());
		assertFalse(state.isEmpty());

		UnionState given = UnionMath.endThanks(state, true, 5L, CONFIG);
		assertTrue(given.thanks().isEmpty());
		assertEquals(0, given.patron(ALEX).trades());
		assertEquals(0, given.patron(STEVE).trades());
		assertTrue(UnionMath.patron(given, given.nextThanksDay(), CONFIG).isEmpty());
		assertEquals(5L + CONFIG.thanksCooldownDays, given.nextThanksDay());

		// The player didn't come: the trades stay, maybe tomorrow.
		UnionState missed = UnionMath.endThanks(state, false, 5L, CONFIG);
		assertTrue(missed.thanks().isEmpty());
		assertEquals(CONFIG.thanksMinTrades, missed.patron(ALEX).trades());
		assertEquals(6L, missed.nextThanksDay());
		// Nothing to end.
		assertEquals(missed, UnionMath.endThanks(missed, true, 5L, CONFIG));
	}

	@Test
	void anOffenceCallsTheThanksOff() {
		UnionState state = UnionMath.thank(traded(UnionState.EMPTY, ALEX, CONFIG.thanksMinTrades), ALEX, "Alex", 5L, 1000L);
		UnionState offended = offend(state, STEVE, UnionState.Reason.PRISONERS, 3, 5L);
		assertTrue(offended.thanks().isEmpty());
		assertEquals(6L, offended.nextThanksDay());
		assertEquals(CONFIG.thanksMinTrades, offended.patron(ALEX).trades());
	}

	@Test
	void theGoodSideSurvivesTheDaysAndTheRallies() {
		UnionState state = UnionMath.thank(traded(new UnionState(1L, Map.of(), Optional.empty(), 0L), ALEX, 5), ALEX, "Alex", 1L, 1000L);
		UnionState later = UnionMath.newDay(state, 3L, CONFIG);
		assertEquals(3L, later.day());
		assertEquals(state.patrons(), later.patrons());
		assertEquals(state.thanks(), later.thanks());

		UnionState rally = UnionMath.plan(offend(traded(UnionState.EMPTY, ALEX, 5), STEVE, UnionState.Reason.KILLING, 12, 1L), STEVE, 1L);
		assertEquals(5, UnionMath.end(rally, UnionMath.Outcome.PAID, 2L, CONFIG).patron(ALEX).trades());
	}

	/** The quiet week: days of trading with the village with nothing held against the player. */
	@Test
	void aQuietWeekCountsFromTheFirstTradeOrTheLastOffence() {
		UnionState state = UnionMath.traded(new UnionState(10L, Map.of(), Optional.empty(), 0L), ALEX, "Alex", 10L);
		assertEquals(0L, UnionMath.quietDays(state, ALEX, 10L));
		assertEquals(7L, UnionMath.quietDays(state, ALEX, 17L));
		// More trades don't start it again.
		state = UnionMath.traded(state, ALEX, "Alex", 15L);
		assertEquals(7L, UnionMath.quietDays(state, ALEX, 17L));
		// Never traded here: no quiet days, whatever else.
		assertEquals(0L, UnionMath.quietDays(state, STEVE, 100L));
		// An offence: none while it is held against the player, then counted from it.
		state = offend(state, ALEX, UnionState.Reason.PRISONERS, 1, 16L);
		assertEquals(0L, UnionMath.quietDays(state, ALEX, 17L));
		assertEquals(16L, state.patron(ALEX).since());
		state = UnionMath.newDay(state, 20L, CONFIG);
		assertTrue(state.grievance(ALEX).isEmpty());
		assertEquals(4L, UnionMath.quietDays(state, ALEX, 20L));
		// The thanks starts the count of trades again, not the quiet days.
		UnionState thanked = UnionMath.endThanks(UnionMath.thank(state, ALEX, "Alex", 20L, 1000L), true, 20L, CONFIG);
		assertEquals(16L, thanked.patron(ALEX).since());
		// Saved before 0.3.0: the days count from the next trade.
		UnionState old = UnionState.EMPTY.withPatrons(Map.of(ALEX, new UnionState.Patron("Alex", 3)));
		assertEquals(0L, UnionMath.quietDays(old, ALEX, 50L));
		assertEquals(42L, UnionMath.traded(old, ALEX, "Alex", 42L).patron(ALEX).since());
		// Saved and loaded.
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, UnionState.CODEC.encodeStart(JsonOps.INSTANCE, thanked).getOrThrow()).getOrThrow();
		assertEquals(thanked, loaded);
	}

	@Test
	void tradesAreCapped() {
		UnionState state = UnionState.EMPTY.withPatrons(Map.of(ALEX, new UnionState.Patron("Alex", UnionMath.MAX_TRADES)));
		assertEquals(UnionMath.MAX_TRADES, UnionMath.traded(state, ALEX, "Alex").patron(ALEX).trades());
	}

	@Test
	void thanksSavedAndLoaded() {
		UnionState state = UnionMath.thank(traded(traded(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, 30), STEVE, 2), ALEX, "Alex", 4L,
			12_345L).withThanks(Optional.of(new UnionState.Thanks(ALEX, "Alex", 4L, 12_345L)), 2L);
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, UnionState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow()).getOrThrow();
		assertEquals(state, loaded);
		assertEquals(30, loaded.patron(ALEX).trades());

		// Saved before thanks existed: nobody counted.
		var old = UnionState.CODEC.encodeStart(JsonOps.INSTANCE, new UnionState(4L, Map.of(), Optional.empty(), 7L)).getOrThrow().getAsJsonObject();
		old.remove("patrons");
		old.remove("next_thanks_day");
		UnionState read = UnionState.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertTrue(read.patrons().isEmpty());
		assertTrue(read.thanks().isEmpty());
		assertEquals(7L, read.nextRallyDay());
	}

	@Test
	void aGiftHoldsTheEmeraldsAFlowerAndSomethingByLuck() {
		Random random = new Random(42L);
		Map<UnionMath.Rarity, Integer> picked = new HashMap<>();
		int seconds = 0;
		for (int i = 0; i < 3000; i++) {
			List<UnionMath.GiftItem> gift = UnionMath.gift(3, random::nextInt);
			assertEquals(new UnionMath.GiftItem("minecraft:emerald", 3, UnionMath.Rarity.COMMON), gift.get(0));
			assertTrue(UnionMath.FLOWERS.contains(gift.get(1).id()));
			assertTrue(gift.size() == 3 || gift.size() == 4, "gift: " + gift);
			if (gift.size() == 4) {
				seconds++;
				// Two different things.
				assertFalse(gift.get(2).equals(gift.get(3)));
			}

			for (UnionMath.GiftItem item : gift.subList(2, gift.size())) {
				assertTrue(UnionMath.GIFT_POOL.contains(item));
				picked.merge(item.rarity(), 1, Integer::sum);
			}
		}

		// About one in three has a second thing; rare things are rare.
		assertTrue(seconds > 800 && seconds < 1200, "gifts with two things: " + seconds);
		int all = picked.values().stream().mapToInt(Integer::intValue).sum();
		int rare = picked.getOrDefault(UnionMath.Rarity.RARE, 0);
		assertTrue(rare > all * 6 / 100 && rare < all * 14 / 100, "rare: " + rare + " of " + all);
		assertTrue(picked.getOrDefault(UnionMath.Rarity.COMMON, 0) > picked.getOrDefault(UnionMath.Rarity.UNCOMMON, 0));

		// Without emeralds: a flower and the rest.
		assertTrue(UnionMath.FLOWERS.contains(UnionMath.gift(0, random::nextInt).get(0).id()));
	}

	@Test
	void aGiftIsWrittenDownAndReadBack() {
		List<UnionMath.GiftItem> gift = List.of(new UnionMath.GiftItem("minecraft:emerald", 3, UnionMath.Rarity.COMMON),
			new UnionMath.GiftItem("minecraft:cornflower", 1, UnionMath.Rarity.COMMON),
			new UnionMath.GiftItem("minecraft:diamond", 1, UnionMath.Rarity.RARE));
		String text = UnionMath.writeGift(gift);
		assertEquals("minecraft:emerald*3;minecraft:cornflower*1;minecraft:diamond*1!", text);
		assertEquals(gift, UnionMath.readGift(text));
		// What doesn't read is left out.
		assertEquals(List.of(new UnionMath.GiftItem("minecraft:bread", 2, UnionMath.Rarity.COMMON)),
			UnionMath.readGift("minecraft:bread*2;nonsense;minecraft:apple*x;*3;minecraft:cake*0"));
	}

	// ---- Escalations ---------------------------------------------------------------------------------------------

	/** A prisoner picket going on against Alex, who ignored this many rallies before. */
	private static UnionState picket(int ignored) {
		UnionState state = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, ignored, 0L));
		state = UnionMath.plan(state, ALEX, 1L);
		return state.withRally(state.rally().map(r -> r.started(2L, Optional.of(PRISONER))));
	}

	@Test
	void picketersBreakThePrisonerOutOnlyAfterARallyIgnored() {
		assertFalse(UnionMath.breaksOut(picket(0), CONFIG, true));
		assertTrue(UnionMath.breaksOut(picket(1), CONFIG, true));
		// Not without the mobGriefing rule, nor with the setting off.
		assertFalse(UnionMath.breaksOut(picket(1), CONFIG, false));
		FairTradeConfig.Rallies off = new FairTradeConfig.Rallies();
		off.jailbreak = false;
		assertFalse(UnionMath.breaksOut(picket(1), off, true));
		// A rally at the bell has no prisoner to break out, and a planned one isn't on yet.
		UnionState atBell = picket(1);
		atBell = atBell.withRally(atBell.rally().map(r -> r.started(2L, Optional.empty())));
		assertFalse(UnionMath.breaksOut(atBell, CONFIG, true));
		assertFalse(UnionMath.breaksOut(UnionMath.plan(picket(1).withRally(Optional.empty()), ALEX, 1L), CONFIG, true));
		FairTradeConfig.Rallies later = new FairTradeConfig.Rallies();
		later.jailbreakAfter = 2;
		assertFalse(UnionMath.breaksOut(picket(1), later, true));
		assertTrue(UnionMath.breaksOut(picket(2), later, true));
	}

	@Test
	void oneSoftBlockIsBrokenNeverStone() {
		UnionMath.Side stone = new UnionMath.Side(UnionMath.Cell.HARD, UnionMath.Cell.HARD, true);
		UnionMath.Side glass = new UnionMath.Side(UnionMath.Cell.SOFT, UnionMath.Cell.SOFT, true);
		UnionMath.Side fence = new UnionMath.Side(UnionMath.Cell.SOFT, UnionMath.Cell.OPEN, true);
		UnionMath.Side door = new UnionMath.Side(UnionMath.Cell.DOOR, UnionMath.Cell.DOOR, true);
		UnionMath.Side window = new UnionMath.Side(UnionMath.Cell.OPEN, UnionMath.Cell.SOFT, true);
		UnionMath.Side stoneUnderGlass = new UnionMath.Side(UnionMath.Cell.HARD, UnionMath.Cell.SOFT, true);
		// Stone all round, or glass over stone: no opening.
		assertEquals(Optional.empty(), UnionMath.breach(List.of(stone, stone, stone, stone)));
		assertEquals(Optional.empty(), UnionMath.breach(List.of(stone, stoneUnderGlass)));
		// A fence at the feet, a door (both halves go), a block at the head over an opening.
		assertEquals(Optional.of(new UnionMath.Breach(1, true, false)), UnionMath.breach(List.of(stone, fence, door)));
		assertEquals(Optional.of(new UnionMath.Breach(2, true, false)), UnionMath.breach(List.of(stone, glass, door)));
		assertEquals(Optional.of(new UnionMath.Breach(0, false, true)), UnionMath.breach(List.of(window, fence)));
		// No room past the wall (two blocks thick): the next side.
		UnionMath.Side thick = new UnionMath.Side(UnionMath.Cell.SOFT, UnionMath.Cell.OPEN, false);
		assertEquals(Optional.of(new UnionMath.Breach(1, true, false)), UnionMath.breach(List.of(thick, fence)));
		assertEquals(Optional.empty(), UnionMath.breach(List.of(thick)));
	}

	@Test
	void theCracksSpreadTillTheBlockGoes() {
		assertEquals(0, UnionMath.cracks(0, 6));
		assertEquals(5, UnionMath.cracks(3, 6));
		assertEquals(9, UnionMath.cracks(6, 6));
		assertEquals(9, UnionMath.cracks(60, 6));
	}

	@Test
	void aPrisonerBrokenOutEndsTheRallyAsMetWithoutThanks() {
		UnionState freed = UnionMath.end(picket(1), UnionMath.Outcome.FREED, 2L, CONFIG);
		assertTrue(freed.rally().isEmpty());
		assertTrue(freed.grievances().isEmpty());
		assertEquals(2L + CONFIG.cooldownDays, freed.nextRallyDay());
	}

	@Test
	void theGolemComesDuringABoycottOrAfterTwoRalliesIgnored() {
		UnionState state = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 1, 0L));
		assertFalse(UnionMath.golemDue(state, ALEX, 3L, CONFIG));
		state = state.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 2, 0L));
		assertTrue(UnionMath.golemDue(state, ALEX, 3L, CONFIG));
		// Nobody else, and not with the setting off.
		assertFalse(UnionMath.golemDue(state, STEVE, 3L, CONFIG));
		FairTradeConfig.Rallies off = new FairTradeConfig.Rallies();
		off.golemWarning = false;
		assertFalse(UnionMath.golemDue(state, ALEX, 3L, off));

		// A boycott (rallies ignored forgotten or not): the golem comes.
		UnionState boycott = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 0, 6L));
		assertTrue(UnionMath.golemDue(boycott, ALEX, 3L, CONFIG));
		assertFalse(UnionMath.golemDue(boycott, ALEX, 6L, CONFIG));
	}

	@Test
	void theGolemComesOnceADay() {
		UnionState state = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 3, 9L));
		UnionState sent = UnionMath.golemSent(state, ALEX, 4L);
		assertFalse(UnionMath.golemDue(sent, ALEX, 4L, CONFIG));
		assertTrue(UnionMath.golemDue(sent, ALEX, 5L, CONFIG));
		// The day it came survives new offences, the days going by, rallies and saving.
		sent = offend(sent, ALEX, UnionState.Reason.KILLING, 5, 4L);
		assertFalse(UnionMath.golemDue(sent, ALEX, 4L, CONFIG));
		assertEquals(4L, UnionMath.newDay(sent.withDay(3L, sent.grievances(), 0L), 4L, CONFIG).grievance(ALEX).golemDay());
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, UnionState.CODEC.encodeStart(JsonOps.INSTANCE, sent).getOrThrow()).getOrThrow();
		assertEquals(sent, loaded);
		assertEquals(4L, loaded.grievance(ALEX).golemDay());
		// Saved before the golem: never came.
		var old = UnionState.CODEC.encodeStart(JsonOps.INSTANCE, sent).getOrThrow().getAsJsonObject();
		old.getAsJsonObject("grievances").getAsJsonObject(ALEX.toString()).remove("golem_day");
		assertEquals(-1L, UnionState.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow().grievance(ALEX).golemDay());
	}

	@Test
	void theGolemNeverLeavesLessThanFourHearts() {
		assertEquals(6.0F, UnionMath.golemDamage(20.0F, 1.0F));
		assertEquals(4.0F, UnionMath.golemDamage(12.0F, 1.0F));
		// Only a swing: less than a half heart to take, or nothing at all.
		assertEquals(0.0F, UnionMath.golemDamage(8.5F, 1.0F));
		assertEquals(0.0F, UnionMath.golemDamage(5.0F, 1.0F));
		// On hard the hit comes out half as much again: as much as on normal after all.
		assertEquals(6.0F, UnionMath.golemDamage(20.0F, 1.5F) * 1.5F, 1.0E-4F);
		assertEquals(4.0F, UnionMath.golemDamage(12.0F, 1.5F) * 1.5F, 1.0E-4F);
	}

	/** The bug: a 1x1 cell of glass or planks two blocks high was never broken, one block being no way out. */
	@Test
	void aSoftWallTwoBlocksHighIsOpenedBothBlocks() {
		UnionMath.Side stone = new UnionMath.Side(UnionMath.Cell.HARD, UnionMath.Cell.HARD, true);
		UnionMath.Side glass = new UnionMath.Side(UnionMath.Cell.SOFT, UnionMath.Cell.SOFT, true);
		UnionMath.Side fence = new UnionMath.Side(UnionMath.Cell.SOFT, UnionMath.Cell.OPEN, true);
		UnionMath.Breach both = UnionMath.breach(List.of(stone, glass, glass, glass)).orElseThrow();
		assertEquals(new UnionMath.Breach(1, true, true), both);
		assertEquals(2, both.blocks());
		// One block where one will do, even further from the bell.
		assertEquals(new UnionMath.Breach(2, true, false), UnionMath.breach(List.of(stone, glass, fence)).orElseThrow());
		// No room past it: nothing.
		assertEquals(Optional.empty(), UnionMath.breach(List.of(new UnionMath.Side(UnionMath.Cell.SOFT, UnionMath.Cell.SOFT, false))));
	}

	@Test
	void theDebugSaysWhyNoBreakout() {
		assertEquals(UnionMath.BreakoutBlock.TOO_FEW_IGNORED, UnionMath.breakoutBlock(picket(0), CONFIG, true));
		assertEquals(UnionMath.BreakoutBlock.NO_MOB_GRIEFING, UnionMath.breakoutBlock(picket(1), CONFIG, false));
		assertEquals(UnionMath.BreakoutBlock.READY, UnionMath.breakoutBlock(picket(1), CONFIG, true));
		assertEquals(UnionMath.BreakoutBlock.NO_RALLY, UnionMath.breakoutBlock(picket(1).withRally(Optional.empty()), CONFIG, true));
		UnionState atBell = picket(1);
		atBell = atBell.withRally(atBell.rally().map(r -> r.started(2L, Optional.empty())));
		assertEquals(UnionMath.BreakoutBlock.NOT_A_PICKET, UnionMath.breakoutBlock(atBell, CONFIG, true));
		FairTradeConfig.Rallies off = new FairTradeConfig.Rallies();
		off.jailbreak = false;
		assertEquals(UnionMath.BreakoutBlock.OFF, UnionMath.breakoutBlock(picket(1), off, true));
	}

	@Test
	void theDebugSaysWhyNoGolem() {
		assertEquals(UnionMath.GolemReason.NO_GRIEVANCE, UnionMath.golemReason(UnionState.EMPTY, ALEX, 3L, CONFIG));
		UnionState once = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 1, 0L));
		assertEquals(UnionMath.GolemReason.NOT_YET, UnionMath.golemReason(once, ALEX, 3L, CONFIG));
		UnionState boycott = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 0, 6L));
		assertEquals(UnionMath.GolemReason.DUE, UnionMath.golemReason(boycott, ALEX, 3L, CONFIG));
		assertEquals(UnionMath.GolemReason.DONE_TODAY, UnionMath.golemReason(UnionMath.golemSent(boycott, ALEX, 3L), ALEX, 3L, CONFIG));
		FairTradeConfig.Rallies off = new FairTradeConfig.Rallies();
		off.golemWarning = false;
		assertEquals(UnionMath.GolemReason.OFF, UnionMath.golemReason(boycott, ALEX, 3L, off));
	}

	@Test
	void causesAreCountedAndFadeWithThePoints() {
		UnionState state = UnionMath.offend(UnionState.EMPTY, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.BOATS, 6, 1L);
		state = offend(state, ALEX, UnionState.Reason.PRISONERS, 3, 1L);
		state = offend(state, ALEX, UnionState.Reason.KILLING, 5, 1L);
		UnionState.Grievance g = state.grievance(ALEX);
		assertEquals(Map.of(UnionState.Cause.BOATS, 6, UnionState.Cause.CELLS, 3, UnionState.Cause.KILLING, 5), g.causes());
		assertEquals(g.causes(), UnionMath.causePoints(g));
		// Half paid off: half of each.
		UnionState.Grievance half = new UnionState.Grievance("Alex", 7, g.reasons(), 1L, 0, 0L, -1L, g.causes());
		assertEquals(Map.of(UnionState.Cause.BOATS, 3, UnionState.Cause.CELLS, 2, UnionState.Cause.KILLING, 3), UnionMath.causePoints(half));
		// Forgiven: nothing left.
		assertEquals(Map.of(), UnionMath.forgive(state, ALEX).grievance(ALEX).causes());
		// Saved and loaded with them.
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, UnionState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow()).getOrThrow();
		assertEquals(state, loaded);
		// Saved before causes: none, and the points stand on their own.
		assertEquals(Map.of(), UnionMath.causePoints(new UnionState.Grievance("Alex", 9, Set.of(UnionState.Reason.PRISONERS), 1L, 0, 0L)));
	}

	@Test
	void theDaysEndAreKeptForAWeek() {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.PRISONERS, 6, 4L);
		state = UnionMath.newDay(state, 5L, CONFIG);
		assertEquals(6, state.historyOf(ALEX).at(4L));
		state = offend(state, ALEX, UnionState.Reason.KILLING, 5, 5L);
		// Unloaded for three days: the end of each, fading by forgive_per_day.
		state = UnionMath.newDay(state, 8L, CONFIG);
		assertEquals(List.of(0, 0, 0, 6, 10, 9, 8), state.historyOf(ALEX).oldestFirst());
		assertEquals(List.of(0, 0, 6, 10, 9, 8, 7), state.historyOf(ALEX).week(8L, state.grievance(ALEX).points()));
		// Forgiven: the history stays a week, then goes.
		state = UnionMath.forgive(state, ALEX);
		state = UnionMath.newDay(state, 9L, CONFIG);
		assertEquals(0, state.historyOf(ALEX).at(8L));
		state = UnionMath.newDay(state, 20L, CONFIG);
		assertTrue(state.history().isEmpty());
		// The journal stays two weeks.
		assertFalse(state.isEmpty());
		state = UnionMath.newDay(state, 30L, CONFIG);
		assertTrue(state.isEmpty());
	}

	@Test
	void theHistorySavedAndLoaded() {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.PRISONERS, 6, 4L);
		state = UnionMath.newDay(state, 6L, CONFIG);
		var json = UnionState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		UnionState loaded = UnionState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
		assertEquals(state, loaded);
		assertEquals(2, json.getAsJsonObject().getAsJsonObject("history").getAsJsonObject(ALEX.toString()).get("format").getAsInt());
		// Saved before the history was kept: none, the rest as it was.
		var old = json.getAsJsonObject().deepCopy();
		old.remove("history");
		UnionState read = UnionState.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertTrue(read.history().isEmpty());
		assertEquals(state.grievances(), read.grievances());
	}

	// ---- The journal ----------------------------------------------------------------------------------------------

	private static final String LIBRARIAN = "minecraft:librarian";

	private static List<UnionJournal.Kind> kinds(UnionState state, UUID player) {
		return state.journalOf(player).entries().stream().map(UnionJournal.Entry::kind).toList();
	}

	@Test
	void offencesAreWrittenInTheJournal() {
		UnionState state = new UnionState(4L, Map.of(), Optional.empty(), 0L);
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 3, 4L, 6000, LIBRARIAN);
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 3, 4L, 7000, LIBRARIAN);
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.KILLING, UnionState.Cause.HIT, 1, 4L, 8000, "minecraft:mason");
		List<UnionJournal.Entry> entries = state.journalOf(ALEX).entries();
		// The same thing twice in a row the same day: once, counted.
		assertEquals(List.of(new UnionJournal.Entry(4L, 7000, UnionJournal.Kind.CELLS, LIBRARIAN, 2, 6, 6),
			new UnionJournal.Entry(4L, 8000, UnionJournal.Kind.HIT, "minecraft:mason", 1, 1, 7)), entries);
		assertEquals(Map.of(UnionState.Cause.CELLS, 6, UnionState.Cause.HIT, 1), state.grievance(ALEX).causes());
		assertTrue(state.journalOf(STEVE).isEmpty());

		// The petition handed and signed, then new offence: the promise broken.
		state = UnionMath.plan(state, ALEX, 4L);
		state = UnionMath.handPetition(state, PETITION, 4L, 9000);
		state = UnionMath.sign(state, 4L, 9500, 2);
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.BOATS, 3, 4L, 10000, LIBRARIAN);
		assertEquals(List.of(UnionJournal.Kind.CELLS, UnionJournal.Kind.HIT, UnionJournal.Kind.PETITION_HANDED, UnionJournal.Kind.PETITION_SIGNED,
			UnionJournal.Kind.BOATS, UnionJournal.Kind.PROMISE_BROKEN), kinds(state, ALEX));
		assertEquals(0, state.journalOf(ALEX).last().delta());
		assertEquals(10, state.journalOf(ALEX).last().after());
	}

	@Test
	void quietDaysFadeInTheJournal() {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.PRISONERS, 6, 4L);
		state = UnionMath.newDay(state, 8L, CONFIG);
		List<UnionJournal.Entry> entries = state.journalOf(ALEX).entries();
		assertEquals(5, entries.size());
		assertEquals(List.of(5, 4, 3, 2), entries.subList(1, 5).stream().map(UnionJournal.Entry::after).toList());
		assertEquals(List.of(5L, 6L, 7L, 8L), entries.subList(1, 5).stream().map(UnionJournal.Entry::day).toList());
		assertTrue(entries.subList(1, 5).stream().allMatch(e -> e.kind() == UnionJournal.Kind.DECAY && e.delta() == -1 && e.tick() == 0));
		assertEquals(2, state.grievance(ALEX).points());
		// Only two weeks are kept.
		state = UnionMath.newDay(state, 30L, CONFIG);
		assertTrue(state.journal().isEmpty());
		assertTrue(state.isEmpty());
	}

	@Test
	void ralliesBoycottsAndForgivenessAreWritten() {
		UnionState state = offend(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.PRISONERS, 12, 4L);
		state = UnionMath.plan(state, ALEX, 4L);
		state = UnionMath.newDay(state, 5L, CONFIG);
		state = UnionMath.start(state, state.rally().orElseThrow().started(5L, Optional.empty()), 5L, 6000);
		state = UnionMath.end(state, UnionMath.Outcome.PAID, 5L, 9000, CONFIG);
		UnionJournal journal = state.journalOf(ALEX);
		UnionJournal.Entry started = journal.entries().get(journal.entries().size() - 2);
		assertEquals(UnionJournal.Kind.RALLY_STARTED, started.kind());
		assertEquals(0, started.delta());
		assertEquals(11, started.after());
		assertEquals(new UnionJournal.Entry(5L, 9000, UnionJournal.Kind.RALLY_PAID, "", 1, -6, 5), journal.last());

		// Ignored a third time: a boycott, which ends with the days and forgives half.
		state = UnionState.EMPTY.withGrievance(ALEX, new UnionState.Grievance("Alex", 20, Set.of(UnionState.Reason.PRISONERS), 1L, 2, 0L))
			.withRally(Optional.of(new UnionState.Rally(ALEX, "Alex", Set.of(UnionState.Reason.PRISONERS), 1L, true, Optional.empty(), Optional.empty())));
		state = UnionMath.end(state, UnionMath.Outcome.IGNORED, 1L, 15000, CONFIG);
		assertEquals(List.of(UnionJournal.Kind.RALLY_IGNORED, UnionJournal.Kind.BOYCOTT_STARTED), kinds(state, ALEX));
		state = UnionMath.newDay(state, 5L, CONFIG);
		assertEquals(new UnionJournal.Entry(5L, 0, UnionJournal.Kind.BOYCOTT_ENDED, "", 1, -8, 8), state.journalOf(ALEX).last());
		assertEquals(8, state.grievance(ALEX).points());

		// Forgiven: everything, written as such; nothing to forgive, nothing written.
		state = UnionMath.forgive(state, ALEX, UnionJournal.Kind.FORGIVEN, 5L, 100);
		assertEquals(new UnionJournal.Entry(5L, 100, UnionJournal.Kind.FORGIVEN, "", 1, -8, 0), state.journalOf(ALEX).last());
		assertEquals(state, UnionMath.forgive(state, STEVE, UnionJournal.Kind.FORGIVEN, 5L, 100));
		// Called off by an operator: nothing.
		UnionState planned = UnionMath.plan(offend(state, ALEX, UnionState.Reason.PRISONERS, 12, 5L), ALEX, 5L);
		assertEquals(planned.journalOf(ALEX), UnionMath.end(planned, UnionMath.Outcome.CALLED_OFF, 5L, 0, CONFIG).journalOf(ALEX));
	}

	@Test
	void theJournalSavedAndLoaded() {
		UnionState state = UnionMath.offend(new UnionState(4L, Map.of(), Optional.empty(), 0L), ALEX, "Alex", UnionState.Reason.KILLING,
			UnionState.Cause.HIT, 1, 4L, 1234, LIBRARIAN);
		state = UnionMath.newDay(state, 6L, CONFIG);
		var json = UnionState.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		assertEquals(state, UnionState.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		var saved = json.getAsJsonObject().getAsJsonObject("journal").getAsJsonObject(ALEX.toString());
		assertEquals(2, saved.get("format").getAsInt());
		assertEquals("hit", saved.getAsJsonArray("entries").get(0).getAsJsonObject().get("kind").getAsString());
		// Saved before the journal was kept: none, the rest as it was.
		var old = json.getAsJsonObject().deepCopy();
		old.remove("journal");
		UnionState read = UnionState.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow();
		assertTrue(read.journal().isEmpty());
		assertEquals(state.grievances(), read.grievances());
		assertEquals(state.history(), read.history());
	}

	// ---- Found in the 0.3.0 review --------------------------------------------------------------------------------

	@Test
	void aRallyWhoseCulpritStaysAwayIsDropped() {
		// Planned for day 2; the culprit doesn't come online, so it never starts and holds the village's one rally.
		UnionState state = offend(new UnionState(1L, Map.of(), Optional.empty(), 0L), ALEX, UnionState.Reason.KILLING, 60, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		assertTrue(UnionMath.newDay(state, 2L + UnionMath.STALE_DAYS, CONFIG).rally().isPresent());
		UnionState later = UnionMath.newDay(state, 3L + UnionMath.STALE_DAYS, CONFIG);
		assertTrue(later.rally().isEmpty());
		// Since 0.4.2 counted as ignored (staying offline dodged every rally), and still held to account.
		assertEquals(1, later.grievance(ALEX).ignored());
		assertTrue(later.grievance(ALEX).points() > 0);
		// So another culprit can be rallied against, after the usual break.
		later = offend(later, STEVE, UnionState.Reason.PRISONERS, 80, later.day());
		assertEquals(Optional.of(STEVE), UnionMath.culprit(later, later.day() + CONFIG.cooldownDays, CONFIG));

		// A signed promise left unkept by a culprit who stays away doesn't hold the village forever either.
		UnionState signed = UnionMath.sign(petitioned(UnionState.Reason.PRISONERS), 4L, 2);
		long deadline = signed.rally().orElseThrow().day();
		assertTrue(UnionMath.newDay(signed, deadline + UnionMath.STALE_DAYS, CONFIG).rally().isPresent());
		assertTrue(UnionMath.newDay(signed, deadline + UnionMath.STALE_DAYS + 1, CONFIG).rally().isEmpty());
	}

	@Test
	void aKillingDuringARallyIsDemandedToo() {
		UnionState state = offend(UnionState.EMPTY, ALEX, UnionState.Reason.PRISONERS, 12, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		state = state.withRally(state.rally().map(r -> r.started(2L, Optional.of(PRISONER))));
		assertEquals(Set.of(UnionState.Reason.PRISONERS), UnionMath.demandsNow(state, state.rally().orElseThrow()));
		// The culprit kills the prisoner: letting nobody out now doesn't put that right.
		state = offend(state, ALEX, UnionState.Reason.KILLING, 10, 2L);
		assertEquals(Set.of(UnionState.Reason.PRISONERS, UnionState.Reason.KILLING), UnionMath.demandsNow(state, state.rally().orElseThrow()));
	}

	@Test
	void prisonersAreBlamedOnWhoTradedWithThem() {
		UUID other = UUID.fromString("00000000-0000-0000-0000-000000000c12");
		UnionState state = UnionMath.offend(UnionState.EMPTY, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 6, 1L, 0, "", PRISONER);
		state = UnionMath.offend(state, STEVE, "Steve", UnionState.Reason.PRISONERS, UnionState.Cause.BOATS, 6, 1L, 0, "", other);
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 6, 1L, 0, "", PRISONER);
		assertEquals(List.of(PRISONER), state.grievance(ALEX).prisoners());
		assertEquals(List.of(other), state.grievance(STEVE).prisoners());
		// A killing has no prisoner to blame.
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.KILLING, UnionState.Cause.KILLING, 6, 1L, 0, "", null);
		assertEquals(List.of(PRISONER), state.grievance(ALEX).prisoners());
		// Only so many remembered, the latest.
		for (int i = 0; i < UnionState.Grievance.MAX_PRISONERS + 5; i++) {
			state = UnionMath.offend(state, STEVE, "Steve", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 1, 1L, 0, "", new UUID(7L, i));
		}

		List<UUID> remembered = state.grievance(STEVE).prisoners();
		assertEquals(UnionState.Grievance.MAX_PRISONERS, remembered.size());
		assertEquals(new UUID(7L, UnionState.Grievance.MAX_PRISONERS + 4), remembered.getLast());
		// Kept while anything is held against the player, through the days, an ignored or paid rally.
		assertEquals(List.of(PRISONER), UnionMath.newDay(state, 3L, CONFIG).grievance(ALEX).prisoners());
		UnionState planned = UnionMath.plan(state, ALEX, 1L);
		assertEquals(List.of(PRISONER), UnionMath.end(planned, UnionMath.Outcome.IGNORED, 2L, CONFIG).grievance(ALEX).prisoners());
		assertEquals(List.of(PRISONER), UnionMath.end(planned, UnionMath.Outcome.PAID, 2L, CONFIG).grievance(ALEX).prisoners());
		// Forgiven, forgotten.
		assertTrue(UnionMath.end(planned, UnionMath.Outcome.MET, 2L, CONFIG).grievance(ALEX).prisoners().isEmpty());
		// A prisoner gone (dead, turned) is no longer anybody's to let out.
		assertEquals(List.of(), UnionMath.released(state, PRISONER).grievance(ALEX).prisoners());
	}

	@Test
	void aHomeWreckedIsRememberedTillPutRight() {
		UUID baker = UUID.fromString("00000000-0000-0000-0000-0000000ba4e5");
		UUID smith = UUID.fromString("00000000-0000-0000-0000-00000005a17b");
		UnionState state = UnionMath.offend(UnionState.EMPTY, ALEX, "Alex", UnionState.Reason.HOMES, UnionState.Cause.HOMES, 2, 1L, 0,
			"minecraft:farmer", null);
		state = UnionMath.wrecked(state, ALEX, new UnionState.Wrecked(baker, true));
		state = UnionMath.wrecked(state, ALEX, new UnionState.Wrecked(smith, false));
		// The same villager's bed again: once.
		state = UnionMath.wrecked(state, ALEX, new UnionState.Wrecked(baker, true));
		UnionState.Grievance g = state.grievance(ALEX);
		assertEquals(2, g.points());
		assertEquals(Set.of(UnionState.Reason.HOMES), g.reasons());
		assertEquals(List.of(new UnionState.Wrecked(baker, true), new UnionState.Wrecked(smith, false)), g.wrecked());
		assertEquals(2, g.causes().get(UnionState.Cause.HOMES));
		// Nobody to remember it against: nothing.
		assertEquals(UnionState.EMPTY, UnionMath.wrecked(UnionState.EMPTY, STEVE, new UnionState.Wrecked(baker, true)));
		// Kept through the days and an ignored rally; forgotten when forgiven; the villager gone, gone from it.
		assertEquals(g.wrecked(), UnionMath.newDay(state, 2L, CONFIG).grievance(ALEX).wrecked());
		state = offend(state, ALEX, UnionState.Reason.HOMES, 10, 1L);
		UnionState planned = UnionMath.plan(state, ALEX, 1L);
		assertEquals(g.wrecked(), UnionMath.end(planned, UnionMath.Outcome.IGNORED, 2L, CONFIG).grievance(ALEX).wrecked());
		assertTrue(UnionMath.end(planned, UnionMath.Outcome.MET, 2L, CONFIG).grievance(ALEX).wrecked().isEmpty());
		assertEquals(List.of(new UnionState.Wrecked(smith, false)), UnionMath.released(state, baker).grievance(ALEX).wrecked());

		// A home wrecked is an offence in the journal, its own cause, and names whose home it was.
		assertTrue(UnionJournal.Kind.HOMES.offence());
		assertEquals(UnionJournal.Kind.HOMES, UnionJournal.Kind.of(UnionState.Cause.HOMES));
		assertEquals(UnionState.Cause.HOMES, UnionState.Cause.of(UnionState.Reason.HOMES));
		assertEquals(JournalWords.Form.WHOM, JournalWords.form(UnionJournal.Kind.HOMES));
		assertEquals(UnionJournal.Kind.HOMES, state.journalOf(ALEX).entries().getFirst().kind());
	}

	@Test
	void tipsSoftenTheGrudgeButNotBelowNone() {
		UnionState state = offend(UnionState.EMPTY, ALEX, UnionState.Reason.PRISONERS, 3, 5);
		UnionState softer = UnionMath.soften(state, ALEX, 1);
		assertEquals(2, softer.grievance(ALEX).points());
		assertEquals(state.grievance(ALEX).reasons(), softer.grievance(ALEX).reasons());
		UnionState none = UnionMath.soften(softer, ALEX, 5);
		assertEquals(0, none.grievance(ALEX).points());
		assertTrue(none.grievance(ALEX).reasons().isEmpty());
		// Nothing held against the player: nothing changes, and nothing is written for someone else.
		assertEquals(state, UnionMath.soften(state, STEVE, 1));
		assertEquals(state, UnionMath.soften(state, ALEX, 0));
	}

	// ---- 0.4.2 ------------------------------------------------------------------------------------------------------

	/** 1: rallies ignored are forgotten with the grievance: no golem for ever, thanks possible again. */
	@Test
	void ignoredRalliesFadeWithTheGrievance() {
		UnionState.Grievance g = new UnionState.Grievance("Alex", 2, Set.of(UnionState.Reason.PRISONERS), 10L, 2, 0L);
		UnionState state = new UnionState(10L, Map.of(ALEX, g), Optional.empty(), 0L);
		assertEquals(2, UnionMath.newDay(state, 11L, CONFIG).grievance(ALEX).ignored(), "still held against them: the count stays");
		UnionState faded = UnionMath.newDay(state, 20L, CONFIG);
		assertTrue(faded.grievances().isEmpty(), "nothing held: ignored rallies forgotten too: " + faded.grievances());
		assertEquals(UnionMath.GolemReason.NO_GRIEVANCE, UnionMath.golemReason(faded, ALEX, 20L, CONFIG));

		// The same day, before the day turns: points gone, the golem stays home all the same.
		UnionState spent = new UnionState(10L, Map.of(ALEX, new UnionState.Grievance("Alex", 0, Set.of(), 10L, 5, 0L)), Optional.empty(), 0L);
		assertEquals(UnionMath.GolemReason.NO_GRIEVANCE, UnionMath.golemReason(spent, ALEX, 10L, CONFIG));
	}

	/** 2: a moved bell's union merges into the next one: the larger of each, never added up. */
	@Test
	void unionsMergeWithoutAddingUp() {
		UnionState old = offend(UnionState.EMPTY, ALEX, UnionState.Reason.PRISONERS, 8, 5L);
		old = offend(old, STEVE, UnionState.Reason.KILLING, 6, 5L);
		UnionState there = offend(UnionState.EMPTY, ALEX, UnionState.Reason.HOMES, 5, 5L);
		UnionState merged = UnionMath.merge(there, old);
		assertEquals(8, merged.grievance(ALEX).points());
		assertEquals(Set.of(UnionState.Reason.PRISONERS, UnionState.Reason.HOMES), merged.grievance(ALEX).reasons());
		assertEquals(6, merged.grievance(STEVE).points());
		assertEquals(merged, UnionMath.merge(merged, old), "merging again changes nothing");

		// The bell broken mid-rally: the rally goes along to the new bell, it isn't planned again.
		UnionState.Rally going = new UnionState.Rally(ALEX, "Alex", Set.of(UnionState.Reason.PRISONERS), 5L, true, Optional.empty(), Optional.empty());
		UnionState rallying = old.withRally(Optional.of(going));
		assertEquals(Optional.of(going), UnionMath.merge(UnionState.EMPTY, rallying).rally());
		UnionState.Rally own = new UnionState.Rally(STEVE, "Steve", Set.of(UnionState.Reason.KILLING), 6L, false, Optional.empty(), Optional.empty());
		assertEquals(Optional.of(own), UnionMath.merge(there.withRally(Optional.of(own)), rallying).rally(), "the new bell's own rally stays");
	}

	/** 3: the kind word for putting things right comes once in met_gossip_days at most. */
	@Test
	void theKindWordComesOnceAWeek() {
		UnionState state = UnionState.EMPTY;
		assertTrue(UnionMath.metGossipDue(state, ALEX, 10L, CONFIG));
		state = state.withStanding(ALEX, state.standingOf(ALEX).withMetGossip(10L));
		assertFalse(UnionMath.metGossipDue(state, ALEX, 16L, CONFIG));
		assertTrue(UnionMath.metGossipDue(state, ALEX, 17L, CONFIG));
		assertTrue(UnionMath.metGossipDue(state, STEVE, 16L, CONFIG), "somebody else's week");
	}

	/** 4: hits bring no rally (nothing to put right); the hitter alone is refused trade. */
	@Test
	void hitsBringNoRallyButNoTrade() {
		UnionState state = UnionMath.offend(UnionState.EMPTY, ALEX, "Alex", UnionState.Reason.HITS, UnionState.Cause.HIT, 20, 1L);
		assertEquals(Optional.empty(), UnionMath.culprit(state, 1L, CONFIG));
		assertTrue(UnionMath.refusedForHits(state, ALEX));
		assertFalse(UnionMath.refusedForHits(state, STEVE));

		state = offend(state, ALEX, UnionState.Reason.PRISONERS, 2, 1L);
		assertEquals(Optional.of(ALEX), UnionMath.culprit(state, 1L, CONFIG));
		assertEquals(Set.of(UnionState.Reason.PRISONERS), UnionMath.plan(state, ALEX, 1L).rally().orElseThrow().demands(), "hits are no demand");
	}

	/** 4: a save of format 1 counted hits as a killing; read now, they are hits. */
	@Test
	void oldHitsReadAsHits() {
		String json = """
			{"format": 1, "day": 3, "grievances": {"00000000-0000-0000-0000-00000000a1e5": {"name": "Alex", "points": 12,
			"reasons": ["killing"], "causes": {"hit": 12}}, "00000000-0000-0000-0000-0000000057e5": {"name": "Steve", "points": 9,
			"reasons": ["killing"], "causes": {"killing": 5, "hit": 4}}}}""";
		UnionState state = UnionState.CODEC.parse(JsonOps.INSTANCE, com.google.gson.JsonParser.parseString(json)).getOrThrow();
		assertEquals(Set.of(UnionState.Reason.HITS), state.grievance(ALEX).reasons());
		assertEquals(Set.of(UnionState.Reason.KILLING, UnionState.Reason.HITS), state.grievance(STEVE).reasons());
	}

	/** 5: a locked-up child is held against whoever shut it in, by their trace; without one, nobody. */
	@Test
	void aChildIsBlamedOnItsJailerOnly() {
		ChildTrace built = new ChildTrace(ALEX, "Alex", 10L);
		ChildTrace boat = new ChildTrace(STEVE, "Steve", 9L);
		assertEquals(Optional.of(built), UnionMath.childCulprit(null, false, built, 11L, 1));
		assertEquals(Optional.empty(), UnionMath.childCulprit(null, false, built, 12L, 1), "too old a trace");
		assertEquals(Optional.of(boat), UnionMath.childCulprit(boat, true, built, 10L, 1), "in a boat: who put the boat down");
		assertEquals(Optional.empty(), UnionMath.childCulprit(null, true, built, 10L, 1), "a boat nobody put down");
		assertEquals(Optional.empty(), UnionMath.childCulprit(null, false, null, 10L, 1));
	}

	/** 6: a culprit who stayed away for the whole of a rally has it counted as ignored. */
	@Test
	void stayingAwayCountsAsIgnored() {
		UnionState state = offend(UnionState.EMPTY.withDay(1L, Map.of(), 0L), ALEX, UnionState.Reason.PRISONERS, 30, 1L);
		state = UnionMath.plan(state, ALEX, 1L);
		assertEquals(0, UnionMath.newDay(state, 2L + UnionMath.STALE_DAYS, CONFIG).grievance(ALEX).ignored(), "still waiting for them");
		UnionState after = UnionMath.newDay(state, 3L + UnionMath.STALE_DAYS, CONFIG);
		assertTrue(after.rally().isEmpty());
		assertEquals(1, after.grievance(ALEX).ignored());
	}

	/** 7: tips don't buy off a killing; a payoff grows with the grievance and with each payoff. */
	@Test
	void tipsSpareKillingsAndPayoffsGrow() {
		UnionState state = UnionMath.offend(UnionState.EMPTY, ALEX, "Alex", UnionState.Reason.KILLING, UnionState.Cause.KILLING, 10, 1L);
		state = UnionMath.offend(state, ALEX, "Alex", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 6, 1L);
		assertEquals(10, UnionMath.soften(state, ALEX, 100).grievance(ALEX).points(), "the killing's share stays");

		UnionState.Rally rally = new UnionState.Rally(ALEX, "Alex", Set.of(UnionState.Reason.PRISONERS), 1L, true, Optional.empty(), Optional.empty());
		UnionState rallying = state.withRally(Optional.of(rally));
		int first = UnionMath.payoff(rallying, rally, 1L, CONFIG);
		assertEquals(CONFIG.payoff + 16 / CONFIG.payoffPerPoints, first);
		UnionState paidOnce = rallying.withStanding(ALEX, rallying.standingOf(ALEX).withPaid(1L));
		assertEquals((int) Math.ceil(first * 1.5), UnionMath.payoff(paidOnce, rally, 2L, CONFIG));
		assertEquals(first, UnionMath.payoff(paidOnce, rally, 1L + CONFIG.payoffMemoryDays, CONFIG), "an old payoff is forgotten");
	}

	/** 8: only the best MAX_PATRONS are counted. */
	@Test
	void patronsAreCapped() {
		UnionState state = UnionState.EMPTY;
		for (int i = 0; i < UnionMath.MAX_PATRONS + 5; i++) {
			state = UnionMath.traded(state, new UUID(1L, i), "p" + i, 1L);
		}

		assertEquals(UnionMath.MAX_PATRONS, state.patrons().size());
	}
}
