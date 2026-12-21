package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.blueprint.BlueprintBuilder;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.blueprint.SharedGhosts;
import com.vvvlg.fairtrade.fish.SongSheet;
import com.vvvlg.fairtrade.calendar.Calendars;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.repair.Repairs;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.union.Petitions;
import com.vvvlg.fairtrade.content.TabletFitting;
import com.vvvlg.fairtrade.union.UnionTablet;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/**
 * Every payload of the mod, for the mod loaders to register. They are only sent to clients that announced support,
 * so registering them never locks vanilla clients out. The client handles its own in {@code FairTradeClient}.
 */
public final class FairTradeNetwork {
	public static final List<ToClient<?>> TO_CLIENT = List.of(
		new ToClient<>(TraderStatusPayload.TYPE, TraderStatusPayload.CODEC),
		new ToClient<>(MarketBoardPayload.TYPE, MarketBoardPayload.CODEC),
		new ToClient<>(LawsScreenPayload.TYPE, LawsScreenPayload.CODEC),
		new ToClient<>(OpenConfigPayload.TYPE, OpenConfigPayload.CODEC),
		new ToClient<>(OpenComposerPayload.TYPE, OpenComposerPayload.CODEC),
		new ToClient<>(ChessPayload.TYPE, ChessPayload.CODEC),
		new ToClient<>(LedgerBookPayload.TYPE, LedgerBookPayload.CODEC),
		new ToClient<>(BlueprintPlanPayload.TYPE, BlueprintPlanPayload.CODEC),
		new ToClient<>(SharedGhostPayload.TYPE, SharedGhostPayload.CODEC),
		new ToClient<>(SelectionFramePayload.TYPE, SelectionFramePayload.CODEC),
		new ToClient<>(PetitionScreenPayload.TYPE, PetitionScreenPayload.CODEC),
		new ToClient<>(PriceBreakdownPayload.TYPE, PriceBreakdownPayload.CODEC),
		new ToClient<>(OrderQuotePayload.TYPE, OrderQuotePayload.CODEC),
		new ToClient<>(OrderFormPayload.TYPE, OrderFormPayload.CODEC),
		new ToClient<>(RepairFormPayload.TYPE, RepairFormPayload.CODEC),
		new ToClient<>(UnionTabletPayload.TYPE, UnionTabletPayload.CODEC),
		new ToClient<>(UnionGlancePayload.TYPE, UnionGlancePayload.CODEC),
		new ToClient<>(FirPayload.TYPE, FirPayload.CODEC),
		new ToClient<>(TabletMapPayload.TYPE, TabletMapPayload.CODEC),
		new ToClient<>(ElderSlatePayload.TYPE, ElderSlatePayload.CODEC),
		new ToClient<>(UnionJournalPayload.TYPE, UnionJournalPayload.CODEC),
		new ToClient<>(SpeechPayload.TYPE, SpeechPayload.CODEC),
		new ToClient<>(DebugPanelPayload.TYPE, DebugPanelPayload.CODEC),
		new ToClient<>(CalendarPayload.TYPE, CalendarPayload.CODEC),
		new ToClient<>(HolidayPayload.TYPE, HolidayPayload.CODEC),
		new ToClient<>(GarlandsPayload.TYPE, GarlandsPayload.CODEC),
		new ToClient<>(PlayerBusyPayload.TYPE, PlayerBusyPayload.CODEC),
		new ToClient<>(VillageTitlePayload.TYPE, VillageTitlePayload.CODEC)
	);
	public static final List<ToServer<?>> TO_SERVER = List.of(
		new ToServer<>(LocateTraderPayload.TYPE, LocateTraderPayload.CODEC, MarketBoard::locate),
		new ToServer<>(VoicePayload.TYPE, VoicePayload.CODEC, Speech::choose),
		new ToServer<>(CalendarMarkPayload.TYPE, CalendarMarkPayload.CODEC, Calendars::mark),
		new ToServer<>(SaveLawsPayload.TYPE, SaveLawsPayload.CODEC, LawActions::save),
		new ToServer<>(SaveSongPayload.TYPE, SaveSongPayload.CODEC, SongSheet::save),
		new ToServer<>(ChessMovePayload.TYPE, ChessMovePayload.CODEC, com.vvvlg.fairtrade.fish.Stalefish::move),
		new ToServer<>(CouncilPayload.TYPE, CouncilPayload.CODEC, LawActions::council),
		new ToServer<>(ElderAskPayload.TYPE, ElderAskPayload.CODEC, LawActions::elder),
		new ToServer<>(BlueprintRequestPayload.TYPE, BlueprintRequestPayload.CODEC, BlueprintManager::sendPlan),
		new ToServer<>(BuildBlueprintPayload.TYPE, BuildBlueprintPayload.CODEC, BlueprintBuilder::build),
		new ToServer<>(GhostDonePayload.TYPE, GhostDonePayload.CODEC, BlueprintBuilder::built),
		new ToServer<>(ShareGhostPayload.TYPE, ShareGhostPayload.CODEC, SharedGhosts::share),
		new ToServer<>(PetitionAnswerPayload.TYPE, PetitionAnswerPayload.CODEC, Petitions::answer),
		new ToServer<>(OrderAnswerPayload.TYPE, OrderAnswerPayload.CODEC, Orders::answer),
		new ToServer<>(OrderReceivePayload.TYPE, OrderReceivePayload.CODEC, Orders::receive),
		new ToServer<>(RepairAnswerPayload.TYPE, RepairAnswerPayload.CODEC, Repairs::answer),
		new ToServer<>(UnionJournalRequestPayload.TYPE, UnionJournalRequestPayload.CODEC, UnionTablet::sendJournal),
		new ToServer<>(TabletFitPayload.TYPE, TabletFitPayload.CODEC, TabletFitting::fit),
		new ToServer<>(FirHangPayload.TYPE, FirHangPayload.CODEC, com.vvvlg.fairtrade.content.Firs::hang),
		new ToServer<>(BusyPayload.TYPE, BusyPayload.CODEC, com.vvvlg.fairtrade.content.BusyPlayers::set)
	);

	private FairTradeNetwork() {
	}

	public record ToClient<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
	}

	/** @param handler  runs on the server thread */
	public record ToServer<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, StreamCodec<? super RegistryFriendlyByteBuf, T> codec,
		BiConsumer<ServerPlayer, T> handler) {
	}
}
