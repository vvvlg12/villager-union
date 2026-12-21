package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntUnaryOperator;

import org.jspecify.annotations.Nullable;

/**
 * How a village's union changes, without the world: grievances add up and fade, a rally is planned against the player
 * the village holds most against, and it ends one of three ways. Rallies ignored often enough end in a boycott. A village
 * with nothing to hold against anybody now and then thanks the player who trades with it most.
 */
public final class UnionMath {
	/** Grievance points are capped, so a player who did a lot can still make up for it. */
	public static final int MAX_POINTS = 100;
	/** A planned rally that hasn't started this many days after its day (the culprit stayed away) is off. */
	public static final int STALE_DAYS = 2;
	/** The placard picture with the culprit's face on it. */
	public static final String CULPRIT_PICTURE = "culprit";
	/** Placard pictures that go with any rally: an emerald going down (against the markups) and a fist. */
	public static final List<String> SLOGANS = List.of("emerald", "fist");
	/** Trades are counted up to this, so the count can't run over. */
	public static final int MAX_TRADES = 100_000;
	/** Players whose trades with a village are counted for its thanks, the best of them. */
	public static final int MAX_PATRONS = 32;
	/** About how many rallying villagers carry the culprit's face. */
	private static final int FACE_PERCENT = 20;
	/** ...and how many when the culprit signed the petition and broke their word. */
	private static final int ANGRY_FACE_PERCENT = 40;

	private UnionMath() {
	}

	/** How a rally ended. */
	public enum Outcome {
		/** The player put right what the villagers demanded: all is forgiven. */
		MET,
		/** The player signed the petition and kept their word before the rally came: all is forgiven. */
		KEPT,
		/** Somebody paid the union off: half the grievance is forgiven. */
		PAID,
		/**
		 * The picketers broke the prisoner out themselves: the rally is over as if its demand were met, but the village
		 * doesn't think better of the culprit for it.
		 */
		FREED,
		/** The working day ended with nothing done: one more rally ignored. */
		IGNORED,
		/** Called off by an operator: nothing changes. */
		CALLED_OFF
	}

	/**
	 * The player gave the village offence today. One who signed the village's petition broke their word with it: the
	 * rally doesn't wait for the deadline. A thanks going on is off.
	 */
	public static UnionState offend(UnionState state, UUID player, String name, UnionState.Reason reason, int points, long today) {
		return offend(state, player, name, reason, UnionState.Cause.of(reason), points, today);
	}

	/** The same, with what exactly it was for (a boat rather than a cell), for the player's tablet. */
	public static UnionState offend(UnionState state, UUID player, String name, UnionState.Reason reason, UnionState.Cause cause, int points,
		long today) {
		return offend(state, player, name, reason, cause, points, today, 0, "");
	}

	/**
	 * The same, written into the player's journal at that time of day: about whom (a villager's profession, a child, or
	 * nobody, see {@link UnionJournal.Entry#who}).
	 */
	public static UnionState offend(UnionState state, UUID player, String name, UnionState.Reason reason, UnionState.Cause cause, int points,
		long today, int tick, String who) {
		return offend(state, player, name, reason, cause, points, today, tick, who, null);
	}

	/**
	 * The same, with the villager kept locked up or in a boat the player traded with, if that was it: the player is to
	 * let that one out (see {@link UnionState.Grievance#prisoners}).
	 */
	public static UnionState offend(UnionState state, UUID player, String name, UnionState.Reason reason, UnionState.Cause cause, int points,
		long today, int tick, String who, @Nullable UUID prisoner) {
		if (points <= 0) {
			return state;
		}

		UnionState.Grievance old = state.grievance(player);
		Set<UnionState.Reason> reasons = EnumSet.of(reason);
		reasons.addAll(old.reasons());
		Map<UnionState.Cause, Integer> causes = new EnumMap<>(UnionState.Cause.class);
		causes.putAll(old.causes());
		causes.merge(cause, points, (a, b) -> Math.min(MAX_POINTS, a + b));
		int ordinary = Math.min(MAX_POINTS, old.ordinaryPoints() + points);
		List<UUID> prisoners = new ArrayList<>(old.prisoners());
		if (prisoner != null) {
			// The latest at the end.
			prisoners.remove(prisoner);
			prisoners.add(prisoner);
		}

		UnionState.Grievance changed = new UnionState.Grievance(name, ordinary, reasons, today, old.ignored(), old.boycottUntil(),
			old.golemDay(), causes, prisoners, old.wrecked(), old.cures());
		return recordOffence(state, player, changed, cause, who, today, tick);
	}

	/** One timed entry per villager. Renewing it neither stacks points nor creates a demand a player cannot fulfil. */
	public static UnionState repeatCure(UnionState state, UUID player, String name, UUID villager, long until, int points, int tick, String who) {
		UnionState.Grievance old = state.grievance(player);
		Map<UUID, UnionState.Cure> cures = new LinkedHashMap<>(old.cures());
		cures.put(villager, new UnionState.Cure(until, points));
		UnionState.Grievance changed = new UnionState.Grievance(name, old.ordinaryPoints(), old.reasons(), old.lastDay(), old.ignored(),
			old.boycottUntil(), old.golemDay(), old.causes(), old.prisoners(), old.wrecked(), cures);
		return recordOffence(state, player, changed, UnionState.Cause.CURE, who, state.day(), tick);
	}

	/**
	 * The key of a singing fish's timed points among the cures: one entry per player and village, so another night's
	 * song renews it rather than adding up (no villager has this id).
	 */
	public static final UUID NOISE = UUID.nameUUIDFromBytes("fairtrade:fish_noise".getBytes(java.nio.charset.StandardCharsets.UTF_8));

	/** Villagers woken by a singing fish: timed points like a repeated cure's, nothing a rally could demand. */
	public static UnionState fishNoise(UnionState state, UUID player, String name, long until, int points, int tick, String who) {
		UnionState.Grievance old = state.grievance(player);
		Map<UUID, UnionState.Cure> cures = new LinkedHashMap<>(old.cures());
		cures.put(NOISE, new UnionState.Cure(until, points));
		UnionState.Grievance changed = new UnionState.Grievance(name, old.ordinaryPoints(), old.reasons(), old.lastDay(), old.ignored(),
			old.boycottUntil(), old.golemDay(), old.causes(), old.prisoners(), old.wrecked(), cures);
		return recordOffence(state, player, changed, UnionState.Cause.NOISE, who, state.day(), tick);
	}

	private static UnionState recordOffence(UnionState state, UUID player, UnionState.Grievance changed, UnionState.Cause cause, String who, long today, int tick) {
		int after = changed.points();
		UnionState offended = note(state.withGrievance(player, changed), player, UnionJournal.Kind.of(cause), who, state.grievance(player).points(), after, today, tick);
		UnionState.Patron patron = offended.patrons().get(player);
		if (patron != null) {
			// The quiet days start again.
			Map<UUID, UnionState.Patron> patrons = new LinkedHashMap<>(offended.patrons());
			patrons.put(player, new UnionState.Patron(patron.name(), patron.trades(), today));
			offended = offended.withPatrons(patrons);
		}

		if (offended.thanks().isPresent()) {
			offended = offended.withThanks(Optional.empty(), today + 1);
		}

		Optional<UnionState.Rally> signed = state.rally().filter(r -> r.culprit().equals(player) && !r.active() && r.signed());
		if (signed.isEmpty()) {
			return offended;
		}

		UnionState.Petition petition = signed.get().petition().orElseThrow();
		UnionState.Rally broken = signed.get().postponed(today)
			.withPetition(new UnionState.Petition(petition.id(), UnionState.Petition.Status.BROKEN, petition.deadline()));
		return note(offended.withRally(Optional.of(broken)), player, UnionJournal.Kind.PROMISE_BROKEN, "", after, after, today, tick);
	}

