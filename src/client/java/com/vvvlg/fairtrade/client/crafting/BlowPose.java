package com.vvvlg.fairtrade.client.crafting;

/**
 * A villager's render state carrying how far its arms are up for a blow at its work, and whether it holds a rally's
 * placard up over its head (added by a mixin).
 */
public interface BlowPose {
	float fairtrade$lift();

	void fairtrade$setLift(float lift);

	boolean fairtrade$placard();

	void fairtrade$setPlacard(boolean placard);
}
