package com.vvvlg.fairtrade.fabric.client;

import com.vvvlg.fairtrade.client.FairTradeClient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The client side of the mod on Fabric for 1.21.1: payload receivers and the tick; no key bindings, HUD or level
 * drawing (the 1.21.1 build has no ghost, see FairTradeClient).
 */
public final class FairTradeFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		FairTradeClient.HANDLERS.forEach(FairTradeFabricClient::register);
		ClientTickEvents.START_CLIENT_TICK.register(FairTradeClient::tick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> FairTradeClient.disconnected());
	}

	private static <T extends CustomPacketPayload> void register(FairTradeClient.Handler<T> handler) {
		ClientPlayNetworking.registerGlobalReceiver(handler.type(), (payload, context) -> handler.handle().accept(payload));
	}
}
