package com.vvvlg.fairtrade.fabric.client;

import com.vvvlg.fairtrade.client.FairTradeClient;
import com.vvvlg.fairtrade.client.ShowcaseRenderer;
import com.vvvlg.fairtrade.client.SingingFishRenderer;
import com.vvvlg.fairtrade.client.SpecialOrderButton;
import com.vvvlg.fairtrade.client.TradeOverlay;
import com.vvvlg.fairtrade.client.blueprint.GhostKeys;
import com.vvvlg.fairtrade.client.version.ItemFrames;
import com.vvvlg.fairtrade.content.FairTradeContent;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;

import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The client side of the mod on Fabric for 1.21.1: payload receivers, the tick, the blueprint ghost and the speech
 * bubbles after the entities, the ghost's keys and HUD panel, and the Special order button on the trading screen
 * (Fabric's screen events instead of 26.x's mixin).
 */
public final class FairTradeFabricClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		// Their models have see-through parts (the sign's chain); 1.21.1 draws a block solid unless it is in the cutout layer.
		if (FairTradeContent.shopSign() != null) {
			BlockRenderLayerMap.INSTANCE.putBlock(FairTradeContent.shopSign(), RenderType.cutout());
		}

		if (FairTradeContent.marketBoard() != null) {
			BlockRenderLayerMap.INSTANCE.putBlock(FairTradeContent.marketBoard(), RenderType.cutout());
		}

		if (FairTradeContent.calendar() != null) {
			BlockRenderLayerMap.INSTANCE.putBlock(FairTradeContent.calendar(), RenderType.cutout());
		}

		// The firs' needles, cut out of their texture.
		FairTradeContent.firs().forEach(fir -> BlockRenderLayerMap.INSTANCE.putBlock(fir, RenderType.cutout()));

		// The glass and the bars of the showcases are see-through too.
		if (FairTradeContent.showcase() != null && FairTradeContent.showcaseEntity() != null) {
			BlockRenderLayerMap.INSTANCE.putBlock(FairTradeContent.showcase(), RenderType.cutout());
			BlockEntityRenderers.register(FairTradeContent.showcaseEntity(), ShowcaseRenderer::new);
		}

		if (FairTradeContent.singingFish() != null && FairTradeContent.singingFishEntity() != null) {
			BlockRenderLayerMap.INSTANCE.putBlock(FairTradeContent.singingFish(), RenderType.cutout());
			BlockEntityRenderers.register(FairTradeContent.singingFishEntity(), SingingFishRenderer::new);
		}

		if (FairTradeContent.chessTableEntity() != null) {
			BlockEntityRenderers.register(FairTradeContent.chessTableEntity(), com.vvvlg.fairtrade.client.ChessTableRenderer::new);
		}

		// The frames of the ledger and the tablet in the hand and the tablet's modules, the models their 26.x item definitions name (ItemFrames).
		ModelLoadingPlugin.register(context -> context.addModels(ItemFrames.load(Minecraft.getInstance().getResourceManager())));
		ItemFrames.models = id -> Minecraft.getInstance().getModelManager().getModel(id);
		FairTradeClient.HANDLERS.forEach(FairTradeFabricClient::register);
		ClientTickEvents.START_CLIENT_TICK.register(FairTradeClient::tick);
		WorldRenderEvents.AFTER_ENTITIES.register(context -> FairTradeClient.renderLevel(context.matrixStack(), context.consumers(),
			context.camera(), context.tickCounter().getGameTimeDeltaPartialTick(false)));
		// The event may come on the network thread, and textures are let go on the render thread only.
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(FairTradeClient::disconnected));
		HudRenderCallback.EVENT.register(FairTradeClient::drawHud);
		GhostKeys.create(FairTradeClient.keyCategory()).forEach(KeyBindingHelper::registerKeyBinding);
		ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
			if (screen instanceof MerchantScreen merchant) {
				SpecialOrderButton.add(merchant, Screens.getButtons(screen)::add);
				ScreenEvents.beforeRender(screen).register((shown, graphics, mouseX, mouseY, delta) -> SpecialOrderButton.update(merchant));
				ScreenEvents.afterRender(screen).register((shown, graphics, mouseX, mouseY, delta) -> TradeOverlay.draw(merchant, graphics, mouseX, mouseY));
			}
		});
	}

	private static <T extends CustomPacketPayload> void register(FairTradeClient.Handler<T> handler) {
		ClientPlayNetworking.registerGlobalReceiver(handler.type(), (payload, context) -> handler.handle().accept(payload));
	}
}
