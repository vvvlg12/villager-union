package com.vvvlg.fairtrade.neoforge.client;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.FairTradeClient;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.ShowcaseRenderer;
import com.vvvlg.fairtrade.client.SingingFishRenderer;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.client.blueprint.GhostKeys;
import com.vvvlg.fairtrade.client.config.ConfigScreen;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The client side of the mod on NeoForge. */
@Mod(value = FairTrade.MOD_ID, dist = Dist.CLIENT)
public final class FairTradeNeoForgeClient {
	public FairTradeNeoForgeClient(IEventBus modBus, ModContainer container) {
		modBus.addListener(RegisterClientPayloadHandlersEvent.class, event -> FairTradeClient.HANDLERS.forEach(handler -> register(event, handler)));
		// The Config button in the mod list opens the settings screen.
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigScreen(parent));
		modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAboveAll(FairTrade.id("blueprint_materials"), FairTradeClient::drawHud));
		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			KeyMapping.Category category = new KeyMapping.Category(GhostKeys.CATEGORY);
			event.registerCategory(category);
			GhostKeys.create(category).forEach(event::register);
		});
		modBus.addListener(RegisterRangeSelectItemModelPropertyEvent.class, event -> event.register(HandAnimations.PROPERTY, HandAnimations.Property.CODEC));
		modBus.addListener(EntityRenderersEvent.RegisterRenderers.class, event -> {
			if (FairTradeContent.showcaseEntity() != null) {
				event.registerBlockEntityRenderer(FairTradeContent.showcaseEntity(), ShowcaseRenderer::new);
			}

			if (FairTradeContent.singingFishEntity() != null) {
				event.registerBlockEntityRenderer(FairTradeContent.singingFishEntity(), SingingFishRenderer::new);
			}

			if (FairTradeContent.chessTableEntity() != null) {
				event.registerBlockEntityRenderer(FairTradeContent.chessTableEntity(), com.vvvlg.fairtrade.client.ChessTableRenderer::new);
			}
		});
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> FairTradeClient.tick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(SubmitCustomGeometryEvent.class, event -> FairTradeClient.submitLevel(event.getSubmitNodeCollector(),
			event.getPoseStack(), event.getLevelRenderState().cameraRenderState));
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> FairTradeClient.disconnected());
	}

	private static <T extends CustomPacketPayload> void register(RegisterClientPayloadHandlersEvent event, FairTradeClient.Handler<T> handler) {
		event.register(handler.type(), (payload, context) -> handler.handle().accept(payload));
	}
}
