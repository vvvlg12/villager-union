package com.vvvlg.fairtrade.laws;

import org.jspecify.annotations.Nullable;

/**
 * A bell put back up after its village's bell was taken down (see {@link BellMemory}): it looks cracked, so the old
 * village bell can be told from a new one. Kept on the bell block entity by a mixin, saved with it and sent to the
 * clients with its update (key {@value #KEY}), for the renderer to draw the cracks.
 */
public interface CrackedBell {
	String KEY = "fairtrade_cracked";

	boolean fairtrade$cracked();

	void fairtrade$setCracked(boolean cracked);

	/** This block entity is a cracked bell. */
	static boolean is(@Nullable Object blockEntity) {
		return blockEntity instanceof CrackedBell bell && bell.fairtrade$cracked();
	}
}