	/** The thing written into the player's journal: what happened, about whom, and the points held against them before and after. */
	public static UnionState note(UnionState state, UUID player, UnionJournal.Kind kind, String who, int before, int after, long today, int tick) {
		return state.journaled(player, UnionJournal.Entry.of(today, tick, kind, who, after - before, after));
	}

	/**
	 * Brings the union up to a new day: grievances fade by forgive_per_day for each day without new offence, and
	 * boycotts that have run out end (forgiving half). The clock set back changes nothing.
	 */
	public static UnionState newDay(UnionState state, long today, FairTradeConfig.Rallies config) {
		if (today <= state.day()) {
			return state;
		}

		Map<UUID, UnionState.Grievance> grievances = new LinkedHashMap<>();
		Map<UUID, UnionJournal> journal = new LinkedHashMap<>(state.journal());
		for (Map.Entry<UUID, UnionState.Grievance> entry : state.grievances().entrySet()) {
			UnionState.Grievance g = entry.getValue();
			long quiet = Math.max(state.day(), g.lastDay());
			long quietDays = Math.max(0L, today - quiet);
			int points = (int) Math.max(0L, g.ordinaryPoints() - quietDays * Math.max(0, config.forgivePerDay));
			Map<UUID, UnionState.Cure> cures = new LinkedHashMap<>(g.cures());
			cures.values().removeIf(cure -> cure.until() <= today);
			UnionJournal days = faded(state.journalOf(entry.getKey()), g, state.day(), today, config);
			int ignored = g.ignored();
			long boycottUntil = g.boycottUntil();
			if (boycottUntil > 0L && today >= boycottUntil) {
				int left = g.totalAt(points / 2, today);
				days = days.add(UnionJournal.Entry.of(today, 0, UnionJournal.Kind.BOYCOTT_ENDED, "", left - g.totalAt(points, today), left));
				points /= 2;
				ignored = 0;
				boycottUntil = 0L;
			}

			// Nothing held against the player any more and no boycott: the rallies they ignored are forgotten too (they used
			// to stay for ever, with the golem coming each day and no thanks for anybody).
			if (points <= 0 && boycottUntil <= 0L) {
				ignored = 0;
			}

			journal.put(entry.getKey(), days);

			Set<UnionState.Reason> reasons = points > 0 ? g.reasons() : Set.of();
			UnionState.Grievance faded = new UnionState.Grievance(g.name(), points, reasons, g.lastDay(), ignored, boycottUntil, g.golemDay(),
				points > 0 ? g.causes() : Map.of(), points > 0 ? g.prisoners() : List.of(), points > 0 ? g.wrecked() : List.of(), cures);
			if (!faded.isEmpty()) {
				grievances.put(entry.getKey(), faded);
			}
		}

		// A planned rally against a player the village no longer holds anything against is off; a promise signed holds.
		// The grievance fading overnight doesn't call it off: the village said it rallies tomorrow. One that never started
		// (the culprit stayed away) is off a few days after its day, so it doesn't hold the village's one rally against
		// everybody else, and counts as ignored (see keptAway).
		Optional<UnionState.Rally> rally = state.rally()
			.filter(r -> r.active() || today <= r.day() + STALE_DAYS
				&& (r.promised() || grievances.getOrDefault(r.culprit(), UnionState.Grievance.NONE).points() > 0));
		// Only the last two weeks are kept.
		journal.replaceAll((player, days) -> days.since(today));
		journal.values().removeIf(UnionJournal::isEmpty);
		UnionState brought = state.withRally(rally).withDay(today, grievances, state.nextRallyDay()).withHistory(history(state, today, config))
			.withJournal(journal);
		Optional<UnionState.Rally> before = state.rally();
		if (before.isPresent() && rally.isEmpty() && keptAway(before.get(), today)
			&& grievances.getOrDefault(before.get().culprit(), UnionState.Grievance.NONE).points() > 0) {
			// The culprit stayed away for the whole of it: as good as ignored, or staying offline would dodge every rally.
			brought = end(brought.withRally(before), Outcome.IGNORED, today, config);
		}

		return brought;
	}

	/**
	 * A union whose day is still to come: its world's clock was set back (/time set day) before the mod kept its own
	 * count of days, and since then nothing of it moved, waiting for the clock to catch up: no grievance faded, no
	 * boycott ended, no rally came. Every day it keeps moves back by as much, so what was three days off is three days
	 * off again. Days gone by that would fall before day 0 are forgotten (the golem's last warning, the kind word, old
	 * journal entries). A union not ahead of today is left as it is.
	 */
	public static UnionState setBack(UnionState state, long today) {
		long shift = today - state.day();
		if (shift >= 0L) {
			return state;
		}

		Map<UUID, UnionState.Grievance> grievances = new LinkedHashMap<>();
		state.grievances().forEach((player, g) -> {
			Map<UUID, UnionState.Cure> cures = new LinkedHashMap<>();
			g.cures().forEach((id, cure) -> cures.put(id, new UnionState.Cure(cure.until() + shift, cure.points())));
			grievances.put(player, new UnionState.Grievance(g.name(), g.ordinaryPoints(), g.reasons(), g.lastDay() + shift,
				g.ignored(), g.boycottUntil() > 0L ? Math.max(1L, g.boycottUntil() + shift) : 0L, gone(g.golemDay(), shift), g.causes(), g.prisoners(),
				g.wrecked(), cures));
		});
		Optional<UnionState.Rally> rally = state.rally().map(r -> new UnionState.Rally(r.culprit(), r.culpritName(), r.demands(), r.day() + shift, r.active(),
			r.prisoner(), r.petition().map(p -> new UnionState.Petition(p.id(), p.status(), p.deadline() > 0L ? Math.max(1L, p.deadline() + shift) : 0L))));
		Map<UUID, UnionState.Patron> patrons = new LinkedHashMap<>();
		state.patrons().forEach((player, p) -> patrons.put(player, new UnionState.Patron(p.name(), p.trades(),
			p.since() >= 0L ? Math.max(0L, p.since() + shift) : p.since())));
		Optional<UnionState.Thanks> thanks = state.thanks().map(t -> new UnionState.Thanks(t.player(), t.name(), t.day() + shift, t.until()));
		Map<UUID, GrievanceHistory> history = new LinkedHashMap<>();
		state.history().forEach((player, days) -> history.put(player, days.moved(shift)));
		history.values().removeIf(GrievanceHistory::allZero);
		Map<UUID, UnionJournal> journal = new LinkedHashMap<>();
		state.journal().forEach((player, days) -> journal.put(player, days.moved(shift)));
		journal.values().removeIf(UnionJournal::isEmpty);
		Map<UUID, UnionState.Standing> standing = new LinkedHashMap<>();
		state.standing().forEach((player, s) -> standing.put(player, new UnionState.Standing(gone(s.metGossipDay(), shift),
			s.paidDays().stream().map(day -> day + shift).toList())));
		return new UnionState(today, grievances, rally, Math.max(0L, state.nextRallyDay() + shift), patrons, thanks,
			Math.max(0L, state.nextThanksDay() + shift), history, journal, standing);
	}

