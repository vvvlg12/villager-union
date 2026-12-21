package com.vvvlg.fairtrade.fabric.client;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.FairTradeClient;
import com.vvvlg.fairtrade.client.HandAnimations;
import com.vvvlg.fairtrade.client.ShowcaseRenderer;
import com.vvvlg.fairtrade.client.SingingFishRenderer;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.client.blueprint.GhostKeys;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The client side of the mod on Fabric. */
public final class FairTradeFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		FairTradeClient.HANDLERS.forEach(FairTradeFabricClient::register);
		RangeSelectItemModelProperties.ID_MAPPER.put(HandAnimations.PROPERTY, HandAnimations.Property.CODEC);
		if (FairTradeContent.showcaseEntity() != null) {
			BlockEntityRenderers.register(FairTradeContent.showcaseEntity(), ShowcaseRenderer::new);
		}

		if (FairTradeContent.singingFishEntity() != null) {
			BlockEntityRenderers.register(FairTradeContent.singingFishEntity(), SingingFishRenderer::new);
		}

		if (FairTradeContent.chessTableEntity() != null) {
			BlockEntityRenderers.register(FairTradeContent.chessTableEntity(), com.vvvlg.fairtrade.client.ChessTableRenderer::new);
		}

		ClientTickEvents.START_CLIENT_TICK.register(FairTradeClient::tick);
		LevelRenderEvents.COLLECT_SUBMITS.register(context -> FairTradeClient.submitLevel(context.submitNodeCollector(), context.poseStack(),
			context.levelState().cameraRenderState));
		// The event may come on the network thread, and textures are let go on the render thread only.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FairTradeClient::disconnected));
		HudElementRegistry.addLast(FairTrade.id("blueprint_materials"), FairTradeClient::drawHud);
		GhostKeys.create(KeyMapping.Category.register(GhostKeys.CATEGORY)).forEach(KeyMappingHelper::registerKeyMapping);
	}

	private static <T extends CustomPacketPayload> void register(FairTradeClient.Handler<T> handler) {
		ClientPlayNetworking.registerGlobalReceiver(handler.type(), (payload, context) -> handler.handle().accept(payload));
	}
}
