package com.vvvlg.fairtrade.client;

import net.fabricmc.api.ClientModInitializer;

public class FairTradeClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		TradeStatusBadge.register();
	}
}
