package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * How a village's union changes, without the world: grievances add up and fade, a rally is planned against the player
 * the village holds most against, and it ends one of three ways. Rallies ignored often enough end in a boycott.
 */
public final class UnionMath {
	/** Grievance points are capped, so a player who did a lot can still make up for it. */
	public static final int MAX_POINTS = 100;
	/** The placard picture with the culprit's face on it. */
	public static final String CULPRIT_PICTURE = "culprit";
	/** Placard pictures that go with any rally: an emerald going down (against the markups) and a fist. */
	public static final List<String> SLOGANS = List.of("emerald", "fist");
	/** About how many rallying villagers carry the culprit's face. */
	private static final int FACE_PERCENT = 20;

	private UnionMath() {
	}

	/** How a rally ended. */
	public enum Outcome {
		/** The player put right what the villagers demanded: all is forgiven. */
		MET,
		/** Somebody paid the union off: half the grievance is forgiven. */
		PAID,
		/** The working day ended with nothing done: one more rally ignored. */
		IGNORED,
		/** Called off by an operator: nothing changes. */
		CALLED_OFF
	}

	/** The player gave the village offence today. */
	public static UnionState offend(UnionState state, UUID player, String name, UnionState.Reason reason, int points, long today) {
		if (points <= 0) {
			return state;
		}

		UnionState.Grievance old = state.grievance(player);
		Set<UnionState.Reason> reasons = EnumSet.of(reason);
		reasons.addAll(old.reasons());
		return state.withGrievance(player, new UnionState.Grievance(name, Math.min(MAX_POINTS, old.points() + points), reasons, today, old.ignored(),
			old.boycottUntil()));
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
		for (Map.Entry<UUID, UnionState.Grievance> entry : state.grievances().entrySet()) {
			UnionState.Grievance g = entry.getValue();
			long quietDays = Math.max(0L, today - Math.max(state.day(), g.lastDay()));
			int points = (int) Math.max(0L, g.points() - quietDays * Math.max(0, config.forgivePerDay));
			int ignored = g.ignored();
			long boycottUntil = g.boycottUntil();
			if (boycottUntil > 0L && today >= boycottUntil) {
				points /= 2;
				ignored = 0;
				boycottUntil = 0L;
			}

			Set<UnionState.Reason> reasons = points > 0 ? g.reasons() : Set.of();
			UnionState.Grievance faded = new UnionState.Grievance(g.name(), points, reasons, g.lastDay(), ignored, boycottUntil);
			if (!faded.isEmpty()) {
				grievances.put(entry.getKey(), faded);
			}
		}

		// A planned rally against a player the village no longer holds enough against is off.
		Optional<UnionState.Rally> rally = state.rally()
			.filter(r -> r.active() || grievances.getOrDefault(r.culprit(), UnionState.Grievance.NONE).points() >= config.threshold);
		return new UnionState(today, grievances, rally, state.nextRallyDay());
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
			if (g.points() > most && !g.boycotted(today)) {
				worst = entry.getKey();
				most = g.points();
			}
		}

		return Optional.ofNullable(worst);
	}

	/** Plans a rally against the player for tomorrow, demanding they put right what the village holds against them. */
	public static UnionState plan(UnionState state, UUID culprit, long today) {
		UnionState.Grievance g = state.grievance(culprit);
		return state.withRally(Optional.of(new UnionState.Rally(culprit, g.name(), g.reasons(), today + 1, false, Optional.empty())));
	}

	/** Ends the rally (planned or going on) and starts the break before the next one. */
	public static UnionState end(UnionState state, Outcome outcome, long today, FairTradeConfig.Rallies config) {
		Optional<UnionState.Rally> rally = state.rally();
		if (rally.isEmpty()) {
			return state;
		}

		UUID culprit = rally.get().culprit();
		UnionState.Grievance g = state.grievance(culprit);
		UnionState.Grievance after = switch (outcome) {
			case MET -> new UnionState.Grievance(g.name(), 0, Set.of(), g.lastDay(), 0, 0L);
			case PAID -> new UnionState.Grievance(g.name(), g.points() / 2, g.points() / 2 > 0 ? g.reasons() : Set.of(), g.lastDay(), g.ignored(),
				g.boycottUntil());
			case IGNORED -> {
				int ignored = g.ignored() + 1;
				if (ignored >= Math.max(1, config.boycottAfter) && config.boycottDays > 0) {
					// The rest of today and boycott_days more.
					yield new UnionState.Grievance(g.name(), g.points(), g.reasons(), g.lastDay(), ignored, today + 1 + config.boycottDays);
				}

				yield new UnionState.Grievance(g.name(), g.points(), g.reasons(), g.lastDay(), ignored, g.boycottUntil());
			}
			case CALLED_OFF -> g;
		};

		UnionState ended = state.withGrievance(culprit, after).withRally(Optional.empty());
		return new UnionState(ended.day(), ended.grievances(), Optional.empty(), today + Math.max(1, config.cooldownDays));
	}

	/**
	 * The player put right what the villagers held against them while under a boycott, or without a rally: all is
	 * forgiven too.
	 */
	public static UnionState forgive(UnionState state, UUID player) {
		UnionState.Grievance g = state.grievance(player);
		UnionState forgiven = state.withGrievance(player, new UnionState.Grievance(g.name(), 0, Set.of(), g.lastDay(), 0, 0L));
		return forgiven.rally().filter(r -> r.culprit().equals(player) && !r.active()).isPresent() ? forgiven.withRally(Optional.empty()) : forgiven;
	}

	/** Days of boycott left for the player, counting today; 0 without one. */
	public static long boycottDaysLeft(UnionState state, UUID player, long today) {
		long until = state.grievance(player).boycottUntil();
		return until > today ? until - today : 0L;
	}

	/**
	 * What a rallying villager's placard shows, the same for the villager all rally long: about one in five carries the
	 * culprit's face (when it can be shown), the rest one of the demands or a general slogan. The item model picks the
	 * board's picture by this name.
	 */
	public static String placardPicture(UUID villager, Set<UnionState.Reason> demands, boolean face) {
		// Mixed, so villagers with ids close together don't all pick alike.
		long bits = villager.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ villager.getLeastSignificantBits();
		int roll = (int) ((bits >>> 33) % 100);
		if (face && roll < FACE_PERCENT) {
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
