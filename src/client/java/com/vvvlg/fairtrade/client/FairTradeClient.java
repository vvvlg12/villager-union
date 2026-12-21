package com.vvvlg.fairtrade.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.client.calendar.CalendarScreen;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.blueprint.GhostDrawing;
import com.vvvlg.fairtrade.client.blueprint.MaterialsPanel;
import com.vvvlg.fairtrade.client.blueprint.SelectionFrame;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.debug.DebugPanelScreen;
import com.vvvlg.fairtrade.client.fish.ChessScreen;
import com.vvvlg.fairtrade.client.fish.ComposerScreen;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.client.speech.SpeechBubbles;
import com.vvvlg.fairtrade.client.speech.VoiceChoice;
import com.vvvlg.fairtrade.client.union.PetitionScreen;
import com.vvvlg.fairtrade.client.union.TabletInHand;
import com.vvvlg.fairtrade.client.union.TabletModulesScreen;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.network.BlueprintPlanPayload;
import com.vvvlg.fairtrade.network.DebugPanelPayload;
import com.vvvlg.fairtrade.network.CalendarPayload;
import com.vvvlg.fairtrade.network.GarlandsPayload;
import com.vvvlg.fairtrade.network.PlayerBusyPayload;
import com.vvvlg.fairtrade.network.HolidayPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.LedgerBookPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;
import com.vvvlg.fairtrade.network.ChessPayload;
import com.vvvlg.fairtrade.network.OpenComposerPayload;
import com.vvvlg.fairtrade.network.OpenConfigPayload;
import com.vvvlg.fairtrade.network.OrderFormPayload;
import com.vvvlg.fairtrade.network.OrderQuotePayload;
import com.vvvlg.fairtrade.network.PetitionScreenPayload;
import com.vvvlg.fairtrade.network.PriceBreakdownPayload;
import com.vvvlg.fairtrade.network.RepairFormPayload;
import com.vvvlg.fairtrade.network.SelectionFramePayload;
import com.vvvlg.fairtrade.network.SharedGhostPayload;
import com.vvvlg.fairtrade.network.SpeechPayload;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionGlancePayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.network.VillageTitlePayload;
import com.vvvlg.fairtrade.client.village.VillageTitle;
import com.vvvlg.fairtrade.network.ElderSlatePayload;
import com.vvvlg.fairtrade.client.union.ElderSlateScreen;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The client side of the mod: what it does with each payload from the server, each tick and each frame. The mod
 * loaders call these.
 */
