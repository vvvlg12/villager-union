package com.vvvlg.fairtrade.neoforge.client;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.neoforged.neoforge.client.network.ClientPacketDistributor;

public final class NeoForgeClientPlatform implements ClientPlatform {
	@Override
	public boolean canSend(CustomPacketPayload.Type<?> type) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();
		return connection != null && connection.hasChannel(type);
	}

	@Override
	public void send(CustomPacketPayload payload) {
		ClientPacketDistributor.sendToServer(payload);
	}
}
