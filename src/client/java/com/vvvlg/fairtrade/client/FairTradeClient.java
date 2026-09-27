package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;
import com.vvvlg.fairtrade.network.OpenConfigPayload;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

public class FairTradeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		TradeStatusBadge.register();
		ClientPlayNetworking.registerGlobalReceiver(MarketBoardPayload.TYPE,
			(payload, context) -> context.client().gui.setScreen(new MarketBoardScreen(payload)));
		ClientPlayNetworking.registerGlobalReceiver(LawsScreenPayload.TYPE,
			(payload, context) -> context.client().gui.setScreen(new LawsScreen(payload,
				context.client().gui.screen() instanceof LawsScreen open && open.showsCouncilOf(payload))));
		ClientPlayNetworking.registerGlobalReceiver(OpenConfigPayload.TYPE,
			(payload, context) -> context.client().gui.setScreen(new ConfigScreen(null)));
	}
}