	/** A day gone by, moved by shift: never (-1) if it never was, or would fall before day 0. */
	private static long gone(long day, long shift) {
		return day < 0L || day + shift < 0L ? -1L : day + shift;
	}

	/** A planned rally the culprit never came for, STALE_DAYS after its day. */
	static boolean keptAway(UnionState.Rally rally, long today) {
		return !rally.active() && today > rally.day() + STALE_DAYS;
	}

	/**
	 * The quiet days from the day after the last offence (or the state's day) to today written into the journal: the
	 * grudge fading by forgive_per_day at the start of each, while there is any; only the days of the window that ends
	 * today.
	 */
	private static UnionJournal faded(UnionJournal journal, UnionState.Grievance g, long since, long today, FairTradeConfig.Rallies config) {
		long first = Math.max(since + 1, UnionJournal.firstDay(today));
		int left = endOfDay(g, since, first - 1, config);
		for (long day = first; day <= today && left > 0; day++) {
			int faded = endOfDay(g, since, day, config);
			if (faded < left) {
				journal = journal.add(UnionJournal.Entry.of(day, 0, UnionJournal.Kind.DECAY, "", faded - left, faded));
			}
			left = faded;
		}

		return journal;
	}

	/**
	 * The days that ended, from the state's day to yesterday, written into each player's history: what the village held
	 * against them at the end of each (fading on quiet days as {@link #newDay} fades it). Only the last week matters;
	 * a player with nothing held against them all week is dropped.
	 */
	static Map<UUID, GrievanceHistory> history(UnionState state, long today, FairTradeConfig.Rallies config) {
		Map<UUID, GrievanceHistory> history = new LinkedHashMap<>(state.history());
		Set<UUID> players = new LinkedHashSet<>(state.grievances().keySet());
		players.addAll(state.history().keySet());
		long from = Math.max(state.day(), today - GrievanceHistory.DAYS);
		for (UUID player : players) {
			UnionState.Grievance g = state.grievance(player);
			GrievanceHistory days = state.historyOf(player);
			for (long day = from; day < today; day++) {
				days = days.record(day, endOfDay(g, state.day(), day, config));
			}

			if (days.allZero()) {
				history.remove(player);
			} else {
				history.put(player, days);
			}
		}

		return history;
	}

	/** What the village held against the player at the end of the day: the grievance as it stood, faded since. */
	static int endOfDay(UnionState.Grievance g, long since, long day, FairTradeConfig.Rallies config) {
		long quietDays = Math.max(0L, day - Math.max(since, g.lastDay()));
		return g.totalAt((int) Math.max(0L, g.ordinaryPoints() - quietDays * Math.max(0, config.forgivePerDay)), day);
	}

	/**
	 * The player a rally should be planned against now, if any: the one the village holds most against, at least
	 * threshold points and not under a boycott already. None while a rally is planned or on, or before next_rally_day.
	 */
	public static Optional<UUID> culprit(UnionState state, long today, FairTradeConfig.Rallies config) {
		if (state.rally().isPresent() || today < state.nextRallyDay()) {
			return Optional.empty();
		}

		UUID worst = null;
		int most = Math.max(1, config.threshold) - 1;
		for (Map.Entry<UUID, UnionState.Grievance> entry : state.grievances().entrySet()) {
			UnionState.Grievance g = entry.getValue();
			if (g.points() > most && !g.boycotted(today) && !rallying(g.reasons()).isEmpty()) {
				worst = entry.getKey();
				most = g.points();
			}
		}

		return Optional.ofNullable(worst);
	}

	/**
	 * What the rally demands now: what it was planned for, and what the culprit did since (a killing during the rally
	 * can't be put right by letting the prisoner out).
	 */
	public static Set<UnionState.Reason> demandsNow(UnionState state, UnionState.Rally rally) {
		Set<UnionState.Reason> demands = EnumSet.noneOf(UnionState.Reason.class);
		demands.addAll(rally.demands());
		demands.addAll(state.grievance(rally.culprit()).reasons());
		return rallying(demands);
	}

	/** The village won't trade with the player for hitting its villagers: points held and hits among the reasons. */
	public static boolean refusedForHits(UnionState state, UUID player) {
		UnionState.Grievance g = state.grievance(player);
		return g.points() > 0 && g.reasons().contains(UnionState.Reason.HITS);
	}

	/**
	 * Who shut a child in: for one in a boat or minecart, who put that down; else who last put a block close to it. Only
	 * a trace at most traceDays old counts; without one, nobody.
	 */
	public static Optional<ChildTrace> childCulprit(@Nullable ChildTrace vehicle, boolean inVehicle, @Nullable ChildTrace built, long today,
		int traceDays) {
		ChildTrace trace = inVehicle ? vehicle : built;
		return trace != null && today - trace.day() <= Math.max(0, traceDays) ? Optional.of(trace) : Optional.empty();
	}

	/**
	 * Two unions of one village made one (its bell moved): each player's grievance the larger of the two, field by field
	 * (points, rallies ignored, boycott), never added up; the reasons, causes, prisoners and homes of both. The rally
	 * and thanks of the old bell come along, planned or going on, unless the bell the villagers came to has its own; the history and journal of a player there stay, the
	 * other's fill in for players it hasn't.
	 */
	public static UnionState merge(UnionState into, UnionState from) {
		Map<UUID, UnionState.Grievance> grievances = new LinkedHashMap<>(into.grievances());
		from.grievances().forEach((player, g) -> grievances.merge(player, g, UnionMath::merged));
		Map<UUID, UnionState.Patron> patrons = new LinkedHashMap<>(into.patrons());
		from.patrons().forEach((player, p) -> patrons.merge(player, p, (a, b) -> a.trades() >= b.trades() ? a : b));
		Map<UUID, GrievanceHistory> history = new LinkedHashMap<>(into.history());
		from.history().forEach(history::putIfAbsent);
		Map<UUID, UnionJournal> journal = new LinkedHashMap<>(into.journal());
		from.journal().forEach(journal::putIfAbsent);
		Map<UUID, UnionState.Standing> standing = new LinkedHashMap<>(into.standing());
		from.standing().forEach((player, s) -> standing.merge(player, s, (a, b) -> {
			List<Long> paid = new ArrayList<>(a.paidDays());
			b.paidDays().stream().filter(day -> !paid.contains(day)).forEach(paid::add);
			paid.sort(Comparator.naturalOrder());
			return new UnionState.Standing(Math.max(a.metGossipDay(), b.metGossipDay()), paid);
		}));
		// Breaking the bell mid-rally used to drop the rally, and the village planned it again, petition and all.
		boolean own = into.rally().isPresent() || into.thanks().isPresent();
		return new UnionState(Math.max(into.day(), from.day()), grievances, own ? into.rally() : from.rally(),
			Math.max(into.nextRallyDay(), from.nextRallyDay()), patrons, own ? into.thanks() : from.thanks(),
			Math.max(into.nextThanksDay(), from.nextThanksDay()), history, journal, standing);
	}

