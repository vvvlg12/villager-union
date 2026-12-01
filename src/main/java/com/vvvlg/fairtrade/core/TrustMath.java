package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.jspecify.annotations.Nullable;

/**
 * Village trust: what one village thinks of one player, as a number that maps to a step with a name. It is built mostly
 * from how many of the village's people are the player's friends ({@link AffinityMath}), plus what the player did for
 * the village (deeds), minus what the village holds against them (the union's grievance points).
 *
 * @param bondWeight            how much of the bonds value (0 to 100) goes into trust
 * @param grievanceWeight       how much trust one grievance point takes
 * @param friendsMin            the fewest villagers the bonds value is averaged over, however small the village
 * @param friendsMax            the most villagers it is averaged over, however big the village
 * @param deedsCap              the most deeds count for
 * @param strangerAt            trust below which the player is an outcast
 * @param acquaintanceAt        trust from which the player is an acquaintance
 * @param regularAt             trust from which the player is a regular
 * @param oneOfUsAt             trust from which the player is one of the village's own
 * @param keeperAt              trust from which the player is a keeper of the bell
 * @param hysteresis            how far below a step's threshold trust must fall for the step to be lost
 * @param awayGraceDays         days away from the village after which deeds start to fade
 * @param deedsCoolingPerDay    how much deeds move toward nothing for each day away past that
 * @param patronTradesPerDeed   trades with the village before the update that count as one deed
 * @param patronDeedsCap        the most deeds those old trades give
 */
