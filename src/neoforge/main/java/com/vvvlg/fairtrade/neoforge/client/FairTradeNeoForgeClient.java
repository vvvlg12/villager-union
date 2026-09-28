package com.vvvlg.fairtrade.neoforge.client;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.FairTradeClient;
import com.vvvlg.fairtrade.client.config.ConfigScreen;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** The client side of the mod on NeoForge. */
@Mod(value = FairTrade.MOD_ID, dist = Dist.CLIENT)
public final class FairTradeNeoForgeClient {
	public FairTradeNeoForgeClient(IEventBus modBus, ModContainer container) {
		modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> FairTradeClient.HANDLERS.forEach(handler -> register(event, handler)));
		// The Config button in the mod list opens the settings screen.
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigScreen(parent));
	}

	private static <T extends CustomPacketPayload> void register(RegisterClientPayloadHandlersEvent event, FairTradeClient.Handler<T> handler) {
		event.register(handler.type(), (payload, context) -> handler.handle().accept(payload));
	}
}