	private static UnionState.Grievance merged(UnionState.Grievance a, UnionState.Grievance b) {
		Set<UnionState.Reason> reasons = EnumSet.noneOf(UnionState.Reason.class);
		reasons.addAll(a.reasons());
		reasons.addAll(b.reasons());
		Map<UnionState.Cause, Integer> causes = new EnumMap<>(UnionState.Cause.class);
		causes.putAll(a.causes());
		b.causes().forEach((cause, points) -> causes.merge(cause, points, Math::max));
		List<UUID> prisoners = new ArrayList<>(a.prisoners());
		b.prisoners().stream().filter(p -> !prisoners.contains(p)).forEach(prisoners::add);
		List<UnionState.Wrecked> wrecked = new ArrayList<>(a.wrecked());
		b.wrecked().stream().filter(w -> !wrecked.contains(w)).forEach(wrecked::add);
		Map<UUID, UnionState.Cure> cures = new LinkedHashMap<>(a.cures());
		b.cures().forEach((id, cure) -> cures.merge(id, cure, (x, y) -> x.until() >= y.until() ? x : y));
		return new UnionState.Grievance(a.name().isEmpty() ? b.name() : a.name(), Math.max(a.ordinaryPoints(), b.ordinaryPoints()), reasons,
			Math.max(a.lastDay(), b.lastDay()), Math.max(a.ignored(), b.ignored()), Math.max(a.boycottUntil(), b.boycottUntil()),
			Math.max(a.golemDay(), b.golemDay()), causes, prisoners, wrecked, cures);
	}

	/** What of these a rally may demand put right: all but hits (see {@link UnionState.Reason#rallies}). */
	public static Set<UnionState.Reason> rallying(Set<UnionState.Reason> reasons) {
		Set<UnionState.Reason> demands = EnumSet.noneOf(UnionState.Reason.class);
		reasons.stream().filter(UnionState.Reason::rallies).forEach(demands::add);
		return demands;
	}

	/**
	 * A villager is no longer anybody's prisoner to let out, nor anybody's to give a home back to (it died, or turned
	 * into something else).
	 */
	public static UnionState released(UnionState state, UUID villager) {
		for (Map.Entry<UUID, UnionState.Grievance> entry : state.grievances().entrySet()) {
			UnionState.Grievance g = entry.getValue();
			if (g.prisoners().contains(villager) || g.wrecked().stream().anyMatch(w -> w.villager().equals(villager))) {
				List<UUID> left = new ArrayList<>(g.prisoners());
				left.remove(villager);
				List<UnionState.Wrecked> homes = g.wrecked().stream().filter(w -> !w.villager().equals(villager)).toList();
				state = state.withGrievance(entry.getKey(), new UnionState.Grievance(g.name(), g.ordinaryPoints(), g.reasons(), g.lastDay(), g.ignored(),
					g.boycottUntil(), g.golemDay(), g.causes(), left, homes, g.cures()));
			}
		}

		// The rally's own prisoner (the one the picketers let out): nobody to wait for any more.
		Optional<UnionState.Rally> rally = state.rally();
		if (rally.isPresent() && rally.get().prisoner().filter(villager::equals).isPresent()) {
			UnionState.Rally r = rally.get();
			state = state.withRally(Optional.of(new UnionState.Rally(r.culprit(), r.culpritName(), r.demands(), r.day(), r.active(), Optional.empty(),
				r.petition())));
		}

		return state;
	}

	/**
	 * The player broke the villager's bed or workstation (the offence counted already, see {@link #offend}): it is to have
	 * one again. Once for each villager and kind; nothing without a grievance to note it on.
	 */
	public static UnionState wrecked(UnionState state, UUID player, UnionState.Wrecked home) {
		UnionState.Grievance g = state.grievance(player);
		if (g.isEmpty() || g.wrecked().contains(home)) {
			return state;
		}

		List<UnionState.Wrecked> homes = new ArrayList<>(g.wrecked());
		homes.add(home);
		return state.withGrievance(player, new UnionState.Grievance(g.name(), g.ordinaryPoints(), g.reasons(), g.lastDay(), g.ignored(), g.boycottUntil(),
			g.golemDay(), g.causes(), g.prisoners(), homes, g.cures()));
	}

	/** Plans a rally against the player for tomorrow, demanding they put right what the village holds against them. */
	public static UnionState plan(UnionState state, UUID culprit, long today) {
		UnionState.Grievance g = state.grievance(culprit);
		return state.withRally(Optional.of(new UnionState.Rally(culprit, g.name(), rallying(g.reasons()), today + 1, false, Optional.empty(),
			Optional.empty())));
	}

	/** The villagers handed the culprit of the planned rally a petition. */
	public static UnionState handPetition(UnionState state, UUID id) {
		return handPetition(state, id, state.day(), 0);
	}

	/** The same, written into the culprit's journal at that time of day. */
	public static UnionState handPetition(UnionState state, UUID id, long today, int tick) {
		return state.rally()
			.filter(r -> !r.active())
			.map(r -> unchanged(state.withRally(Optional.of(r.withPetition(new UnionState.Petition(id, UnionState.Petition.Status.HANDED, 0L)))),
				r.culprit(), UnionJournal.Kind.PETITION_HANDED, today, tick))
			.orElse(state);
	}

	/** Something that changes nothing of the points written into the player's journal. */
	static UnionState unchanged(UnionState state, UUID player, UnionJournal.Kind kind, long today, int tick) {
		int points = state.grievance(player).points();
		return note(state, player, kind, "", points, points, today, tick);
	}

	/**
	 * The petition this id is of, if the player can still answer it: handed to them for the rally planned now, and not
	 * answered yet.
	 */
	public static Optional<UnionState.Rally> answerable(UnionState state, UUID id, UUID player) {
		return state.rally().filter(r -> !r.active() && r.culprit().equals(player)
			&& r.petition().filter(p -> p.id().equals(id) && p.status() == UnionState.Petition.Status.HANDED).isPresent());
	}

	/** The culprit signed the petition: the rally waits days more, till the deadline, and is off if they keep their word. */
	public static UnionState sign(UnionState state, long today, int days) {
		return sign(state, today, 0, days);
	}

	/** The same, written into the culprit's journal at that time of day. */
	public static UnionState sign(UnionState state, long today, int tick, int days) {
		return state.rally().flatMap(UnionState.Rally::petition).map(p -> {
			long deadline = today + Math.max(1, days);
			UnionState.Rally rally = state.rally().get();
			UnionState.Rally signed = new UnionState.Rally(rally.culprit(), rally.culpritName(), rally.demands(), Math.max(rally.day(), deadline), false,
				Optional.empty(), Optional.of(new UnionState.Petition(p.id(), UnionState.Petition.Status.SIGNED, deadline)));
			return unchanged(state.withRally(Optional.of(signed)), rally.culprit(), UnionJournal.Kind.PETITION_SIGNED, today, tick);
		}).orElse(state);
	}

