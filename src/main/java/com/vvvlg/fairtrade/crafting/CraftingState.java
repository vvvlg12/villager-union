package com.vvvlg.fairtrade.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What a villager is making to sell again, stored on the villager (and saved with it).
 *
 * @param jobs          sold-out offers it will make again, the first one being made now
 * @param day           the in-game day {@code madeToday} counts
 * @param madeToday     how many times each offer (by index) was made again that day
 * @param worn          offers last made worse than they should be (no grindstone to sharpen the sword), and what
 *                      they were before, to give them back when they are made properly or restocked
 */
public record CraftingState(List<Job> jobs, long day, List<Integer> madeToday, List<Worn> worn) {
	public static final Codec<CraftingState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Job.CODEC.listOf().optionalFieldOf("jobs", List.of()).forGetter(CraftingState::jobs),
		Codec.LONG.fieldOf("day").forGetter(CraftingState::day),
		Codec.INT.listOf().optionalFieldOf("made_today", List.of()).forGetter(CraftingState::madeToday),
		Worn.CODEC.listOf().optionalFieldOf("worn", List.of()).forGetter(CraftingState::worn)
	).apply(i, (format, jobs, day, madeToday, worn) -> new CraftingState(jobs, day, madeToday, worn)));

	public CraftingState {
		jobs = List.copyOf(jobs);
		madeToday = List.copyOf(madeToday);
		worn = List.copyOf(worn);
	}

	public static CraftingState fresh(long day) {
		return new CraftingState(List.of(), day, List.of(), List.of());
	}

	/**
	 * One offer to make again.
	 *
	 * @param offer     index of the offer among the villager's offers
	 * @param progress  ticks of work done on it
	 * @param duration  ticks of work it takes
	 */
	public record Job(int offer, int progress, int duration) {
		public static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("offer").forGetter(Job::offer),
			Codec.INT.fieldOf("progress").forGetter(Job::progress),
			Codec.INT.fieldOf("duration").forGetter(Job::duration)
		).apply(i, Job::new));

		public int ticksLeft() {
			return Math.max(0, this.duration - this.progress);
		}
	}

	/**
	 * An offer made worse, and what its goods were before.
	 *
	 * @param offer     index of the offer among the villager's offers
	 * @param count     how many it gave
	 * @param damage    the damage its goods had
	 * @param loreLines the lines of description they had (the made-worse ones are added after them)
	 */
	public record Worn(int offer, int count, int damage, int loreLines) {
		public static final Codec<Worn> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("offer").forGetter(Worn::offer),
			Codec.INT.fieldOf("count").forGetter(Worn::count),
			Codec.INT.fieldOf("damage").forGetter(Worn::damage),
			Codec.INT.fieldOf("lore_lines").forGetter(Worn::loreLines)
		).apply(i, Worn::new));
	}

	/** The same state on another day: nothing made yet that day, the jobs go on. */
	public CraftingState on(long today) {
		return today == this.day ? this : new CraftingState(this.jobs, today, List.of(), this.worn);
	}

	public boolean making(int offer) {
		return this.jobs.stream().anyMatch(job -> job.offer() == offer);
	}

	public int madeToday(int offer) {
		return offer < this.madeToday.size() ? this.madeToday.get(offer) : 0;
	}

	public CraftingState withJob(Job job) {
		List<Job> list = new ArrayList<>(this.jobs);
		list.add(job);
		return new CraftingState(list, this.day, this.madeToday, this.worn);
	}

	public CraftingState withJobs(List<Job> list) {
		return new CraftingState(list, this.day, this.madeToday, this.worn);
	}

	/** One more of this offer made today. */
	public CraftingState made(int offer) {
		List<Integer> counts = new ArrayList<>(this.madeToday);
		while (counts.size() <= offer) {
			counts.add(0);
		}

		counts.set(offer, counts.get(offer) + 1);
		return new CraftingState(this.jobs, this.day, counts, this.worn);
	}

	public Optional<Worn> worn(int offer) {
		return this.worn.stream().filter(worn -> worn.offer() == offer).findFirst();
	}

	/** The offer made worse, remembering what it was (kept from the first time if it is worse already). */
	public CraftingState withWorn(Worn worn) {
		if (this.worn(worn.offer()).isPresent()) {
			return this;
		}

		List<Worn> list = new ArrayList<>(this.worn);
		list.add(worn);
		return new CraftingState(this.jobs, this.day, this.madeToday, list);
	}

	public CraftingState withoutWorn(int offer) {
		List<Worn> list = new ArrayList<>(this.worn);
		list.removeIf(worn -> worn.offer() == offer);
		return new CraftingState(this.jobs, this.day, this.madeToday, list);
	}
}
