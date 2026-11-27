package com.vvvlg.fairtrade.client.laws;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.resources.Identifier;

/**
 * The cracks drawn over a cracked bell (see {@link com.vvvlg.fairtrade.laws.CrackedBell}): a texture of the bell's own
 * layout, clear but for the cracks, drawn on the bell body a second time. On the bell's render state, whether to.
 */
public interface CrackedBellLook {
	Identifier CRACKS = FairTrade.id("textures/entity/bell_cracks.png");

	boolean fairtrade$cracked();

	void fairtrade$setCracked(boolean cracked);
}
