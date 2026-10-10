package com.vvvlg.fairtrade.trader;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;

/**
 * What vanilla's discounts for a player at a villager come from, to show them one by one (see
 * {@link com.vvvlg.fairtrade.core.PriceFloor#breakdown}).
 *
 * @param reputation      the villager's reputation of the player, everything together
 * @param cured           the part of it for curing the villager from a zombie (the major positive gossip)
 * @param heroAmplifier   the player's Hero of the Village level, from 0; -1 without the effect
 */
public record VanillaDiscounts(int reputation, int cured, int heroAmplifier) {
	public static VanillaDiscounts of(Villager villager, Player player) {
		MobEffectInstance hero = player.getEffect(MobEffects.HERO_OF_THE_VILLAGE);
		return new VanillaDiscounts(villager.getPlayerReputation(player),
			villager.getGossips().getReputation(player.getUUID(), type -> type == GossipType.MAJOR_POSITIVE),
			hero != null ? hero.getAmplifier() : -1);
	}
}