public final class FairTradeClient {
	public static final List<Handler<?>> HANDLERS = List.of(
		new Handler<>(TraderStatusPayload.TYPE, TradeStatusBadge::receive),
		new Handler<>(MarketBoardPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new MarketBoardScreen(payload))),
		// A calendar shown again after a mark keeps the month it showed.
		new Handler<>(HolidayPayload.TYPE, HolidayHats::receive),
		new Handler<>(GarlandsPayload.TYPE, Garlands::receive),
		new Handler<>(PlayerBusyPayload.TYPE, BusyPoses::receive),
		new Handler<>(VillageTitlePayload.TYPE, VillageTitle::receive),
		new Handler<>(CalendarPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(
			Minecraft.getInstance().gui.screen() instanceof CalendarScreen open && open.shows(payload) ? new CalendarScreen(payload, open.monthStart())
				: new CalendarScreen(payload))),
		new Handler<>(LawsScreenPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new LawsScreen(payload,
			Minecraft.getInstance().gui.screen() instanceof LawsScreen open && open.showsCouncilOf(payload)))),
		new Handler<>(OpenConfigPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new ConfigScreen(null))),
		new Handler<>(OpenComposerPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new ComposerScreen(payload.steps()))),
		new Handler<>(ChessPayload.TYPE, payload -> {
			if (Minecraft.getInstance().gui.screen() instanceof ChessScreen open && open.shows(payload)) {
				open.update(payload);
			} else if (!ChessScreen.justClosed(payload.fish())) {
				Minecraft.getInstance().gui.setScreen(new ChessScreen(payload));
			}
		}),
		new Handler<>(LedgerBookPayload.TYPE, payload -> HandAnimations.showLedger(() -> new LedgerBookScreen(payload))),
		new Handler<>(BlueprintPlanPayload.TYPE, payload -> {
			if (Minecraft.getInstance().gui.screen() instanceof LedgerBookScreen book) {
				book.acceptPlan(payload);
			}
		}),
		new Handler<>(SharedGhostPayload.TYPE, BlueprintGhost::receive),
		new Handler<>(SelectionFramePayload.TYPE, SelectionFrame::receive),
		new Handler<>(PetitionScreenPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new PetitionScreen(payload))),
		new Handler<>(PriceBreakdownPayload.TYPE, PriceTooltip::receive),
		new Handler<>(OrderQuotePayload.TYPE, SpecialOrderButton::receive),
		new Handler<>(OrderFormPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new OrderFormScreen(payload))),
		new Handler<>(RepairFormPayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new RepairFormScreen(payload))),
		new Handler<>(UnionTabletPayload.TYPE, payload -> HandAnimations.showTablet(new UnionTabletScreen(payload))),
		new Handler<>(com.vvvlg.fairtrade.network.FirPayload.TYPE, com.vvvlg.fairtrade.client.winter.FirScreen::receive),
		new Handler<>(com.vvvlg.fairtrade.network.TabletMapPayload.TYPE, com.vvvlg.fairtrade.client.union.TabletMapView::receive),
		new Handler<>(UnionGlancePayload.TYPE, TabletInHand::receive),
		new Handler<>(ElderSlatePayload.TYPE, payload -> Minecraft.getInstance().gui.setScreen(new ElderSlateScreen(payload))),
		new Handler<>(SpeechPayload.TYPE, SpeechBubbles::receive),
		new Handler<>(UnionJournalPayload.TYPE, payload -> {
			if (Minecraft.getInstance().gui.screen() instanceof UnionTabletScreen tablet) {
				tablet.receive(payload);
			}
		}),
		new Handler<>(DebugPanelPayload.TYPE, payload -> {
			if (Minecraft.getInstance().gui.screen() instanceof DebugPanelScreen panel) {
				panel.update(payload);
			} else if (payload.open()) {
				Minecraft.getInstance().gui.setScreen(new DebugPanelScreen(payload));
			}
		})
	);

	static {
		// The modules screen draws its lines to the tablet held up before the eyes.
		TabletModulesScreen.spots = TabletInHand::rimOnScreen;
	}

	private FairTradeClient() {
	}

	/** Runs at the start of every client tick, before the game handles the mouse and keys. */
	public static void tick(Minecraft minecraft) {
		TabletModulesScreen.keys(minecraft);
		BlueprintGhost.tick(minecraft);
		VoiceChoice.tick(minecraft);
		HandAnimations.tick(minecraft);
		VillageTitle.tick(minecraft);
	}

	/** Adds what the mod shows in the level to the frame being drawn; the pose stack is relative to the camera. */
	public static void submitLevel(SubmitNodeCollector collector, PoseStack poseStack, CameraRenderState camera) {
		GhostDrawing.submit(collector, poseStack, camera.pos);
		GarlandDrawing.submit(collector, poseStack, camera.pos);
		SpeechBubbles.submit(collector, poseStack, camera);
	}

	/** Draws the mod's part of the HUD: the panel of materials a blueprint's ghost still needs, the village one has come to. */
	public static void drawHud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		MaterialsPanel.draw(graphics, delta);
		VillageTitle.draw(graphics, delta);
	}

	/** The player left the world or the server. */
	public static void disconnected() {
		BlueprintGhost.clear();
		SelectionFrame.clear();
		SpeechBubbles.clear();
		VoiceChoice.disconnected();
		HolidayHats.clear();
		Garlands.clear();
		HandAnimations.clear();
		VillageTitle.clear();
	}

	/** @param handle  runs on the client thread */
	public record Handler<T extends CustomPacketPayload>(CustomPacketPayload.Type<T> type, Consumer<T> handle) {
	}
}
