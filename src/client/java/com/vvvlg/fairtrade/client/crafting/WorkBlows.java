package com.vvvlg.fairtrade.client.crafting;

import com.vvvlg.fairtrade.crafting.WorkAnimation;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.npc.villager.Villager;

/** When each villager last struck a blow at its work, so its arms can go up and down (see {@link WorkAnimation}). */
public final class WorkBlows {
	private static final Map<Villager, Integer> LAST_BLOW = new WeakHashMap<>();

	private WorkBlows() {
	}

	public static void blow(Villager villager) {
		LAST_BLOW.put(villager, villager.tickCount);
	}

	/** How far the arms are up, 0 to 1 and back, for a blow struck lately; 0 for none. */
	public static float lift(Villager villager, float partialTicks) {
		Integer struck = LAST_BLOW.get(villager);
		if (struck == null) {
			return 0.0F;
		}

		float progress = (villager.tickCount - struck + partialTicks) / WorkAnimation.BLOW_TICKS;
		return progress >= 0.0F && progress < 1.0F ? Mth.sin(progress * Mth.PI) : 0.0F;
	}
}
