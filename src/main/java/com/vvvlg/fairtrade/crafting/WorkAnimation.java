package com.vvvlg.fairtrade.crafting;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * The blow of a villager's handwork (a hammer on the anvil, a knife on the log), sent to clients as an entity event:
 * with the mod, the villager's crossed arms go up and down; clients without it ignore an event they don't know.
 */
public final class WorkAnimation {
	/** Not one of vanilla's villager events (love, anger, happiness, splash). */
	public static final byte BLOW = 101;
	/** Ticks the arms take to go up and down again. */
	public static final int BLOW_TICKS = 8;

	private WorkAnimation() {
	}

	public static void swing(ServerLevel level, Villager villager) {
		level.broadcastEntityEvent(villager, BLOW);
	}
}