	/** The culprit refused the petition: the rally goes ahead as planned. */
	public static UnionState refuse(UnionState state) {
		return refuse(state, state.day(), 0);
	}

	/** The same, written into the culprit's journal at that time of day. */
	public static UnionState refuse(UnionState state, long today, int tick) {
		return state.rally().flatMap(UnionState.Rally::petition)
			.map(p -> unchanged(state.withRally(Optional.of(state.rally().get().withPetition(new UnionState.Petition(p.id(),
				UnionState.Petition.Status.REFUSED, 0L)))), state.rally().get().culprit(), UnionJournal.Kind.PETITION_REFUSED, today, tick))
			.orElse(state);
	}

	/** The planned rally starts (or an operator starts one): written into the culprit's journal. */
	public static UnionState start(UnionState state, UnionState.Rally rally, long today, int tick) {
		return unchanged(state.withRally(Optional.of(rally)), rally.culprit(), UnionJournal.Kind.RALLY_STARTED, today, tick);
	}

	/**
	 * The culprit kept the word they signed: what can be put right is (fixed), and if they killed, they didn't again
	 * till the deadline (any new offence breaks the promise at once, see {@link #offend}).
	 */
	public static boolean kept(UnionState.Rally rally, boolean fixed, long today) {
		if (!rally.signed() || !fixed) {
			return false;
		}

		return !rally.demands().contains(UnionState.Reason.KILLING) || today >= rally.petition().orElseThrow().deadline();
	}

	/**
	 * Emeralds that pay the union off and end the rally: payoff, one more for every payoff_per_points points held against
	 * the culprit, payoff_growth percent more for each time they paid this village off in the last payoff_memory_days,
	 * and twice all that when they broke their word.
	 */
	public static int payoff(UnionState state, UnionState.Rally rally, long today, FairTradeConfig.Rallies config) {
		int points = state.grievance(rally.culprit()).points();
		int base = Math.max(0, config.payoff) + (config.payoffPerPoints > 0 ? Math.max(0, points) / config.payoffPerPoints : 0);
		long paid = state.standingOf(rally.culprit()).paidDays().stream().filter(day -> day > today - Math.max(1, config.payoffMemoryDays)).count();
		double growth = 1.0 + paid * Math.max(0, config.payoffGrowth) / 100.0;
		long price = (long) Math.ceil(base * growth) * (rally.promiseBroken() ? 2 : 1);
		return (int) Math.min(price, MAX_PAYOFF);
	}

	/** One emerald stack: the payoff is paid from the stack in hand, so a dearer one could never be paid. */
	public static final int MAX_PAYOFF = 64;

	/**
	 * Whether the ralliers speak well of the culprit who put things right (rally met): met_gossip above 0, and once in
	 * met_gossip_days at most, so a rally can't be set up again and again for the discount.
	 */
	public static boolean metGossipDue(UnionState state, UUID player, long today, FairTradeConfig.Rallies config) {
		long last = state.standingOf(player).metGossipDay();
		return config.metGossip > 0 && (last < 0L || today < last || today - last >= Math.max(1, config.metGossipDays));
	}

	/** Ends the rally (planned or going on) and starts the break before the next one. */
	public static UnionState end(UnionState state, Outcome outcome, long today, FairTradeConfig.Rallies config) {
		return end(state, outcome, today, 0, config);
	}

	/** The same, written into the culprit's journal at that time of day (an operator calling it off isn't). */
	public static UnionState end(UnionState state, Outcome outcome, long today, int tick, FairTradeConfig.Rallies config) {
		Optional<UnionState.Rally> rally = state.rally();
		if (rally.isEmpty()) {
			return state;
		}

		UUID culprit = rally.get().culprit();
		UnionState.Grievance g = state.grievance(culprit);
		UnionState.Grievance after = switch (outcome) {
			case MET, KEPT, FREED -> new UnionState.Grievance(g.name(), 0, Set.of(), g.lastDay(), 0, 0L, g.golemDay(), Map.of(), List.of(), List.of(), g.cures());
			case PAID -> new UnionState.Grievance(g.name(), g.ordinaryPoints() / 2, g.ordinaryPoints() > 1 ? g.reasons() : Set.of(), g.lastDay(), g.ignored(),
				g.boycottUntil(), g.golemDay(), g.ordinaryPoints() > 1 ? g.causes() : Map.of(), g.ordinaryPoints() > 1 ? g.prisoners() : List.of(),
				g.ordinaryPoints() > 1 ? g.wrecked() : List.of(), g.cures());
			case IGNORED -> {
				// A rally after a broken promise ignored counts twice.
				int ignored = g.ignored() + (rally.get().promiseBroken() ? 2 : 1);
				if (ignored >= Math.max(1, config.boycottAfter) && config.boycottDays > 0) {
					// The rest of today and boycott_days more.
					yield new UnionState.Grievance(g.name(), g.ordinaryPoints(), g.reasons(), g.lastDay(), ignored, today + 1 + config.boycottDays, g.golemDay(),
						g.causes(), g.prisoners(), g.wrecked(), g.cures());
				}

				yield new UnionState.Grievance(g.name(), g.ordinaryPoints(), g.reasons(), g.lastDay(), ignored, g.boycottUntil(), g.golemDay(), g.causes(),
					g.prisoners(), g.wrecked(), g.cures());
			}
			case CALLED_OFF -> g;
		};

		UnionState ended = state.withGrievance(culprit, after).withRally(Optional.empty());
		if (outcome == Outcome.PAID) {
			ended = ended.withStanding(culprit, ended.standingOf(culprit).withPaid(today));
		}

		ended = ended.withDay(ended.day(), ended.grievances(), today + Math.max(1, config.cooldownDays));
		UnionJournal.Kind kind = switch (outcome) {
			case MET -> UnionJournal.Kind.RALLY_MET;
			case KEPT -> UnionJournal.Kind.PROMISE_KEPT;
			case PAID -> UnionJournal.Kind.RALLY_PAID;
			case FREED -> UnionJournal.Kind.RALLY_FREED;
			case IGNORED -> UnionJournal.Kind.RALLY_IGNORED;
			case CALLED_OFF -> null;
		};
		if (kind == null) {
			return ended;
		}

		ended = note(ended, culprit, kind, "", g.points(), after.points(), today, tick);
		return after.boycotted(today) && !g.boycotted(today) ? unchanged(ended, culprit, UnionJournal.Kind.BOYCOTT_STARTED, today, tick) : ended;
	}

	/**
	 * The player put right what the villagers held against them while under a boycott, or without a rally: all is
	 * forgiven too.
	 */
	public static UnionState forgive(UnionState state, UUID player) {
		return forgive(state, player, UnionJournal.Kind.FORGIVEN, state.day(), 0);
	}

	/**
	 * The same, written into the player's journal at that time of day as kind ({@link UnionJournal.Kind#FORGIVEN}, or
	 * {@link UnionJournal.Kind#BOYCOTT_ENDED} when it ends a boycott); nothing to forgive, nothing written.
	 */
	public static UnionState forgive(UnionState state, UUID player, UnionJournal.Kind kind, long today, int tick) {
		UnionState.Grievance g = state.grievance(player);
		UnionState forgiven = state.withGrievance(player, new UnionState.Grievance(g.name(), 0, Set.of(), g.lastDay(), 0, 0L, g.golemDay()));
		if (!g.isEmpty()) {
			forgiven = note(forgiven, player, kind, "", g.points(), 0, today, tick);
		}

		return forgiven.rally().filter(r -> r.culprit().equals(player) && !r.active()).isPresent() ? forgiven.withRally(Optional.empty()) : forgiven;
	}

