package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.network.BlueprintPlanPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.LedgerBookPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;
import com.vvvlg.fairtrade.network.OpenConfigPayload;
import com.vvvlg.fairtrade.network.TraderStatusPayload;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client side of the mod: what it does with each payload from the server. The mod loaders register these. */
public final class FairTradeClient {
	public static final List<Handler<?>> HANDLERS = List.of(
		new Handler<>(TraderStatusPayload.TYPE, TradeStatusBadge::receive),
		new Handler<>(MarketBoardPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new MarketBoardScreen(payload))),
		new Handler<>(LawsScreenPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new LawsScreen(payload,
			Minecraft.getInstance().gui.screen() instanceof LawsScreen open && open.showsCouncilOf(payload)))),
		new Handler<>(OpenConfigPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new ConfigScreen(null))),
		new Handler<>(LedgerBookPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new LedgerBookScreen(payload))),
		new Handler<>(BlueprintPlanPayload.TYPE, payload -> {
			if (Minecraft.getInstance().gui.screen() instanceof LedgerBookScreen book) {
				book.acceptPlan(payload);
			}
		})
	);

	private FairTradeClient() {
	}

	/** @param handle  runs on the client thread */
	public record Handler<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, Consumer<T> handle) {
	}
}
