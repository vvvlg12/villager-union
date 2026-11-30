package com.vvvlg.fairtrade.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;

/**
 * The village elder: the most experienced working villager of a bell, chosen so the same one comes out every time.
 */
public final class ElderMath {
	private ElderMath() {
	}

	/**
	 * A villager that may be elder: grown up, with a profession (no nitwit), not hired away.
	 *
	 * @param id          the villager
	 * @param level       its villager level, 1 to 5
	 * @param experience  its trading experience
	 */
	public record Candidate(UUID id, int level, int experience) {
	}

	/**
	 * The elder a village keeps.
	 *
	 * @param id     the villager
	 * @param name   what to call it while it is not loaded: its name, or its profession's translation key
	 * @param since  the day it became elder
	 * @param seen   the last day it was seen among the village's loaded villagers
	 */
	public record Elder(UUID id, String name, long since, long seen) {
		public static final Codec<Elder> CODEC = RecordCodecBuilder.create(i -> i.group(
			DataFormat.field(),
			UUIDUtil.CODEC.fieldOf("id").forGetter(Elder::id),
			Codec.STRING.optionalFieldOf("name", "").forGetter(Elder::name),
			Codec.LONG.optionalFieldOf("since", 0L).forGetter(Elder::since),
			Codec.LONG.optionalFieldOf("seen", 0L).forGetter(Elder::seen)
		).apply(i, (format, id, name, since, seen) -> new Elder(id, name, since, seen)));

		public Elder seenOn(long day, String name) {
			return day == this.seen && name.equals(this.name) ? this : new Elder(this.id, name, this.since, day);
		}
	}

	/** The highest villager level, then the most experience, then the lowest id: the same one for the same village. */
	public static Optional<UUID> choose(List<Candidate> candidates) {
		return candidates.stream()
			.max(Comparator.comparingInt(Candidate::level).thenComparingInt(Candidate::experience).thenComparing(Candidate::id, Comparator.reverseOrder()))
			.map(Candidate::id);
	}

	/**
	 * Whether an elder not seen among the village's loaded villagers is replaced: after absent_days days of others seen
	 * without it. One loaded somewhere else, alive but no longer fit (hired, without its job), is replaced at once by the
	 * caller.
	 */
	public static boolean lapsed(Elder elder, long today, int absentDays) {
		return today - elder.seen() >= Math.max(1, absentDays);
	}
}
