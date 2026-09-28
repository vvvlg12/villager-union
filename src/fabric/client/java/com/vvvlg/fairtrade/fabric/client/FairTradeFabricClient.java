package com.vvvlg.fairtrade.fabric.client;

import com.vvvlg.fairtrade.client.FairTradeClient;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client side of the mod on Fabric. */
public final class FairTradeFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		FairTradeClient.HANDLERS.forEach(FairTradeFabricClient::register);
	}

	private static <T extends CustomPacketPayload> void register(FairTradeClient.Handler<T> handler) {
		ClientPlayNetworking.registerGlobalReceiver(handler.type(), (payload, context) -> handler.handle().accept(payload));
	}
}