public record TrustMath(double bondWeight, double grievanceWeight, int friendsMin, int friendsMax, double deedsCap, double strangerAt, double acquaintanceAt,
	double regularAt, double oneOfUsAt, double keeperAt, double hysteresis, int awayGraceDays, double deedsCoolingPerDay, int patronTradesPerDeed,
	double patronDeedsCap) {
	/** The least deeds can be: bad acts count further down than good ones count up. */
	public static final double DEEDS_FLOOR = -100.0;
	/** Players one village keeps a standing for; the least known goes first. */
	public static final int MAX_PLAYERS = 128;

	/** What the village calls the player. */
	public enum Step {
		OUTCAST,
		STRANGER,
		ACQUAINTANCE,
		REGULAR,
		ONE_OF_US,
		KEEPER;

		public String key() {
			return this.name().toLowerCase(Locale.ROOT);
		}

		public static Step byKey(String key) {
			for (Step step : values()) {
				if (step.key().equals(key)) {
					return step;
				}
			}

			return STRANGER;
		}

		/** The step above, or this one at the top. */
		public Step next() {
			return this == KEEPER ? this : values()[this.ordinal() + 1];
		}
	}

	/**
	 * One player's standing with one village.
	 *
	 * @param name          the player's name when last seen, for display while they are offline
	 * @param deeds         what the player did for the village, {@link #DEEDS_FLOOR} to deeds_cap, as of {@code lastVisitDay}
	 * @param bonds         the bonds value (0 to 100) when it was last counted from the village's villagers
	 * @param bondsDay      the day it was counted
	 * @param step          the step last told to the player
	 * @param lastVisitDay  the day the deeds are counted from when fading: the last day the player was at the village, or
	 *                      the day fading was last worked out up to; negative if not known, and then deeds do not fade
	 * @param floor         trust the village still gives the player for keeping its bell before it kept standings: trust is
	 *                      never counted from less than this (bad deeds and grievances still take from it); it fades as
	 *                      good deeds do
	 */
	public record Standing(String name, double deeds, double bonds, long bondsDay, Step step, long lastVisitDay, double floor) {
		public static final Standing NONE = new Standing("", 0.0, 0.0, -1L, Step.STRANGER, -1L);
		public static final Codec<Standing> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.STRING.optionalFieldOf("name", "").forGetter(Standing::name),
			Codec.DOUBLE.optionalFieldOf("deeds", 0.0).forGetter(Standing::deeds),
			Codec.DOUBLE.optionalFieldOf("bonds", 0.0).forGetter(Standing::bonds),
			Codec.LONG.optionalFieldOf("bonds_day", -1L).forGetter(Standing::bondsDay),
			Codec.STRING.optionalFieldOf("step", Step.STRANGER.key()).forGetter(standing -> standing.step().key()),
			Codec.LONG.optionalFieldOf("last_visit_day", -1L).forGetter(Standing::lastVisitDay),
			Codec.DOUBLE.optionalFieldOf("floor", 0.0).forGetter(Standing::floor)
		).apply(i, (format, name, deeds, bonds, bondsDay, step, lastVisitDay, floor) -> new Standing(name, deeds, bonds, bondsDay, Step.byKey(step), lastVisitDay,
			floor)));

		/** A standing with no old regard behind it. */
		public Standing(String name, double deeds, double bonds, long bondsDay, Step step, long lastVisitDay) {
			this(name, deeds, bonds, bondsDay, step, lastVisitDay, 0.0);
		}

		/** Nothing worth keeping: a stranger the village has no memory of. */
		public boolean isEmpty() {
			return this.deeds == 0.0 && this.bonds <= 0.0 && this.step == Step.STRANGER && this.floor <= 0.0;
		}

		public Standing withName(String name) {
			return name.isEmpty() || name.equals(this.name) ? this
				: new Standing(name, this.deeds, this.bonds, this.bondsDay, this.step, this.lastVisitDay, this.floor);
		}

		public Standing withDeeds(double deeds) {
			return new Standing(this.name, deeds, this.bonds, this.bondsDay, this.step, this.lastVisitDay, this.floor);
		}

		public Standing withBonds(double bonds, long day) {
			return new Standing(this.name, this.deeds, bonds, day, this.step, this.lastVisitDay, this.floor);
		}

		public Standing withStep(Step step) {
			return step == this.step ? this : new Standing(this.name, this.deeds, this.bonds, this.bondsDay, step, this.lastVisitDay, this.floor);
		}

		/** The standing with a floor under its trust, its fading counted from that day if it was not counted yet. */
		public Standing withFloor(double floor, long today) {
			return new Standing(this.name, this.deeds, this.bonds, this.bondsDay, this.step, this.lastVisitDay < 0L ? today : this.lastVisitDay, floor);
		}
	}

	/**
	 * A village's memory of players.
	 *
	 * @param seeded   the trades made before the update were counted in already
	 * @param adults   how many grown-up villagers the village is known to have
	 * @param players  each player's standing
	 * @param goneDay  the day the bell was first found gone; negative while it stands
	 * @param penances each outcast's penance: what the village asks of them to take them back
	 * @param scars    the day each player taken back is fully forgiven
	 * @param gifts    the parcels each player gave the elder, on the day they were last given
	 */
	public record Village(boolean seeded, int adults, Map<String, Standing> players, long goneDay, Map<String, Penance> penances, Map<String, Long> scars,
		Map<String, Given> gifts) {
		public static final Village NEW = new Village(false, 0, Map.of());
		public static final Codec<Village> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.BOOL.optionalFieldOf("seeded", false).forGetter(Village::seeded),
			Codec.INT.optionalFieldOf("adults", 0).forGetter(Village::adults),
			Codec.unboundedMap(Codec.STRING, Standing.CODEC).optionalFieldOf("players", Map.of()).forGetter(Village::players),
			Codec.LONG.optionalFieldOf("gone_day", -1L).forGetter(Village::goneDay),
			Codec.unboundedMap(Codec.STRING, Penance.CODEC).optionalFieldOf("penances", Map.of()).forGetter(Village::penances),
			Codec.unboundedMap(Codec.STRING, Codec.LONG).optionalFieldOf("scars", Map.of()).forGetter(Village::scars),
			Codec.unboundedMap(Codec.STRING, Given.CODEC).optionalFieldOf("gifts", Map.of()).forGetter(Village::gifts)
		).apply(i, (format, seeded, adults, players, goneDay, penances, scars, gifts) -> new Village(seeded, adults, players, goneDay, penances, scars, gifts)));

		public Village {
			players = Map.copyOf(players);
			penances = Map.copyOf(penances);
			scars = Map.copyOf(scars);
			gifts = Map.copyOf(gifts);
		}

		/** A village whose bell stands, with nobody cast out. */
		public Village(boolean seeded, int adults, Map<String, Standing> players) {
			this(seeded, adults, players, -1L, Map.of(), Map.of(), Map.of());
		}

		/** The same village with these standings. */
		public Village withPlayers(Map<String, Standing> players) {
			return new Village(this.seeded, this.adults, players, this.goneDay, this.penances, this.scars, this.gifts);
		}

		/** The village with the day its bell was found gone; negative: the bell stands. */
		public Village goneSince(long day) {
			return day == this.goneDay ? this : new Village(this.seeded, this.adults, this.players, day, this.penances, this.scars, this.gifts);
		}

		/** The village with a player's penance set, or dropped (null). */
		public Village withPenance(String player, @Nullable Penance penance) {
			Map<String, Penance> result = new HashMap<>(this.penances);
			if (penance == null) {
				result.remove(player);
			} else {
				result.put(player, penance);
			}

			return new Village(this.seeded, this.adults, this.players, this.goneDay, result, this.scars, this.gifts);
		}

		/** The village with a player's scar lasting to that day, or dropped (negative). */
		public Village withScar(String player, long until) {
			Map<String, Long> result = new HashMap<>(this.scars);
			if (until < 0L) {
				result.remove(player);
			} else {
				result.put(player, until);
			}

			return new Village(this.seeded, this.adults, this.players, this.goneDay, this.penances, result, this.gifts);
		}

		/** How many parcels the player has given the elder on this day. */
		public int giftsOn(String player, long today) {
			Given given = this.gifts.get(player);
			return given != null && given.day() == today ? given.parcels() : 0;
		}

		/**
		 * The village that gives a player a floor under their trust (never lowering one they have): what an owner or a
		 * council member of before gets, so that nobody keeps the bell of a village that takes them for a stranger.
		 */
		public Village withRegard(String player, String name, double floor, long today) {
			Standing standing = this.standing(player);
			if (floor <= standing.floor()) {
				return this;
			}

			return this.with(player, standing.withName(name).withFloor(floor, today));
		}

		/** The village with one more parcel from the player today; what was given on other days is forgotten. */
		public Village withGift(String player, long today) {
			Map<String, Given> result = new HashMap<>(this.gifts);
			result.values().removeIf(given -> given.day() != today);
			result.put(player, new Given(today, this.giftsOn(player, today) + 1));
			return new Village(this.seeded, this.adults, this.players, this.goneDay, this.penances, this.scars, result);
		}

		/** Whether the player was taken back and is not fully forgiven yet on this day. */
		public boolean scarred(String player, long today) {
			Long until = this.scars.get(player);
			return until != null && today < until;
		}

		public Standing standing(String player) {
			return this.players.getOrDefault(player, Standing.NONE);
		}

		/**
		 * The village with one player's standing set: one with nothing in it is dropped, and past {@link #MAX_PLAYERS}
		 * the least known of the others goes.
		 */
		public Village with(String player, Standing standing) {
			Map<String, Standing> result = new HashMap<>(this.players);
			if (standing.isEmpty()) {
				result.remove(player);
			} else {
				result.put(player, standing);
			}

			trim(result, player);
			return this.withPlayers(result);
		}

		/** Drops the least known players past {@link #MAX_PLAYERS}, never {@code keep}. */
		private static void trim(Map<String, Standing> players, @Nullable String keep) {
			while (players.size() > MAX_PLAYERS) {
				String least = null;
				for (Map.Entry<String, Standing> entry : players.entrySet()) {
					if (!entry.getKey().equals(keep) && (least == null || weight(entry.getValue()) < weight(players.get(least)))) {
						least = entry.getKey();
					}
				}

				players.remove(least);
			}
		}

		private static double weight(Standing standing) {
			return Math.abs(standing.deeds()) + standing.bonds() + standing.floor();
		}

		/**
		 * The village after its grown-ups were counted. A part of the village may be out of sight, so a count that came
		 * short does not lower what is known, unless the whole village was in sight.
		 *
		 * @param seen   the grown-ups found
		 * @param whole  the whole village was in sight (somebody stood by its bell)
		 */
		public Village counted(int seen, boolean whole) {
			int known = whole ? seen : Math.max(this.adults, seen);
			return known == this.adults ? this : new Village(this.seeded, known, this.players, this.goneDay, this.penances, this.scars, this.gifts);
		}

		/** The village after one of its grown-ups died or was lost to it. */
		public Village lost() {
			return this.adults <= 0 ? this : new Village(this.seeded, this.adults - 1, this.players, this.goneDay, this.penances, this.scars, this.gifts);
		}
	}

	/**
	 * The parcels one player gave a village's elder on one day.
	 *
	 * @param day      the day
	 * @param parcels  how many
	 */
	public record Given(long day, int parcels) {
		public static final Codec<Given> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.LONG.optionalFieldOf("day", -1L).forGetter(Given::day),
			Codec.INT.optionalFieldOf("parcels", 0).forGetter(Given::parcels)
		).apply(i, (format, day, parcels) -> new Given(day, parcels)));

		/** Two memories of the same player's parcels: the later day, or of one day the larger count, never the sum. */
		private static Given merged(Given a, Given b) {
			if (a.day() != b.day()) {
				return a.day() > b.day() ? a : b;
			}

			return a.parcels() >= b.parcels() ? a : b;
		}
	}

	/**
	 * What a village asks of an outcast to take them back: goods brought to its elder.
	 *
	 * @param need   how many of each good, by item id
	 * @param given  how many of each have been brought
	 */
	public record Penance(Map<String, Integer> need, Map<String, Integer> given) {
		public static final Codec<Penance> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("need", Map.of()).forGetter(Penance::need),
			Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("given", Map.of()).forGetter(Penance::given)
		).apply(i, (format, need, given) -> new Penance(need, given)));

		public Penance {
			need = Map.copyOf(need);
			given = Map.copyOf(given);
		}

		/** How many more of this good the village asks for. */
		public int missing(String item) {
			return Math.max(0, this.need.getOrDefault(item, 0) - this.given.getOrDefault(item, 0));
		}

		/** Everything asked for has been brought. */
		public boolean done() {
			return this.need.keySet().stream().allMatch(item -> this.missing(item) == 0);
		}

		/** The penance after this many of a good were brought (no more than asked). */
		public Penance brought(String item, int count) {
			int taken = Math.min(count, this.missing(item));
			if (taken <= 0) {
				return this;
			}

			Map<String, Integer> result = new HashMap<>(this.given);
			result.merge(item, taken, Integer::sum);
			return new Penance(this.need, result);
		}
	}

	/**
	 * The penance for an outcast: up to three of the goods the village lacks, sharing the count between them; emeralds
	 * if it lacks nothing. A fall again during the scar asks for more.
	 *
	 * @param lacking  item ids of the goods the village lacks, most wanted first
	 * @param count    how many goods in all
	 * @param factor   how many times the count (2 for a second fall during the scar)
	 * @param emerald  the item id asked for when the village lacks nothing
	 */
	public static Penance penance(List<String> lacking, int count, int factor, String emerald) {
		int total = Math.max(1, count * Math.max(1, factor));
		List<String> goods = lacking.isEmpty() ? List.of(emerald) : lacking.subList(0, Math.min(3, lacking.size()));
		Map<String, Integer> need = new HashMap<>();
		for (int i = 0; i < goods.size(); i++) {
			need.put(goods.get(i), total / goods.size() + (i < total % goods.size() ? 1 : 0));
		}

		return new Penance(need, Map.of());
	}

	/**
	 * Two memories become one: the villagers of a bell that is gone brought what their village knew to another. A player
	 * is kept once and nothing is added up: the better of the two, except that bad deeds win over good ones, so moving a
	 * bell wipes no slate and earns nothing twice.
	 *
	 * @param into  the memory at the bell they came to
	 * @param from  the memory they brought
	 * @param today the day, for what faded on either side
	 */
	public Village merge(Village into, Village from, long today) {
		Map<String, Standing> players = new HashMap<>();
		into.players().forEach((player, standing) -> players.put(player, this.faded(standing, today)));
		from.players().forEach((player, standing) -> players.merge(player, this.faded(standing, today), TrustMath::merged));
		Village.trim(players, null);
		Map<String, Penance> penances = new HashMap<>(from.penances());
		penances.putAll(into.penances());
		Map<String, Long> scars = new HashMap<>(from.scars());
		into.scars().forEach((player, until) -> scars.merge(player, until, Math::max));
		Map<String, Given> gifts = new HashMap<>(from.gifts());
		into.gifts().forEach((player, given) -> gifts.merge(player, given, Given::merged));
		return new Village(into.seeded() || from.seeded(), Math.max(into.adults(), from.adults()), players, -1L, penances, scars, gifts);
	}

	private static Standing merged(Standing a, Standing b) {
		Standing recent = b.lastVisitDay() > a.lastVisitDay() ? b : a;
		Standing older = recent == a ? b : a;
		double worse = Math.min(a.deeds(), b.deeds());
		double deeds = worse < 0.0 ? worse : Math.max(a.deeds(), b.deeds());
		boolean aHigher = a.step().ordinal() >= b.step().ordinal();
		// With bad deeds the lower step goes on, else the higher one: the next count settles it either way.
		Step step = aHigher == (worse >= 0.0) ? a.step() : b.step();
		return new Standing(recent.name().isEmpty() ? older.name() : recent.name(), deeds, Math.max(a.bonds(), b.bonds()),
			Math.max(a.bondsDay(), b.bondsDay()), step, recent.lastVisitDay(), Math.max(a.floor(), b.floor()));
	}

	/**
	 * The bonds value of a village for one player, 0 to 100: the mean of the player's best bonds there, over as many
	 * villagers as the village has grown-ups, but no fewer than friends_min and no more than friends_max. So a village of
	 * one can never give more than a part, and a big one asks for friends_max good friends, not for everybody.
	 *
	 * @param bonds   the player's bond with each grown-up villager of the village, each 0 to 100
	 * @param adults  how many grown-up villagers the village has
	 */
	public double bonds(List<Double> bonds, int adults) {
		int count = Math.clamp(adults, this.friendsMin, Math.max(this.friendsMin, this.friendsMax));
		List<Double> best = new ArrayList<>(bonds);
		best.sort(Comparator.reverseOrder());
		double sum = 0.0;
		for (int i = 0; i < Math.min(count, best.size()); i++) {
			sum += Math.clamp(best.get(i), 0.0, 100.0);
		}

		return sum / count;
	}

	/** Trust: the bonds, the deeds no higher than deeds_cap, and what the village holds against the player. */
	public double trust(double bonds, double deeds, int grievancePoints) {
		return this.bondWeight * bonds + Math.clamp(deeds, DEEDS_FLOOR, this.deedsCap) - this.grievanceWeight * Math.max(0, grievancePoints);
	}

	/**
	 * A standing's trust: what its bonds and deeds earn, but not less than its floor (less any bad deeds); what the
	 * village holds against the player comes off either.
	 */
	public double trust(Standing standing, int grievancePoints) {
		double earned = this.trust(standing.bonds(), standing.deeds(), 0);
		if (standing.floor() > 0.0) {
			earned = Math.max(earned, standing.floor() + Math.clamp(standing.deeds(), DEEDS_FLOOR, 0.0));
		}

		return earned - this.grievanceWeight * Math.max(0, grievancePoints);
	}

	/** Trust from which a step holds; the outcast has no lower end. */
	public double threshold(Step step) {
		return switch (step) {
			case OUTCAST -> Double.NEGATIVE_INFINITY;
			case STRANGER -> this.strangerAt;
			case ACQUAINTANCE -> this.acquaintanceAt;
			case REGULAR -> this.regularAt;
			case ONE_OF_US -> this.oneOfUsAt;
			case KEEPER -> this.keeperAt;
		};
	}

	/** The step this much trust earns, with no memory of the step before. */
	public Step step(double trust) {
		Step step = Step.OUTCAST;
		for (Step candidate : Step.values()) {
			if (trust >= this.threshold(candidate)) {
				step = candidate;
			}
		}

		return step;
	}

	/**
	 * The step after the one before: a step is gained at its threshold and lost only hysteresis below it, so it does not
	 * flicker. And the village does not forget a face: an acquaintance or better with nothing held against them and no
	 * bad deeds stays at least an acquaintance, however long they were away.
	 *
	 * @param previous         the step last told to the player
	 * @param deeds            the player's deeds now
	 * @param grievancePoints  what the village holds against the player now
	 */
	public Step step(double trust, Step previous, double deeds, int grievancePoints) {
		Step earned = this.step(trust);
		if (earned.ordinal() >= previous.ordinal()) {
			return earned;
		}

		// Lost one step at a time down to where trust, with the margin, still holds.
		Step kept = previous;
		while (kept.ordinal() > earned.ordinal() && trust < this.threshold(kept) - this.hysteresis) {
			kept = Step.values()[kept.ordinal() - 1];
		}

		boolean nothingAgainst = grievancePoints <= 0 && deeds >= 0.0;
		return nothingAgainst && previous.ordinal() >= Step.ACQUAINTANCE.ordinal() && kept.ordinal() < Step.ACQUAINTANCE.ordinal() ? Step.ACQUAINTANCE : kept;
	}

	/** How far trust is on the way from its step's threshold to the next one's, 0 to 1; 1 at the top step. */
	public double progress(double trust, Step step) {
		if (step == Step.KEEPER) {
			return 1.0;
		}

		// A stranger starts from nothing, not from the outcast line: a newcomer is no way along yet, one with something
		// held against him shows none.
		double from = switch (step) {
			case OUTCAST -> this.strangerAt - (this.acquaintanceAt - this.strangerAt);
			case STRANGER -> Math.min(0.0, this.acquaintanceAt);
			default -> this.threshold(step);
		};
		double to = this.threshold(step.next());
		return to <= from ? 1.0 : Math.clamp((trust - from) / (to - from), 0.0, 1.0);
	}

	/**
	 * The standing as it is on the given day: past away_grace_days away from the village, the deeds move toward nothing
	 * by deeds_cooling_per_day a day, the good ones and the bad ones alike. Worked out when read, so nothing ticks.
	 *
	 * @return the same standing if nothing faded
	 */
	public Standing faded(Standing standing, long today) {
		if (this.deedsCoolingPerDay <= 0.0 || standing.deeds() == 0.0 && standing.floor() <= 0.0 || standing.lastVisitDay() < 0L) {
			return standing;
		}

		long away = today - standing.lastVisitDay() - this.awayGraceDays;
		if (away <= 0L) {
			return standing;
		}

		double lost = away * this.deedsCoolingPerDay;
		double deeds = standing.deeds() > 0.0 ? Math.max(0.0, standing.deeds() - lost) : Math.min(0.0, standing.deeds() + lost);
		// Counted up to today: working it out again the same day changes nothing.
		return new Standing(standing.name(), deeds, standing.bonds(), standing.bondsDay(), standing.step(), today - this.awayGraceDays,
			Math.max(0.0, standing.floor() - lost));
	}

	/** The standing after the player was at the village on the given day: what faded while away has faded, and the count starts again. */
	public Standing visited(Standing standing, long today) {
		Standing now = this.faded(standing, today);
		return now.lastVisitDay() == today ? now : new Standing(now.name(), now.deeds(), now.bonds(), now.bondsDay(), now.step(), today, now.floor());
	}

	/** The standing with deeds added (or taken, if negative), within {@link #DEEDS_FLOOR} and deeds_cap. */
	public Standing deed(Standing standing, double amount) {
		return standing.withDeeds(Math.clamp(standing.deeds() + amount, DEEDS_FLOOR, this.deedsCap));
	}

	/** The deeds a player starts with for the trades made with the village before it kept standings. */
	public double patronDeeds(int trades) {
		return this.patronTradesPerDeed <= 0 ? 0.0 : Math.min(this.patronDeedsCap, Math.floor((double) Math.max(0, trades) / this.patronTradesPerDeed));
	}
}
