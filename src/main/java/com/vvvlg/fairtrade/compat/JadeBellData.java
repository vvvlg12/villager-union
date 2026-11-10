package com.vvvlg.fairtrade.compat;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.trust.VillageTrust;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/**
 * Jade integration, server side, for a village's bell: what the village thinks of the player who looks at it. Jade asks
 * for each viewer on their own, so nobody is told another player's standing. Only loaded when Jade is installed.
 */
public final class JadeBellData implements IServerDataProvider<BlockAccessor> {
	public static final JadeBellData INSTANCE = new JadeBellData();
	public static final Identifier UID = FairTrade.id("bell");

	private JadeBellData() {
	}

	@Override
	public void appendServerData(CompoundTag data, BlockAccessor accessor) {
		if (!ConfigManager.get().enabled || !(accessor.getLevel() instanceof ServerLevel level) || !(accessor.getBlockEntity() instanceof BellBlockEntity)) {
			return;
		}

		VillageTrust.describe(data, level, accessor.getPosition(), accessor.getPlayer());
	}

	@Override
	public Identifier getUid() {
		return UID;
	}
}
