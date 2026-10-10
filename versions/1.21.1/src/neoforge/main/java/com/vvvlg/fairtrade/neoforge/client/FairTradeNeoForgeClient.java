package com.vvvlg.fairtrade.neoforge.client;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.FairTradeClient;
import com.vvvlg.fairtrade.neoforge.ClientBridge;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The client side of the mod on NeoForge for 1.21.1: payload receivers and the tick; no key bindings, HUD, level
 * drawing or settings screen (the 1.21.1 build has none of them, see FairTradeClient).
 */
@Mod(value = FairTrade.MOD_ID, dist = Dist.CLIENT)
public final class FairTradeNeoForgeClient {
	public FairTradeNeoForgeClient() {
		FairTradeClient.HANDLERS.forEach(FairTradeNeoForgeClient::register);
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> FairTradeClient.tick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> FairTradeClient.disconnected());
	}

	private static <T extends CustomPacketPayload> void register(FairTradeClient.Handler<T> handler) {
		ClientBridge.register(handler.type(), handler.handle());
	}
}
