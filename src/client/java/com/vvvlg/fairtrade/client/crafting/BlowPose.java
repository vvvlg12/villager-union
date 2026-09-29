package com.vvvlg.fairtrade.client.crafting;

/** A villager's render state carrying how far its arms are up for a blow at its work (added by a mixin). */
public interface BlowPose {
	float fairtrade$lift();

	void fairtrade$setLift(float lift);
}
