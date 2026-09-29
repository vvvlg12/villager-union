package com.vvvlg.fairtrade.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.DataFormat;

import java.util.ArrayList;
import java.util.List;

/**
 * What a villager is making to sell again, stored on the villager (and saved with it).
 *
 * @param jobs          sold-out offers it will make again, the first one being made now
 * @param day           the in-game day {@code madeToday} counts
 * @param madeToday     how many times each offer (by index) was made again that day
 */
public record CraftingState(List<Job> jobs, long day, List<Integer> madeToday) {
	public static final Codec<CraftingState> CODEC = RecordCodecBuilder.create(i -> i.group(
		DataFormat.field(),
		Job.CODEC.listOf().optionalFieldOf("jobs", List.of()).forGetter(CraftingState::jobs),
		Codec.LONG.fieldOf("day").forGetter(CraftingState::day),
		Codec.INT.listOf().optionalFieldOf("made_today", List.of()).forGetter(CraftingState::madeToday)
	).apply(i, (format, jobs, day, madeToday) -> new CraftingState(jobs, day, madeToday)));

	public CraftingState {
		jobs = List.copyOf(jobs);
		madeToday = List.copyOf(madeToday);
	}

	public static CraftingState fresh(long day) {
		return new CraftingState(List.of(), day, List.of());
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

	/** The same state on another day: nothing made yet that day, the jobs go on. */
	public CraftingState on(long today) {
		return today == this.day ? this : new CraftingState(this.jobs, today, List.of());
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
		return new CraftingState(list, this.day, this.madeToday);
	}

	public CraftingState withJobs(List<Job> list) {
		return new CraftingState(list, this.day, this.madeToday);
	}

	/** One more of this offer made today. */
	public CraftingState made(int offer) {
		List<Integer> counts = new ArrayList<>(this.madeToday);
		while (counts.size() <= offer) {
			counts.add(0);
		}

		counts.set(offer, counts.get(offer) + 1);
		return new CraftingState(this.jobs, this.day, counts);
	}
}
