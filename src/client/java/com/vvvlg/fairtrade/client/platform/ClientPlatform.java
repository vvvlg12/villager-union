package com.vvvlg.fairtrade.client.platform;

import com.vvvlg.fairtrade.platform.Platform;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** What the client side of the mod needs from the mod loader; see {@link Platform}. */
public interface ClientPlatform {
	ClientPlatform INSTANCE = Platform.load(ClientPlatform.class);

	/** The server has the mod and takes payloads of this type. */
	boolean canSend(CustomPacketPayload.Type<?> type);

	void send(CustomPacketPayload payload);
}
