package com.vvvlg.fairtrade.client.compat;

import com.vvvlg.fairtrade.compat.JadeVillagerData;

import net.minecraft.world.entity.npc.villager.Villager;

import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade plugin: looking at a villager shows its trading state, shop tier, price change and fatigue. Loaded by Jade
 * through the "jade" entrypoint on both sides; registerClient only runs on the client.
 */
@WailaPlugin
public class JadePlugin implements IWailaPlugin {
	@Override
	public void register(IWailaCommonRegistration registration) {
		registration.registerEntityDataProvider(JadeVillagerData.INSTANCE, Villager.class);
	}

	@Override
	public void registerClient(IWailaClientRegistration registration) {
		registration.addConfig(JadeVillagerData.UID, true);
		registration.addConfig(JadeVillagerData.AFFINITY_UID, true);
		registration.registerEntityComponent(JadeVillagerTooltip.INSTANCE, Villager.class);
	}
}