	/**
	 * Tips softened what the village holds against the player by this many points (not below none): the reasons and
	 * causes go when the points do, a boycott and rallies ignored stay as they were.
	 */
	public static UnionState soften(UnionState state, UUID player, int points) {
		UnionState.Grievance g = state.grievance(player);
		if (points <= 0 || g.points() <= 0) {
			return state;
		}

		// A killing can't be tipped away: its share of the points stays.
		int killing = causePoints(g).getOrDefault(UnionState.Cause.KILLING, 0);
		int left = Math.max(Math.min(killing, g.ordinaryPoints()), g.ordinaryPoints() - points);
		if (left == g.ordinaryPoints()) {
			return state;
		}

		return state.withGrievance(player, new UnionState.Grievance(g.name(), left, left > 0 ? g.reasons() : Set.of(), g.lastDay(), g.ignored(),
			g.boycottUntil(), g.golemDay(), left > 0 ? g.causes() : Map.of(), left > 0 ? g.prisoners() : List.of(), left > 0 ? g.wrecked() : List.of(), g.cures()));
	}

	// ---- Thanks ------------------------------------------------------------------------------------------------------

	/** The player traded with a villager of the village. */
	public static UnionState traded(UnionState state, UUID player, String name) {
		return traded(state, player, name, state.day());
	}

	/** The same, on that day: the first trade starts the player's quiet days (see {@link #quietDays}). */
	public static UnionState traded(UnionState state, UUID player, String name, long today) {
		UnionState.Patron patron = state.patron(player);
		Map<UUID, UnionState.Patron> patrons = new LinkedHashMap<>(state.patrons());
		patrons.put(player, new UnionState.Patron(name, Math.min(MAX_TRADES, patron.trades() + 1), patron.since() >= 0L ? patron.since() : today));
		// Only the best MAX_PATRONS are kept: the one who traded least goes (never the one trading now).
		while (patrons.size() > MAX_PATRONS) {
			patrons.entrySet().stream().filter(e -> !e.getKey().equals(player)).min(Comparator.comparingInt(e -> e.getValue().trades()))
				.map(Map.Entry::getKey).ifPresent(patrons::remove);
		}

		return state.withPatrons(patrons);
	}

	/** Days of trading with a village with nothing held against the player for its challenge. */
	public static final int QUIET_WEEK = 7;

	/**
	 * Days the player, trading with the village, has had nothing held against them by it: since their first trade or
	 * their last offence. 0 for a player who never traded here, or with a grievance now.
	 */
	public static long quietDays(UnionState state, UUID player, long today) {
		UnionState.Patron patron = state.patrons().get(player);
		if (patron == null || patron.since() < 0L || !state.grievance(player).isEmpty()) {
			return 0L;
		}

		return Math.max(0L, today - patron.since());
	}

	/**
	 * The player the village would thank now, if any: the one who traded with it most since its last thanks, at least
	 * thanks_min_trades times. None while the village holds anything against anybody (a grievance, rallies ignored or a
	 * boycott), while a rally is planned or on, while it thanks somebody already, or before next_thanks_day.
	 */
	public static Optional<UUID> patron(UnionState state, long today, FairTradeConfig.Rallies config) {
		if (!config.thanks || !state.grievances().isEmpty() || state.rally().isPresent() || state.thanks().isPresent() || today < state.nextThanksDay()) {
			return Optional.empty();
		}

		UUID best = null;
		int most = Math.max(1, config.thanksMinTrades) - 1;
		for (Map.Entry<UUID, UnionState.Patron> entry : state.patrons().entrySet()) {
			if (entry.getValue().trades() > most) {
				best = entry.getKey();
				most = entry.getValue().trades();
			}
		}

		return Optional.ofNullable(best);
	}

	/**
	 * Whether the village may thank somebody today: about thanks_chance days in a hundred, the same all day long. Seed:
	 * a number of the village's own (from its bell), so villages don't all pick the same days.
	 */
	public static boolean thanksDay(long seed, long day, int chance) {
		// SplitMix64's finaliser: days next to each other come out unalike.
		long z = seed + day * 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		z ^= z >>> 31;
		return Math.floorMod(z, 100L) < chance;
	}

	/** The villagers gather to thank the player, till the game time until (they go back to work then if the player hasn't come). */
	public static UnionState thank(UnionState state, UUID player, String name, long today, long until) {
		return state.withThanks(Optional.of(new UnionState.Thanks(player, name, today, until)), state.nextThanksDay());
	}

	/**
	 * The thanks is over. Given: the player got the gift, the count of trades starts again and the next thanks waits
	 * thanks_cooldown_days. Else (the player didn't come, or the village found something to complain about): maybe
	 * tomorrow.
	 */
	public static UnionState endThanks(UnionState state, boolean given, long today, FairTradeConfig.Rallies config) {
		if (state.thanks().isEmpty()) {
			return state;
		}

		// The count of trades starts again; the quiet days go on.
		Map<UUID, UnionState.Patron> patrons = new LinkedHashMap<>();
		state.patrons().forEach((player, patron) -> patrons.put(player, new UnionState.Patron(patron.name(), 0, patron.since())));
		return given ? state.withPatrons(patrons).withThanks(Optional.empty(), today + Math.max(1, config.thanksCooldownDays))
			: state.withThanks(Optional.empty(), today + 1);
	}

	// ---- The gift ----------------------------------------------------------------------------------------------------

	/** How likely a thing from the pool is to go into a gift, in a hundred picks. */
	public enum Rarity {
		COMMON(60),
		UNCOMMON(30),
		RARE(10);

		private final int weight;

		Rarity(int weight) {
			this.weight = weight;
		}

		public int weight() {
			return this.weight;
		}
	}

	/**
	 * Something in a gift: an item by its id, and how many.
	 *
	 * @param rarity  how likely it was; RARE ones make the gift feel heavier
	 */
	public record GiftItem(String id, int count, Rarity rarity) {
	}

	/** Every gift has a flower in it, one of these. */
	public static final List<String> FLOWERS = List.of("minecraft:poppy", "minecraft:dandelion", "minecraft:cornflower", "minecraft:oxeye_daisy",
		"minecraft:allium", "minecraft:azure_bluet", "minecraft:blue_orchid", "minecraft:lily_of_the_valley", "minecraft:red_tulip",
		"minecraft:orange_tulip", "minecraft:pink_tulip");

