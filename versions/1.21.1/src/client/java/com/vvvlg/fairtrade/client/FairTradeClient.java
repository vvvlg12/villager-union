package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.network.BlueprintPlanPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.LedgerBookPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;
import com.vvvlg.fairtrade.network.OpenConfigPayload;
import com.vvvlg.fairtrade.network.OrderFormPayload;
import com.vvvlg.fairtrade.network.OrderQuotePayload;
import com.vvvlg.fairtrade.network.PetitionScreenPayload;
import com.vvvlg.fairtrade.network.PriceBreakdownPayload;
import com.vvvlg.fairtrade.network.SharedGhostPayload;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The client side of the mod on 1.21.1: only the payload receivers, and none of the screens or drawing. The 26.x
 * client draws its screens with GuiGraphicsExtractor and the ghost with the new render pipeline, which 1.21.1 does
 * not have; this build answers a screen with a line in the chat instead (see ARCHITECTURE.md, "1.21.1: what differs
 * and what is off"). The server side of every feature works.
 */
public final class FairTradeClient {
	public static final List<Handler<?>> HANDLERS = List.of(
		new Handler<>(TraderStatusPayload.TYPE, payload -> { }),
		new Handler<>(MarketBoardPayload.TYPE, payload -> unavailable("The market board screen")),
		new Handler<>(LawsScreenPayload.TYPE, payload -> unavailable("The village laws screen")),
		new Handler<>(OpenConfigPayload.TYPE, payload -> unavailable("The settings screen")),
		new Handler<>(LedgerBookPayload.TYPE, payload -> unavailable("The ledger book")),
		new Handler<>(BlueprintPlanPayload.TYPE, payload -> { }),
		new Handler<>(SharedGhostPayload.TYPE, payload -> { }),
		new Handler<>(PetitionScreenPayload.TYPE, payload -> unavailable("The petition screen")),
		new Handler<>(PriceBreakdownPayload.TYPE, payload -> { }),
		new Handler<>(OrderQuotePayload.TYPE, payload -> { }),
		new Handler<>(OrderFormPayload.TYPE, FairTradeClient::orderInChat),
		new Handler<>(UnionTabletPayload.TYPE, FairTradeClient::tabletInChat),
		// Asked for only by the tablet's screen, which this build doesn't have.
		new Handler<>(UnionJournalPayload.TYPE, payload -> { })
	);

	private FairTradeClient() {
	}

	/** Runs at the start of every client tick, before the game handles the mouse and keys. */
	public static void tick(Minecraft minecraft) {
	}

	/** The player left the world or the server. */
	public static void disconnected() {
	}

	/** The union tablet's screen isn't there yet: its lines go to the chat. */
	private static void tabletInChat(UnionTabletPayload payload) {
		var chat = Minecraft.getInstance().gui.getChat();
		chat.addMessage(payload.village());
		payload.notes().forEach(chat::addMessage);
		for (UnionTabletPayload.Resident resident : payload.villagers()) {
			chat.addMessage(Component.empty().append(resident.who()).append(", ")
				.append(Component.translatable("fairtrade.tablet.word." + resident.tiredness().key())));
		}
	}

	/** The order form's screen isn't there yet: what it says goes to the chat. */
	private static void orderInChat(OrderFormPayload payload) {
		var chat = Minecraft.getInstance().gui.getChat();
		chat.addMessage(Component.translatable("fairtrade.order.form.master", payload.master()));
		chat.addMessage(Component.translatable("fairtrade.order.form.goods", payload.goods()));
		chat.addMessage(Component.translatable("fairtrade.order.form.term", payload.days()));
		unavailable("Signing the order form");
	}

	private static void unavailable(String what) {
		Minecraft.getInstance().gui.getChat().addMessage(Component.literal(what + " is not available in the 1.21.1 build yet."));
	}

	/** @param handle  runs on the client thread */
	public record Handler<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, Consumer<T> handle) {
	}
}
