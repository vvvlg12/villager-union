package com.vvvlg.fairtrade.neoforge.client;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.client.FairTradeClient;
import com.vvvlg.fairtrade.client.SpecialOrderButton;
import com.vvvlg.fairtrade.client.TradeOverlay;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.neoforge.ClientBridge;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * The client side of the mod on NeoForge for 1.21.1: payload receivers, the tick, the speech bubbles after the
 * entities, the Special order button on the trading screen (NeoForge's screen events instead of 26.x's mixin) and the
 * settings screen in the mod list; no key bindings or HUD (the 1.21.1 build has none of them, see FairTradeClient).
 */
@Mod(value = FairTrade.MOD_ID, dist = Dist.CLIENT)
public final class FairTradeNeoForgeClient {
	public FairTradeNeoForgeClient(ModContainer container) {
		container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new ConfigScreen(parent));
		FairTradeClient.HANDLERS.forEach(FairTradeNeoForgeClient::register);
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> FairTradeClient.tick(Minecraft.getInstance()));
		NeoForge.EVENT_BUS.addListener(RenderLevelStageEvent.class, event -> {
			if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
				FairTradeClient.renderLevel(event.getPoseStack(), Minecraft.getInstance().renderBuffers().bufferSource(), event.getCamera(),
					event.getPartialTick().getGameTimeDeltaPartialTick(false));
			}
		});
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> FairTradeClient.disconnected());
		NeoForge.EVENT_BUS.addListener(ScreenEvent.Init.Post.class, event -> {
			if (event.getScreen() instanceof MerchantScreen merchant) {
				SpecialOrderButton.add(merchant, event::addListener);
			}
		});
		NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Pre.class, event -> {
			if (event.getScreen() instanceof MerchantScreen merchant) {
				SpecialOrderButton.update(merchant);
			}
		});
		NeoForge.EVENT_BUS.addListener(ScreenEvent.Render.Post.class, event -> {
			if (event.getScreen() instanceof MerchantScreen merchant) {
				TradeOverlay.draw(merchant, event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
			}
		});
	}

	private static <T extends CustomPacketPayload> void register(FairTradeClient.Handler<T> handler) {
		ClientBridge.register(handler.type(), handler.handle());
	}
}
