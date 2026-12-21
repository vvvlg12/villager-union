package com.vvvlg.fairtrade.union;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.util.StringRepresentable;

/**
 * A village's union, stored on its bell (and saved with it): what the villagers hold against each player, the rally
 * planned or going on, and when the next one may be; and on the good side, how much each player trades with the
 * village and the gathering that thanks the best of them.
 *
 * @param day            the in-game day the grievances were last brought up to
 * @param grievances     by player
 * @param rally          planned (tomorrow, or as soon as the player is around) or going on
 * @param nextRallyDay   no rally is planned before this day: the villagers take a break after one
 * @param patrons        trades with the village by player, since its last thanks
 * @param thanks         the villagers gathered at the bell to thank a player, if they are
 * @param nextThanksDay  no thanks before this day
 * @param history        by player: what the village held against them at the end of each of the last seven days
 * @param journal        by player: what happened between them and the village over the last two weeks
 * @param standing       by player: what the village keeps about them beyond a grievance (its kind word, payoffs)
 */
public record UnionState(long day, Map<UUID, Grievance> grievances, Optional<Rally> rally, long nextRallyDay, Map<UUID, Patron> patrons,
	Optional<Thanks> thanks, long nextThanksDay, Map<UUID, GrievanceHistory> history, Map<UUID, UnionJournal> journal,
	Map<UUID, Standing> standing) {
	public static final UnionState EMPTY = new UnionState(0L, Map.of(), Optional.empty(), 0L);

	/** Format 3 adds timed cure grievances. Versions 1 and 2 have only ordinary points. */
	private static final int FORMAT = 3;
	public static final Codec<UnionState> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.INT.optionalFieldOf("format", 1).forGetter(state -> FORMAT),
		Codec.LONG.fieldOf("day").forGetter(UnionState::day),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Grievance.CODEC).optionalFieldOf("grievances", Map.of()).forGetter(UnionState::grievances),
		Rally.CODEC.optionalFieldOf("rally").forGetter(UnionState::rally),
		Codec.LONG.optionalFieldOf("next_rally_day", 0L).forGetter(UnionState::nextRallyDay),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Patron.CODEC).optionalFieldOf("patrons", Map.of()).forGetter(UnionState::patrons),
		Thanks.CODEC.optionalFieldOf("thanks").forGetter(UnionState::thanks),
		Codec.LONG.optionalFieldOf("next_thanks_day", 0L).forGetter(UnionState::nextThanksDay),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, GrievanceHistory.CODEC).optionalFieldOf("history", Map.of()).forGetter(UnionState::history),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, UnionJournal.CODEC).optionalFieldOf("journal", Map.of()).forGetter(UnionState::journal),
		Codec.unboundedMap(UUIDUtil.STRING_CODEC, Standing.CODEC).optionalFieldOf("standing", Map.of()).forGetter(UnionState::standing)
	).apply(i, (format, day, grievances, rally, nextRallyDay, patrons, thanks, nextThanksDay, history, journal, standing) -> new UnionState(day,
		format < 2 ? hitsApart(grievances) : grievances, rally, nextRallyDay, patrons, thanks, nextThanksDay, history, journal, standing)));

	/**
	 * Format 1 (before 0.4.2) counted hits as a killing: a grievance whose killing points all came from hits is about
	 * hits (reason HITS); one with a real killing keeps KILLING and gets HITS too if it had hits.
	 */
	static Map<UUID, Grievance> hitsApart(Map<UUID, Grievance> grievances) {
		Map<UUID, Grievance> moved = new LinkedHashMap<>();
		grievances.forEach((player, g) -> {
			if (!g.reasons().contains(Reason.KILLING) || !g.causes().containsKey(Cause.HIT)) {
				moved.put(player, g);
				return;
			}

			Set<Reason> reasons = EnumSet.copyOf(g.reasons());
			reasons.add(Reason.HITS);
			if (!g.causes().containsKey(Cause.KILLING)) {
				reasons.remove(Reason.KILLING);
			}

			moved.put(player, new Grievance(g.name(), g.points(), reasons, g.lastDay(), g.ignored(), g.boycottUntil(), g.golemDay(), g.causes(),
				g.prisoners(), g.wrecked()));
		});
		return moved;
	}

	public UnionState {
		// Kept in the order players gave offence, so equal grievances go to whoever started first.
		grievances = Collections.unmodifiableMap(new LinkedHashMap<>(grievances));
		// Kept in the order players first traded, so equal patrons go to whoever started first.
		patrons = Collections.unmodifiableMap(new LinkedHashMap<>(patrons));
		history = Collections.unmodifiableMap(new LinkedHashMap<>(history));
		journal = Collections.unmodifiableMap(new LinkedHashMap<>(journal));
		standing = Collections.unmodifiableMap(new LinkedHashMap<>(standing));
	}

	/** Without the standing of players (saved before 0.4.2). */
	public UnionState(long day, Map<UUID, Grievance> grievances, Optional<Rally> rally, long nextRallyDay, Map<UUID, Patron> patrons,
		Optional<Thanks> thanks, long nextThanksDay, Map<UUID, GrievanceHistory> history, Map<UUID, UnionJournal> journal) {
		this(day, grievances, rally, nextRallyDay, patrons, thanks, nextThanksDay, history, journal, Map.of());
	}

	/** Without the good side: nobody counted, no thanks; and no history or journal. */
	public UnionState(long day, Map<UUID, Grievance> grievances, Optional<Rally> rally, long nextRallyDay) {
		this(day, grievances, rally, nextRallyDay, Map.of(), Optional.empty(), 0L, Map.of(), Map.of());
	}

	/** Without the history of the last days and the journal (saved before they were kept). */
	public UnionState(long day, Map<UUID, Grievance> grievances, Optional<Rally> rally, long nextRallyDay, Map<UUID, Patron> patrons,
		Optional<Thanks> thanks, long nextThanksDay) {
		this(day, grievances, rally, nextRallyDay, patrons, thanks, nextThanksDay, Map.of(), Map.of());
	}

	/** Without the journal (saved before it was kept). */
	public UnionState(long day, Map<UUID, Grievance> grievances, Optional<Rally> rally, long nextRallyDay, Map<UUID, Patron> patrons,
		Optional<Thanks> thanks, long nextThanksDay, Map<UUID, GrievanceHistory> history) {
		this(day, grievances, rally, nextRallyDay, patrons, thanks, nextThanksDay, history, Map.of());
	}

	public Grievance grievance(UUID player) {
		Grievance grievance = this.grievances.get(player);
		return grievance != null ? grievance : Grievance.NONE;
	}

	public boolean isEmpty() {
		return this.grievances.isEmpty() && this.rally.isEmpty() && this.patrons.isEmpty() && this.thanks.isEmpty() && this.nextThanksDay <= 0L
			&& this.history.isEmpty() && this.journal.isEmpty() && this.standing.isEmpty();
	}

	/** What the village held against the player at the end of each of the last days. */
	public GrievanceHistory historyOf(UUID player) {
		GrievanceHistory history = this.history.get(player);
		return history != null ? history : GrievanceHistory.EMPTY;
	}

	/** What happened between the player and the village over the last two weeks. */
	public UnionJournal journalOf(UUID player) {
		UnionJournal journal = this.journal.get(player);
		return journal != null ? journal : UnionJournal.EMPTY;
	}

	public Patron patron(UUID player) {
		Patron patron = this.patrons.get(player);
		return patron != null ? patron : Patron.NONE;
	}

	/** The rally going on now, if any. */
	public Optional<Rally> activeRally() {
		return this.rally.filter(Rally::active);
	}

	public UnionState withGrievance(UUID player, Grievance grievance) {
		Map<UUID, Grievance> grievances = new LinkedHashMap<>(this.grievances);
		if (grievance.isEmpty()) {
			grievances.remove(player);
		} else {
			grievances.put(player, grievance);
		}

		return new UnionState(this.day, grievances, this.rally, this.nextRallyDay, this.patrons, this.thanks, this.nextThanksDay,
			this.history, this.journal, this.standing);
	}

	public UnionState withRally(Optional<Rally> rally) {
		return new UnionState(this.day, this.grievances, rally, this.nextRallyDay, this.patrons, this.thanks, this.nextThanksDay,
			this.history, this.journal, this.standing);
	}

	/** The same, brought to another day, with these grievances and the break before the next rally. */
	public UnionState withDay(long day, Map<UUID, Grievance> grievances, long nextRallyDay) {
		return new UnionState(day, grievances, this.rally, nextRallyDay, this.patrons, this.thanks, this.nextThanksDay, this.history, this.journal,
			this.standing);
	}

	public UnionState withPatrons(Map<UUID, Patron> patrons) {
		return new UnionState(this.day, this.grievances, this.rally, this.nextRallyDay, patrons, this.thanks, this.nextThanksDay,
			this.history, this.journal, this.standing);
	}

	public UnionState withThanks(Optional<Thanks> thanks, long nextThanksDay) {
		return new UnionState(this.day, this.grievances, this.rally, this.nextRallyDay, this.patrons, thanks, nextThanksDay,
			this.history, this.journal, this.standing);
	}

	public UnionState withHistory(Map<UUID, GrievanceHistory> history) {
		return new UnionState(this.day, this.grievances, this.rally, this.nextRallyDay, this.patrons, this.thanks, this.nextThanksDay, history,
			this.journal, this.standing);
	}

	public UnionState withJournal(Map<UUID, UnionJournal> journal) {
		return new UnionState(this.day, this.grievances, this.rally, this.nextRallyDay, this.patrons, this.thanks, this.nextThanksDay, this.history,
			journal, this.standing);
	}

	public UnionState withStanding(UUID player, Standing standing) {
		Map<UUID, Standing> all = new LinkedHashMap<>(this.standing);
		all.put(player, standing);
		return new UnionState(this.day, this.grievances, this.rally, this.nextRallyDay, this.patrons, this.thanks, this.nextThanksDay, this.history,
			this.journal, all);
	}

	/** What the village keeps about the player beyond a grievance. */
	public Standing standingOf(UUID player) {
		Standing standing = this.standing.get(player);
		return standing != null ? standing : Standing.NONE;
	}

	/** The same, with the entry written into the player's journal (see {@link UnionJournal#add}). */
	public UnionState journaled(UUID player, UnionJournal.Entry entry) {
		Map<UUID, UnionJournal> journal = new LinkedHashMap<>(this.journal);
		journal.put(player, this.journalOf(player).add(entry));
		return this.withJournal(journal);
	}

	/** What the villagers hold against a player. */
	public enum Reason implements StringRepresentable {
		/** The player trades with villagers locked in a cell or kept in a boat. */
		PRISONERS("prisoners"),
		/** The player killed a villager of the village. */
		KILLING("killing"),
		/** A schedule the player set worked a villager into sick leave. */
		OVERWORK("overwork"),
		/** Children of the village locked up or in a boat, or born in a cell with no way out, near the player. */
		CHILDREN("children"),
		/** The player broke the bed or the workstation of a villager of the village. */
		HOMES("homes"),
		/**
		 * The player hit villagers of the village. Nothing to put right, so never a rally (see {@link #rallies}): the
		 * villagers don't trade with the player while the points last. Saved as KILLING before 0.4.2.
		 */
		HITS("hits");

		public static final Codec<Reason> CODEC = StringRepresentable.fromEnum(Reason::values);

		private final String key;

		Reason(String key) {
			this.key = key;
		}

		/** Whether a rally may demand this put right: everything but hits. */
		public boolean rallies() {
			return this != HITS;
		}

		public String key() {
			return this.key;
		}

		@Override
		public String getSerializedName() {
			return this.key;
		}
	}

	/**
	 * @param name           the player's name when they last gave offence, for display while they are offline
	 * @param ordinaryPoints points subject to daily forgiveness
	 * @param cures          timed points by stable villager identity, renewed on each repeat
	 * @param reasons        what for; the rally demands these be put right
	 * @param lastDay        the day they last gave offence; the points go down on days without
	 * @param ignored        rallies against them that ended with nothing done; enough of them start a boycott
	 * @param boycottUntil   the village doesn't trade with them before this day (0: no boycott)
	 * @param golemDay       the day the village's iron golem last warned them (-1: never)
	 * @param causes         the points given for each cause, as they came (they fade together: see
	 *                       {@link UnionMath#causePoints})
	 * @param prisoners      the villagers kept locked up or in a boat they traded with (the latest {@link #MAX_PRISONERS}): the
	 *                       ones they are to let out; empty if none, or saved before 0.3.0 kept them (then all of the village)
	 * @param wrecked        the villagers whose bed or workstation they broke (the latest {@link #MAX_PRISONERS}): the ones
	 *                       to have one again
	 */
	public record Grievance(String name, int ordinaryPoints, Set<Reason> reasons, long lastDay, int ignored, long boycottUntil, long golemDay,
		Map<Cause, Integer> causes, List<UUID> prisoners, List<Wrecked> wrecked, Map<UUID, Cure> cures) {
		public static final Grievance NONE = new Grievance("", 0, Set.of(), 0L, 0, 0L);
		/** The prisoners (and the homes wrecked) remembered for a player, the latest. */
		public static final int MAX_PRISONERS = 16;

		public static final Codec<Grievance> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.optionalFieldOf("name", "").forGetter(Grievance::name),
			Codec.INT.optionalFieldOf("points", 0).forGetter(Grievance::ordinaryPoints),
			Reason.CODEC.listOf().xmap(Set::copyOf, List::copyOf).optionalFieldOf("reasons", Set.of()).forGetter(Grievance::reasons),
			Codec.LONG.optionalFieldOf("last_day", 0L).forGetter(Grievance::lastDay),
			Codec.INT.optionalFieldOf("ignored", 0).forGetter(Grievance::ignored),
			Codec.LONG.optionalFieldOf("boycott_until", 0L).forGetter(Grievance::boycottUntil),
			Codec.LONG.optionalFieldOf("golem_day", -1L).forGetter(Grievance::golemDay),
			Codec.unboundedMap(Cause.CODEC, Codec.INT).optionalFieldOf("causes", Map.of()).forGetter(Grievance::causes),
			UUIDUtil.CODEC.listOf().optionalFieldOf("prisoners", List.of()).forGetter(Grievance::prisoners),
			Wrecked.CODEC.listOf().optionalFieldOf("wrecked", List.of()).forGetter(Grievance::wrecked),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Cure.CODEC).optionalFieldOf("cures", Map.of()).forGetter(Grievance::cures)
		).apply(i, Grievance::new));

		public Grievance {
			cures = Map.copyOf(cures);
			reasons = reasons.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(reasons));
			causes = causes.isEmpty() ? Map.of() : Collections.unmodifiableMap(new EnumMap<>(causes));
			prisoners = prisoners.size() <= MAX_PRISONERS ? List.copyOf(prisoners) : List.copyOf(prisoners.subList(prisoners.size() - MAX_PRISONERS,
				prisoners.size()));
			wrecked = wrecked.size() <= MAX_PRISONERS ? List.copyOf(wrecked) : List.copyOf(wrecked.subList(wrecked.size() - MAX_PRISONERS, wrecked.size()));
		}

		public Grievance(String name, int points, Set<Reason> reasons, long lastDay, int ignored, long boycottUntil, long golemDay,
			Map<Cause, Integer> causes, List<UUID> prisoners, List<Wrecked> wrecked) {
			this(name, points, reasons, lastDay, ignored, boycottUntil, golemDay, causes, prisoners, wrecked, Map.of());
		}

		public int points() {
			return totalAt(ordinaryPoints, Long.MIN_VALUE);
		}

		int totalAt(int ordinary, long day) {
			int total = ordinary;
			for (Cure cure : cures.values()) {
				if (day < cure.until()) {
					total += cure.points();
				}
			}
			return Math.min(UnionMath.MAX_POINTS, total);
		}

		/** No homes wrecked remembered (saved before they were, or none). */
		public Grievance(String name, int points, Set<Reason> reasons, long lastDay, int ignored, long boycottUntil, long golemDay,
			Map<Cause, Integer> causes, List<UUID> prisoners) {
			this(name, points, reasons, lastDay, ignored, boycottUntil, golemDay, causes, prisoners, List.of());
		}

		/** No prisoners remembered (saved before they were, or none traded with). */
		public Grievance(String name, int points, Set<Reason> reasons, long lastDay, int ignored, long boycottUntil, long golemDay,
			Map<Cause, Integer> causes) {
			this(name, points, reasons, lastDay, ignored, boycottUntil, golemDay, causes, List.of());
		}

		/** Never warned by the golem, no causes counted. */
		public Grievance(String name, int points, Set<Reason> reasons, long lastDay, int ignored, long boycottUntil) {
			this(name, points, reasons, lastDay, ignored, boycottUntil, -1L, Map.of());
		}

		/** No causes counted (saved before they were). */
		public Grievance(String name, int points, Set<Reason> reasons, long lastDay, int ignored, long boycottUntil, long golemDay) {
			this(name, points, reasons, lastDay, ignored, boycottUntil, golemDay, Map.of());
		}

		/** Nothing to remember: no points, no rallies ignored, no boycott. */
		public boolean isEmpty() {
			return this.points() <= 0 && this.ignored <= 0 && this.boycottUntil <= 0L;
		}

		public boolean boycotted(long day) {
			return day < this.boycottUntil;
		}
	}

	public record Cure(long until, int points) {
		static final Codec<Cure> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("until").forGetter(Cure::until),
			Codec.intRange(1, UnionMath.MAX_POINTS).fieldOf("points").forGetter(Cure::points)
		).apply(i, Cure::new));
	}

	/**
	 * What exactly a grievance was given for, finer than {@link Reason}: the union planning a rally needs only the
	 * reasons, the player's tablet shows the causes.
	 */
	public enum Cause implements StringRepresentable {
		/** Trading with a villager locked up in a cell. */
		CELLS("cells"),
		/** Trading with a villager kept in a boat or a minecart. */
		BOATS("boats"),
		/** A schedule that worked a villager into sick leave. */
		OVERWORK("overwork"),
		/** A villager killed. */
		KILLING("killing"),
		/** Children locked up. */
		CHILDREN("children"),
		/** A villager hit (reason HITS since 0.4.2; KILLING before). */
		HIT("hit"),
		/** A villager's bed or workstation broken. */
		HOMES("homes"),
		CURE("cure"),
		/** Villagers woken at night by a singing fish (0.7.0): timed points, as a repeated cure's. */
		NOISE("noise");

		public static final Codec<Cause> CODEC = StringRepresentable.fromEnum(Cause::values);

		private final String key;

		Cause(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}

		@Override
		public String getSerializedName() {
			return this.key;
		}

		/** The cause of an offence given only by its reason: a prisoner in a cell, say. */
		public static Cause of(Reason reason) {
			return switch (reason) {
				case PRISONERS -> CELLS;
				case KILLING -> KILLING;
				case OVERWORK -> OVERWORK;
				case CHILDREN -> CHILDREN;
				case HOMES -> HOMES;
				case HITS -> HIT;
			};
		}
	}

	/**
	 * A villager whose bed or workstation the player broke: the player is to let it have one again.
	 *
	 * @param villager  whose
	 * @param bed       its bed (else its workstation)
	 */
	public record Wrecked(UUID villager, boolean bed) {
		public static final Codec<Wrecked> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.CODEC.fieldOf("villager").forGetter(Wrecked::villager),
			Codec.BOOL.optionalFieldOf("bed", true).forGetter(Wrecked::bed)
		).apply(i, Wrecked::new));
	}

	/**
	 * @param culprit       the player the rally is against
	 * @param culpritName   their name, for display while they are offline
	 * @param demands       what the villagers want put right
	 * @param day           the rally is not before this day; while it goes on, the day it started
	 * @param active        going on now (else planned)
	 * @param prisoner      a villager kept locked up or in a boat: the rally pickets it instead of meeting at the bell
	 * @param petition      the petition the villagers handed the culprit before the rally, if they did
	 */
	public record Rally(UUID culprit, String culpritName, Set<Reason> demands, long day, boolean active, Optional<UUID> prisoner,
		Optional<Petition> petition) {
		public static final Codec<Rally> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("culprit").forGetter(Rally::culprit),
			Codec.STRING.optionalFieldOf("culprit_name", "").forGetter(Rally::culpritName),
			Reason.CODEC.listOf().xmap(Set::copyOf, List::copyOf).optionalFieldOf("demands", Set.of()).forGetter(Rally::demands),
			Codec.LONG.fieldOf("day").forGetter(Rally::day),
			Codec.BOOL.optionalFieldOf("active", false).forGetter(Rally::active),
			UUIDUtil.STRING_CODEC.optionalFieldOf("prisoner").forGetter(Rally::prisoner),
			Petition.CODEC.optionalFieldOf("petition").forGetter(Rally::petition)
		).apply(i, Rally::new));

		public Rally {
			demands = demands.isEmpty() ? Set.of() : Collections.unmodifiableSet(EnumSet.copyOf(demands));
		}

		public Rally started(long today, Optional<UUID> prisoner) {
			return new Rally(this.culprit, this.culpritName, this.demands, today, true, prisoner, this.petition);
		}

		public Rally postponed(long day) {
			return new Rally(this.culprit, this.culpritName, this.demands, day, false, Optional.empty(), this.petition);
		}

		public Rally withPetition(Petition petition) {
			return new Rally(this.culprit, this.culpritName, this.demands, this.day, this.active, this.prisoner, Optional.of(petition));
		}

		/** The culprit signed the petition and may still keep their word: the rally waits till the deadline. */
		public boolean signed() {
			return this.petition.filter(p -> p.status() == Petition.Status.SIGNED).isPresent();
		}

		/** The culprit signed the petition, whether they kept their word since or not. */
		public boolean promised() {
			return this.petition.filter(p -> p.status() == Petition.Status.SIGNED || p.status() == Petition.Status.BROKEN).isPresent();
		}

		/** Going on although the culprit signed the petition: they broke their word, and the villagers are angrier. */
		public boolean promiseBroken() {
			return this.active && this.promised();
		}
	}

	/**
	 * The paper the villagers hand the player before a rally: their demands, to sign (a promise to put things right in a
	 * few days) or to refuse.
	 *
	 * @param id        written on the petition item too, so an old one can't answer a new rally
	 * @param status    handed over, signed or refused
	 * @param deadline  once signed: the rally comes this day if things aren't put right by then; else 0
	 */
	public record Petition(UUID id, Status status, long deadline) {
		public static final Codec<Petition> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("id").forGetter(Petition::id),
			Status.CODEC.optionalFieldOf("status", Status.HANDED).forGetter(Petition::status),
			Codec.LONG.optionalFieldOf("deadline", 0L).forGetter(Petition::deadline)
		).apply(i, Petition::new));

		public enum Status implements StringRepresentable {
			/** The player has it and hasn't answered. */
			HANDED("handed"),
			/** The player signed it: a promise. */
			SIGNED("signed"),
			/** The player refused: the rally goes ahead. */
			REFUSED("refused"),
			/** The player signed, then gave the village new offence before the deadline: the rally comes at once. */
			BROKEN("broken");

			public static final Codec<Status> CODEC = StringRepresentable.fromEnum(Status::values);

			private final String key;

			Status(String key) {
				this.key = key;
			}

			public String key() {
				return this.key;
			}

			@Override
			public String getSerializedName() {
				return this.key;
			}
		}
	}

	/**
	 * How much a player trades with the village.
	 *
	 * @param name    the player's name when they last traded, for display while they are offline
	 * @param trades  trades with the villagers of the village since its last thanks
	 * @param since   the day the player has had nothing held against them since: their first trade, or their last
	 *                offence after it; -1 if not known (saved before 0.3.0)
	 */
	public record Patron(String name, int trades, long since) {
		public static final Patron NONE = new Patron("", 0, -1L);

		public static final Codec<Patron> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.STRING.optionalFieldOf("name", "").forGetter(Patron::name),
			Codec.INT.optionalFieldOf("trades", 0).forGetter(Patron::trades),
			Codec.LONG.optionalFieldOf("since", -1L).forGetter(Patron::since)
		).apply(i, Patron::new));

		public Patron(String name, int trades) {
			this(name, trades, -1L);
		}
	}

	/**
	 * The villagers gathered at the bell to thank the player who trades with them most, with a small gift.
	 *
	 * @param player  whom they thank
	 * @param name    their name, for display while they are offline
	 * @param day     the day they gathered
	 * @param until   the game time they go back to work if the player hasn't come to the bell by then
	 */
	public record Thanks(UUID player, String name, long day, long until) {
		public static final Codec<Thanks> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Thanks::player),
			Codec.STRING.optionalFieldOf("name", "").forGetter(Thanks::name),
			Codec.LONG.fieldOf("day").forGetter(Thanks::day),
			Codec.LONG.optionalFieldOf("until", 0L).forGetter(Thanks::until)
		).apply(i, Thanks::new));
	}

	/**
	 * What the village keeps about a player beyond a grievance (since 0.4.2).
	 *
	 * @param metGossipDay  the day its ralliers last spoke well of the player for putting things right (-1: never)
	 * @param paidDays      the days the player paid a rally off, the latest {@link #MAX_PAID}
	 */
	public record Standing(long metGossipDay, List<Long> paidDays) {
		public static final Standing NONE = new Standing(-1L, List.of());
		public static final int MAX_PAID = 8;

		public static final Codec<Standing> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.optionalFieldOf("met_gossip_day", -1L).forGetter(Standing::metGossipDay),
			Codec.LONG.listOf().optionalFieldOf("paid_days", List.of()).forGetter(Standing::paidDays)
		).apply(i, Standing::new));

		public Standing {
			paidDays = paidDays.size() <= MAX_PAID ? List.copyOf(paidDays) : List.copyOf(paidDays.subList(paidDays.size() - MAX_PAID, paidDays.size()));
		}

		public Standing withMetGossip(long day) {
			return new Standing(day, this.paidDays);
		}

		public Standing withPaid(long day) {
			List<Long> days = new ArrayList<>(this.paidDays);
			days.add(day);
			return new Standing(this.metGossipDay, days);
		}
	}
}