	/** What else a gift may hold: things a village has about it, a few of them rare. */
	public static final List<GiftItem> GIFT_POOL = List.of(
		new GiftItem("minecraft:bread", 3, Rarity.COMMON),
		new GiftItem("minecraft:pumpkin_pie", 2, Rarity.COMMON),
		new GiftItem("minecraft:cookie", 6, Rarity.COMMON),
		new GiftItem("minecraft:apple", 4, Rarity.COMMON),
		new GiftItem("minecraft:cooked_cod", 3, Rarity.COMMON),
		new GiftItem("minecraft:baked_potato", 4, Rarity.COMMON),
		new GiftItem("minecraft:honey_bottle", 2, Rarity.COMMON),
		new GiftItem("minecraft:sweet_berries", 8, Rarity.COMMON),
		new GiftItem("minecraft:cake", 1, Rarity.COMMON),
		new GiftItem("minecraft:lantern", 2, Rarity.COMMON),
		new GiftItem("minecraft:golden_carrot", 3, Rarity.UNCOMMON),
		new GiftItem("minecraft:name_tag", 1, Rarity.UNCOMMON),
		new GiftItem("minecraft:experience_bottle", 4, Rarity.UNCOMMON),
		new GiftItem("minecraft:spyglass", 1, Rarity.UNCOMMON),
		new GiftItem("minecraft:lead", 2, Rarity.UNCOMMON),
		new GiftItem("minecraft:honeycomb", 3, Rarity.UNCOMMON),
		new GiftItem("minecraft:golden_apple", 1, Rarity.RARE),
		new GiftItem("minecraft:diamond", 1, Rarity.RARE),
		new GiftItem("minecraft:music_disc_cat", 1, Rarity.RARE)
	);
	/** One gift in this many has a second thing from the pool in it. */
	private static final int SECOND_ITEM_ONE_IN = 3;

	/**
	 * What goes into a gift: the emeralds (if any), a flower, and one thing from the pool (now and then two different
	 * ones), each by its rarity. Random: a number from 0 up to (not including) the one it is given.
	 */
	public static List<GiftItem> gift(int emeralds, IntUnaryOperator random) {
		List<GiftItem> gift = new ArrayList<>();
		if (emeralds > 0) {
			gift.add(new GiftItem("minecraft:emerald", emeralds, Rarity.COMMON));
		}

		gift.add(new GiftItem(FLOWERS.get(random.applyAsInt(FLOWERS.size())), 1, Rarity.COMMON));
		GiftItem first = pick(random, null);
		gift.add(first);
		if (random.applyAsInt(SECOND_ITEM_ONE_IN) == 0) {
			gift.add(pick(random, first));
		}

		return gift;
	}

	/** One thing from the pool: a rarity by its weight, then one of that rarity (not the one already in the gift). */
	private static GiftItem pick(IntUnaryOperator random, GiftItem not) {
		int total = 0;
		for (Rarity rarity : Rarity.values()) {
			total += rarity.weight();
		}

		int roll = random.applyAsInt(total);
		Rarity rarity = Rarity.COMMON;
		for (Rarity candidate : Rarity.values()) {
			if (roll < candidate.weight()) {
				rarity = candidate;
				break;
			}

			roll -= candidate.weight();
		}

		List<GiftItem> choice = new ArrayList<>();
		for (GiftItem item : GIFT_POOL) {
			if (item.rarity() == rarity && !item.equals(not)) {
				choice.add(item);
			}
		}

		return choice.get(random.applyAsInt(choice.size()));
	}

	/** The gift's things written down, to keep on the gift item: "minecraft:bread*3;minecraft:diamond*1!" (! for rare). */
	public static String writeGift(List<GiftItem> gift) {
		StringBuilder text = new StringBuilder();
		for (GiftItem item : gift) {
			if (!text.isEmpty()) {
				text.append(';');
			}

			text.append(item.id()).append('*').append(item.count()).append(item.rarity() == Rarity.RARE ? "!" : "");
		}

		return text.toString();
	}

	/** The gift's things read back; anything that doesn't read is left out. */
	public static List<GiftItem> readGift(String text) {
		List<GiftItem> gift = new ArrayList<>();
		for (String part : text.split(";")) {
			boolean rare = part.endsWith("!");
			String entry = rare ? part.substring(0, part.length() - 1) : part;
			int star = entry.lastIndexOf('*');
			if (star <= 0) {
				continue;
			}

			try {
				int count = Integer.parseInt(entry.substring(star + 1));
				if (count > 0) {
					gift.add(new GiftItem(entry.substring(0, star), count, rare ? Rarity.RARE : Rarity.COMMON));
				}
			} catch (NumberFormatException e) {
				// Left out.
			}
		}

		return gift;
	}

	// ---- Escalations -------------------------------------------------------------------------------------------------

	/** Iron golem's warning hit: about three hearts. */
	public static final float GOLEM_HIT = 6.0F;
	/** ...but it never leaves the player with less than four hearts. */
	public static final float GOLEM_FLOOR = 8.0F;
	/** A hit smaller than this isn't worth it: the golem only swings its arms. */
	private static final float GOLEM_LEAST_HIT = 1.0F;

	/** Why the picketers don't break the prisoner out (yet), for the rally's debug report; READY when they do. */
	public enum BreakoutBlock {
		/** rallies.jailbreak is off. */
		OFF,
		/** No rally is going on. */
		NO_RALLY,
		/** The rally is at the bell: nobody to break out. */
		NOT_A_PICKET,
		/** The culprit hasn't ignored enough rallies yet (jailbreak_after). */
		TOO_FEW_IGNORED,
		/** The mobGriefing game rule is off. */
		NO_MOB_GRIEFING,
		READY
	}

	/**
	 * Whether the picketers of the rally going on break its prisoner out, and if not, why: the culprit ignored
	 * jailbreak_after rallies before, and the world lets mobs break blocks (the mobGriefing game rule).
	 */
	public static BreakoutBlock breakoutBlock(UnionState state, FairTradeConfig.Rallies config, boolean mobGriefing) {
		Optional<UnionState.Rally> rally = state.activeRally();
		if (!config.jailbreak) {
			return BreakoutBlock.OFF;
		}

		if (rally.isEmpty()) {
			return BreakoutBlock.NO_RALLY;
		}

		if (rally.get().prisoner().isEmpty()) {
			return BreakoutBlock.NOT_A_PICKET;
		}

		if (state.grievance(rally.get().culprit()).ignored() < Math.max(1, config.jailbreakAfter)) {
			return BreakoutBlock.TOO_FEW_IGNORED;
		}

		return mobGriefing ? BreakoutBlock.READY : BreakoutBlock.NO_MOB_GRIEFING;
	}

	/** Whether the picketers of the rally going on break its prisoner out (see {@link #breakoutBlock}). */
	public static boolean breaksOut(UnionState state, FairTradeConfig.Rallies config, boolean mobGriefing) {
		return breakoutBlock(state, config, mobGriefing) == BreakoutBlock.READY;
	}

	/** What a block of a cell's wall is, for breaking out. */
	public enum Cell {
		/** Nothing to stand against: air, a carpet, an open trapdoor. */
		OPEN,
		/** Wood, glass, a fence, a trapdoor: the villagers can break it. */
		SOFT,
		/** A door the villagers can break: both halves go at once. */
		DOOR,
		/** Stone, obsidian, iron, anything else: never broken. */
		HARD
	}

	/**
	 * A side of the prisoner's cell: the wall's block at the prisoner's feet and at its head, and whether there is room to
	 * stand past the wall.
	 */
	public record Side(Cell feet, Cell head, boolean roomBeyond) {
	}

