package com.vvvlg.fairtrade.client.compat;

import com.vvvlg.fairtrade.compat.JadeBellData;
import com.vvvlg.fairtrade.compat.JadeVillagerData;

import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Jade plugin: looking at a villager shows its trading state, shop tier, price change and fatigue, and looking at a
 * village's bell what the village thinks of you. Loaded by Jade
 * through the "jade" entrypoint on both sides; registerClient only runs on the client.
 */
@WailaPlugin
public class JadePlugin implements IWailaPlugin {
	@Override
	public void register(IWailaCommonRegistration registration) {
		registration.registerEntityDataProvider(JadeVillagerData.INSTANCE, Villager.class);
		registration.registerBlockDataProvider(JadeBellData.INSTANCE, BellBlockEntity.class);
	}

	@Override
	public void registerClient(IWailaClientRegistration registration) {
		registration.addConfig(JadeVillagerData.UID, true);
		registration.addConfig(JadeVillagerData.AFFINITY_UID, true);
		registration.registerEntityComponent(JadeVillagerTooltip.INSTANCE, Villager.class);
		registration.addConfig(JadeBellData.UID, true);
		registration.registerBlockComponent(JadeBellTooltip.INSTANCE, BellBlock.class);
	}
}
