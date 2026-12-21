package com.vvvlg.fairtrade.core;

/**
 * A singing fish's fame: what a song earns it, its rank by the fame it has, and how far its audience comes from (no
 * Minecraft here, so it is tested on its own).
 */
public final class FishFame {
	/** The ranks, from nobody to a legend. */
	public static final int MAX_RANK = 4;

	private FishFame() {
	}

	/**
	 * What a finished song earns: a point for the song, some for each villager who danced to it, more when it was the
	 * hit of the week, three times that on Fish Day.
	 *
	 * @param base      points for any song
	 * @param perDancer points for each dancer
	 * @param dancers   villagers who danced to it
	 * @param hit       the song was the hit of the week
	 * @param hitTimes  what the hit multiplies it by
	 * @param festival  it was Fish Day
	 * @param festTimes what Fish Day multiplies it by
	 */
	public static int gain(int base, int perDancer, int dancers, boolean hit, double hitTimes, boolean festival, double festTimes) {
		double points = base + (double) perDancer * Math.max(0, dancers);
		if (hit) {
			points *= Math.max(1.0, hitTimes);
		}

		if (festival) {
			points *= Math.max(1.0, festTimes);
		}

		return (int) Math.round(points);
	}

	/** A fish's rank by its fame: 0 for nobody, up to {@link #MAX_RANK}; each rank is {@code step} times its square more. */
	public static int rank(int fame, int step) {
		if (step <= 0 || fame <= 0) {
			return 0;
		}

		return Math.min(MAX_RANK, (int) Math.floor(Math.sqrt((double) fame / step)));
	}

	/** The fame a rank starts at. */
	public static int fameFor(int rank, int step) {
		return Math.max(0, rank) * Math.max(0, rank) * Math.max(0, step);
	}

	/** How many times farther than the plain listening radius a fish of this rank draws its audience: 1 for nobody. */
	public static double reach(int rank, double perRank) {
		return 1.0 + Math.max(0, rank) * Math.max(0.0, perRank);
	}
}