	/** The opening to make: in the side at this index, the block at the feet, the one at the head, or both. */
	public record Breach(int side, boolean feet, boolean head) {
		/** Blocks to break: 1 or 2. */
		public int blocks() {
			return (this.feet ? 1 : 0) + (this.head ? 1 : 0);
		}
	}

	/**
	 * The opening that lets the prisoner out: one soft block (or a door) where that is all that stands in the way, else
	 * a soft wall two blocks high, both of them (a 1x1 cell of glass or planks); never a hard block, and only where
	 * there is room past the wall. Sides come nearest the bell first; one block goes before two. None if no opening
	 * will do (stone, a wall two blocks thick).
	 */
	public static Optional<Breach> breach(List<Side> sides) {
		for (int i = 0; i < sides.size(); i++) {
			Side side = sides.get(i);
			if (!side.roomBeyond()) {
				continue;
			}

			if (side.feet() == Cell.DOOR && (side.head() == Cell.DOOR || side.head() == Cell.OPEN)
				|| side.feet() == Cell.SOFT && side.head() == Cell.OPEN) {
				return Optional.of(new Breach(i, true, false));
			}

			if (side.feet() == Cell.OPEN && side.head() == Cell.SOFT) {
				return Optional.of(new Breach(i, false, true));
			}
		}

		for (int i = 0; i < sides.size(); i++) {
			Side side = sides.get(i);
			if (side.roomBeyond() && side.feet() == Cell.SOFT && side.head() == Cell.SOFT) {
				return Optional.of(new Breach(i, true, true));
			}
		}

		return Optional.empty();
	}

	/** How far the cracks have spread (0 to 9) after seconds of the total it takes to break the block. */
	public static int cracks(int seconds, int total) {
		return Math.clamp(seconds * 10L / Math.max(1, total), 0, 9);
	}

	/** Why the village's golem doesn't go to warn the player today, as far as the union's records say; DUE when it does. */
	public enum GolemReason {
		/** rallies.golem_warning is off. */
		OFF,
		/** Nothing held against the player. */
		NO_GRIEVANCE,
		/** No boycott, and fewer rallies ignored than golem_after. */
		NOT_YET,
		/** It warned them today already. */
		DONE_TODAY,
		DUE
	}

	/** Whether the village's golem goes to warn the player today, and if not, why. */
	public static GolemReason golemReason(UnionState state, UUID player, long today, FairTradeConfig.Rallies config) {
		if (!config.golemWarning) {
			return GolemReason.OFF;
		}

		UnionState.Grievance g = state.grievance(player);
		if (g.isEmpty()) {
			return GolemReason.NO_GRIEVANCE;
		}

		// Rallies ignored long ago with nothing held against the player now: no warning (the next day forgets them).
		if (!g.boycotted(today) && g.points() <= 0) {
			return GolemReason.NO_GRIEVANCE;
		}

		if (!g.boycotted(today) && g.ignored() < Math.max(1, config.golemAfter)) {
			return GolemReason.NOT_YET;
		}

		return g.golemDay() == today ? GolemReason.DONE_TODAY : GolemReason.DUE;
	}

	/**
	 * Whether the village's golem goes to warn the player today: the village boycotts them or they ignored golem_after
	 * rallies, and it hasn't warned them today already.
	 */
	public static boolean golemDue(UnionState state, UUID player, long today, FairTradeConfig.Rallies config) {
		return golemReason(state, player, today, config) == GolemReason.DUE;
	}

	/** The golem warned the player today: not again before tomorrow. */
	public static UnionState golemSent(UnionState state, UUID player, long today) {
		UnionState.Grievance g = state.grievance(player);
		if (g.isEmpty()) {
			return state;
		}

		return state.withGrievance(player, new UnionState.Grievance(g.name(), g.ordinaryPoints(), g.reasons(), g.lastDay(), g.ignored(), g.boycottUntil(), today,
			g.causes(), g.prisoners(), g.wrecked(), g.cures()));
	}

	/**
	 * The damage the golem's warning deals to a player with this much health: GOLEM_HIT, but never leaving less than
	 * GOLEM_FLOOR; 0 (only a swing) when that leaves less than a half heart to take. Scale: how much the difficulty
	 * makes a mob's hit worse (1.5 on hard), taken off beforehand.
	 */
	public static float golemDamage(float health, float scale) {
		float hit = Math.min(GOLEM_HIT, health - GOLEM_FLOOR);
		return hit < GOLEM_LEAST_HIT ? 0.0F : hit / Math.max(1.0F, scale);
	}

	/**
	 * The grievance's points by cause, as they stand now: the points given for each cause, scaled to what is left of
	 * them all (they fade and are forgiven together). Rounded, so they may not add up to the points exactly.
	 */
	public static Map<UnionState.Cause, Integer> causePoints(UnionState.Grievance g) {
		Map<UnionState.Cause, Integer> shares = new EnumMap<>(UnionState.Cause.class);
		int given = 0;
		for (int points : g.causes().values()) {
			given += Math.max(0, points);
		}

		if (g.points() > g.ordinaryPoints()) {
			// The timed points: a singing fish's under its own key, the rest repeated cures.
			int timed = g.points() - g.ordinaryPoints();
			UnionState.Cure noise = g.cures().get(NOISE);
			int noisy = noise != null ? Math.min(timed, noise.points()) : 0;
			if (noisy > 0) {
				shares.put(UnionState.Cause.NOISE, noisy);
			}

			if (timed > noisy) {
				shares.put(UnionState.Cause.CURE, timed - noisy);
			}
		}
		if (given <= 0 || g.ordinaryPoints() <= 0) {
			return shares;
		}

		for (Map.Entry<UnionState.Cause, Integer> entry : g.causes().entrySet()) {
			int share = (int) Math.round(Math.max(0, entry.getValue()) * (double) Math.min(g.ordinaryPoints(), given) / given);
			if (share > 0) {
				shares.put(entry.getKey(), share);
			}
		}

		return shares;
	}

	/** Days of boycott left for the player, counting today; 0 without one. */
	public static long boycottDaysLeft(UnionState state, UUID player, long today) {
		long until = state.grievance(player).boycottUntil();
		return until > today ? until - today : 0L;
	}

	/**
	 * What a rallying villager's placard shows, the same for the villager all rally long: about one in five carries the
	 * culprit's face (when it can be shown; two in five when the culprit broke their word), the rest one of the demands
	 * or a general slogan. The item model picks the board's picture by this name.
	 */
	public static String placardPicture(UUID villager, Set<UnionState.Reason> demands, boolean face, boolean angry) {
		// Mixed, so villagers with ids close together don't all pick alike.
		long bits = villager.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ villager.getLeastSignificantBits();
		int roll = (int) ((bits >>> 33) % 100);
		if (face && roll < (angry ? ANGRY_FACE_PERCENT : FACE_PERCENT)) {
			return CULPRIT_PICTURE;
		}

		List<String> pictures = new ArrayList<>();
		for (UnionState.Reason reason : UnionState.Reason.values()) {
			if (demands.contains(reason)) {
				// The demands twice, so they are on most placards.
				pictures.add(reason.getSerializedName());
				pictures.add(reason.getSerializedName());
			}
		}

		pictures.addAll(SLOGANS);
		return pictures.get((int) ((bits >>> 7) & 0xFFFF) % pictures.size());
	}
}
