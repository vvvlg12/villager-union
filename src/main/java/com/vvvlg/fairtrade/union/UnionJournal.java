package com.vvvlg.fairtrade.union;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.StringRepresentable;

/**
 * What happened between a village and one player over the last {@link #DAYS} in-game days, oldest first: each offence
 * and how many points it cost, the grudge fading, rallies, petitions, boycotts, forgiveness. Kept at the bell (in
 * {@link UnionState}) for the union tablet's detail page. The same thing again the same day, right after itself, is
 * one entry with a count; the journal keeps at most {@link #MAX_ENTRIES}, the newest.
 *
 * @param entries  oldest first
 */
public record UnionJournal(List<Entry> entries) {
	/** Days kept: two weeks. */
	public static final int DAYS = 14;
	/** Entries kept for a player at most: the oldest go first. */
	public static final int MAX_ENTRIES = 64;
	/** Ticks in a day: an entry's time of day is below this. */
	public static final int DAY_TICKS = 24000;
	public static final UnionJournal EMPTY = new UnionJournal(List.of());

	public static final Codec<UnionJournal> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Entry.CODEC.listOf().optionalFieldOf("entries", List.of()).forGetter(UnionJournal::entries)
	).apply(i, (format, entries) -> new UnionJournal(entries)));

	public UnionJournal {
		entries = List.copyOf(entries.size() > MAX_ENTRIES ? entries.subList(entries.size() - MAX_ENTRIES, entries.size()) : entries);
	}

	/** What an entry is about. */
	public enum Kind implements StringRepresentable {
		/** Traded with a villager locked up in a cell. */
		CELLS("cells"),
		/** Traded with a villager kept in a boat. */
		BOATS("boats"),
		/** A schedule worked a villager into sick leave. */
		OVERWORK("overwork"),
		/** Killed a villager. */
		KILLING("killing"),
		/** A child locked up near the player. */
		CHILDREN("children"),
		/** Hit a villager. */
		HIT("hit"),
		/** Broke a villager's bed or workstation. */
		HOMES("homes"),
		/** A quiet day: the grudge faded a little. */
		DECAY("decay"),
		/** The villagers rallied against the player. */
		RALLY_STARTED("rally_started"),
		/** The rally ended: the demands were met. */
		RALLY_MET("rally_met"),
		/** The rally ended: the picketers broke the prisoner out themselves. */
		RALLY_FREED("rally_freed"),
		/** The rally ended: somebody paid the union off. */
		RALLY_PAID("rally_paid"),
		/** The rally ended with the working day, nothing done. */
		RALLY_IGNORED("rally_ignored"),
		/** The petition signed and the promise kept: all forgiven. */
		PROMISE_KEPT("promise_kept"),
		/** The petition signed, then new offence: the rally comes at once. */
		PROMISE_BROKEN("promise_broken"),
		/** The villagers handed the player a petition. */
		PETITION_HANDED("petition_handed"),
		/** The player signed it. */
		PETITION_SIGNED("petition_signed"),
		/** The player refused it. */
		PETITION_REFUSED("petition_refused"),
		/** The village stopped trading with the player. */
		BOYCOTT_STARTED("boycott_started"),
		/** The boycott ran out (half the grudge forgiven) or ended early, things put right. */
		BOYCOTT_ENDED("boycott_ended"),
		/** Everything forgiven: put right without a rally, or by an operator. */
		FORGIVEN("forgiven"),
		CURE("cure"),
		/** Villagers woken at night by a singing fish. */
		NOISE("noise");

		public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

		private final String key;

		Kind(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}

		@Override
		public String getSerializedName() {
			return this.key;
		}

		/** An offence: what the player did to the village. */
		public boolean offence() {
			return this.ordinal() <= HOMES.ordinal() || this == CURE || this == NOISE;
		}

		/** The offence of a grievance's cause. */
		public static Kind of(UnionState.Cause cause) {
			return switch (cause) {
				case CELLS -> CELLS;
				case BOATS -> BOATS;
				case OVERWORK -> OVERWORK;
				case KILLING -> KILLING;
				case CHILDREN -> CHILDREN;
				case HIT -> HIT;
				case HOMES -> HOMES;
				case CURE -> CURE;
				case NOISE -> NOISE;
			};
		}
	}

	/**
	 * One thing that happened.
	 *
	 * @param day    the in-game day
	 * @param tick   the time of day, 0 to {@link #DAY_TICKS}; of the last time, for entries counted together
	 * @param kind   what happened
	 * @param who    whom it was about: a villager's profession ("minecraft:librarian"), {@link #CHILD}, or nobody ("")
	 * @param count  how many times, in a row the same day
	 * @param delta  how the points held against the player changed, all of them together (more: worse)
	 * @param after  the points held against the player afterwards
	 */
	public record Entry(long day, int tick, Kind kind, String who, int count, int delta, int after) {
		/** {@link #who} for a child. */
		public static final String CHILD = "child";

		public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("day").forGetter(Entry::day),
			Codec.INT.optionalFieldOf("tick", 0).forGetter(Entry::tick),
			Kind.CODEC.fieldOf("kind").forGetter(Entry::kind),
			Codec.STRING.optionalFieldOf("who", "").forGetter(Entry::who),
			Codec.INT.optionalFieldOf("count", 1).forGetter(Entry::count),
			Codec.INT.optionalFieldOf("delta", 0).forGetter(Entry::delta),
			Codec.INT.optionalFieldOf("after", 0).forGetter(Entry::after)
		).apply(i, Entry::new));

		public Entry {
			tick = Math.clamp(tick, 0, DAY_TICKS - 1);
			count = Math.max(1, count);
			after = Math.max(0, after);
		}

		/** Once, at that time of the day. */
		public static Entry of(long day, int tick, Kind kind, String who, int delta, int after) {
			return new Entry(day, tick, kind, who, 1, delta, after);
		}

		/** The game time it happened (the last time, for entries counted together). */
		public long time() {
			return this.day * DAY_TICKS + this.tick;
		}

		/** The points held against the player before it. */
		public int before() {
			return Math.max(0, this.after - this.delta);
		}

		/** The same thing, the same day, about the same villager: counted together when one comes right after the other. */
		public boolean sameAs(Entry other) {
			return this.day == other.day && this.kind == other.kind && this.who.equals(other.who);
		}
	}

	public boolean isEmpty() {
		return this.entries.isEmpty();
	}

	/** The newest entry, if any. */
	public Entry last() {
		return this.entries.getLast();
	}

	/**
	 * With the entry written in: counted together with the last one if it is the same thing the same day (the count and
	 * the change add up, the time and the points afterwards are the new one's); then the oldest dropped over {@link
	 * #MAX_ENTRIES}.
	 */
	public UnionJournal add(Entry entry) {
		List<Entry> entries = new ArrayList<>(this.entries);
		if (!entries.isEmpty() && entries.getLast().sameAs(entry)) {
			Entry last = entries.removeLast();
			entries.add(new Entry(entry.day(), entry.tick(), entry.kind(), entry.who(), last.count() + entry.count(), last.delta() + entry.delta(),
				entry.after()));
		} else {
			entries.add(entry);
		}

		return new UnionJournal(entries);
	}

	/** Only the days of the window that ends today: the {@link #DAYS} days up to it. */
	public UnionJournal since(long today) {
		long first = firstDay(today);
		if (this.entries.isEmpty() || this.entries.getFirst().day() >= first) {
			return this;
		}

		return new UnionJournal(this.entries.stream().filter(entry -> entry.day() >= first).toList());
	}

	/** The same, every day moved by shift (see {@link UnionMath#setBack}); what would fall before day 0 is dropped. */
	public UnionJournal moved(long shift) {
		return new UnionJournal(this.entries.stream().filter(entry -> entry.day() + shift >= 0L)
			.map(entry -> new Entry(entry.day() + shift, entry.tick(), entry.kind(), entry.who(), entry.count(), entry.delta(), entry.after())).toList());
	}

	/** The first day of the window that ends today. */
	public static long firstDay(long today) {
		return today - DAYS + 1;
	}
}
