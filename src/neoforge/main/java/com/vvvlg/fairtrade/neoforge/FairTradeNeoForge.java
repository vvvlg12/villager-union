package com.vvvlg.fairtrade.neoforge;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.holiday.FairManager;
import com.vvvlg.fairtrade.holiday.HolidayManager;
import com.vvvlg.fairtrade.fish.FishSongs;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.network.FairTradeNetwork;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.village.RankManager;
import com.vvvlg.fairtrade.village.VillageNameManager;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.level.Level;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.AddServerReloadListenersEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.RegisterEvent;

/** The mod on NeoForge: hooks the shared code into NeoForge's events and registries. */
@Mod(FairTrade.MOD_ID)
public final class FairTradeNeoForge {
	public FairTradeNeoForge(IEventBus modBus) {
		FairTrade.init();
		// FairTrade.init made every attachment type, so they are all in before the registry opens.
		NeoForgePlatform.ATTACHMENTS.register(modBus);
		modBus.addListener(RegisterPayloadHandlersEvent.class, FairTradeNeoForge::registerPayloads);
		if (ConfigManager.get().registerContent) {
			modBus.addListener(RegisterEvent.class, event -> {
				event.register(Registries.BLOCK, helper -> FairTradeContent.registerBlocks(helper::register));
				event.register(Registries.ITEM, helper -> FairTradeContent.registerItems(helper::register));
				event.register(Registries.BLOCK_ENTITY_TYPE, helper -> FairTradeContent.registerBlockEntities(helper::register));
				event.register(Registries.MAP_DECORATION_TYPE, helper -> FairTradeContent.registerMapDecorations(helper::register));
				// After the vanilla tabs.
				event.register(Registries.CREATIVE_MODE_TAB,
					helper -> FairTradeContent.registerCreativeTab(CreativeModeTab.builder().withTabsBefore(CreativeModeTabs.SPAWN_EGGS), helper::register));
			});
			modBus.addListener(BuildCreativeModeTabContentsEvent.class, event -> FairTradeContent.creativeTab(event.getTabKey()).forEach(event::accept));
		}

		IEventBus game = NeoForge.EVENT_BUS;
		game.addListener(AddServerReloadListenersEvent.class, event -> {
			event.addListener(FairTrade.id("shop_rules"), ShopRuleManager.INSTANCE);
			event.addListener(FairTrade.id("blueprints"), BlueprintManager.INSTANCE);
			event.addListener(FairTrade.id("holidays"), HolidayManager.INSTANCE);
			event.addListener(FairTrade.id("fish_songs"), FishSongs.INSTANCE);
			event.addListener(FairTrade.id("village_names"), VillageNameManager.INSTANCE);
			event.addListener(FairTrade.id("village_ranks"), RankManager.INSTANCE);
			event.addListener(FairTrade.id("fairs"), FairManager.INSTANCE);
		});
		game.addListener(RegisterCommandsEvent.class,
			event -> GameEvents.registerCommands(event.getDispatcher(), event.getBuildContext(), event.getCommandSelection()));
		game.addListener(ServerStoppedEvent.class, event -> GameEvents.serverStopped(event.getServer()));
		game.addListener(ServerTickEvent.Post.class, event -> GameEvents.serverTick(event.getServer()));
		game.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				GameEvents.playerJoined(player.level().getServer(), player);
			}
		});
		game.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
			if (event.getEntity() instanceof ServerPlayer player) {
				GameEvents.playerLeft(player.level().getServer(), player);
			}
		});
		// Both fire before the block or the villager reacts, e.g. before the trading screen opens.
		game.addListener(PlayerInteractEvent.RightClickBlock.class, event -> {
			InteractionResult result = GameEvents.useBlock(event.getEntity(), event.getLevel(), event.getHand(), event.getHitVec());
			if (result != InteractionResult.PASS) {
				event.setCanceled(true);
				event.setCancellationResult(result);
			}
		});
		game.addListener(PlayerInteractEvent.EntityInteract.class, event -> {
			InteractionResult result = GameEvents.useEntity(event.getEntity(), event.getLevel(), event.getHand(), event.getTarget(), null);
			if (result != InteractionResult.PASS) {
				event.setCanceled(true);
				event.setCancellationResult(result);
			}
		});
		game.addListener(PlayerInteractEvent.RightClickItem.class, event -> {
			InteractionResult result = GameEvents.useItem(event.getEntity(), event.getLevel(), event.getHand());
			if (result != InteractionResult.PASS) {
				event.setCanceled(true);
				event.setCancellationResult(result);
			}
		});
		game.addListener(BreakBlockEvent.class, event -> {
			// Decided on the server, like Fabric's break events; the client gets the block back.
			if (event.getLevel() instanceof Level level && !level.isClientSide()
				&& !GameEvents.mayBreak(level, event.getPlayer(), event.getPos(), event.getState(), level.getBlockEntity(event.getPos()))) {
				event.setCanceled(true);
				event.setNotifyClient(true);
			}
		});
		// After everyone else had their say: the block really goes, the villager really dies.
		game.addListener(EventPriority.LOWEST, false, BreakBlockEvent.class, event -> {
			if (event.getLevel() instanceof Level level) {
				GameEvents.broken(level, event.getPlayer(), event.getPos(), event.getState());
			}
		});
		game.addListener(EventPriority.LOWEST, false, LivingDeathEvent.class, event -> GameEvents.gone(event.getEntity()));
		game.addListener(LivingConversionEvent.Post.class, event -> GameEvents.gone(event.getEntity()));
	}

	private static void registerPayloads(RegisterPayloadHandlersEvent event) {
		// Optional: players without the mod can still join, they just never get these.
		PayloadRegistrar registrar = event.registrar("1").optional();
		FairTradeNetwork.TO_CLIENT.forEach(payload -> toClient(registrar, payload));
		FairTradeNetwork.TO_SERVER.forEach(payload -> toServer(registrar, payload));
	}

	private static <T extends CustomPacketPayload> void toClient(PayloadRegistrar registrar, FairTradeNetwork.ToClient<T> payload) {
		// The client registers its handler in FairTradeNeoForgeClient.
		registrar.playToClient(payload.type(), payload.codec());
	}

	private static <T extends CustomPacketPayload> void toServer(PayloadRegistrar registrar, FairTradeNetwork.ToServer<T> payload) {
		registrar.playToServer(payload.type(), payload.codec(), (message, context) -> {
			if (context.player() instanceof ServerPlayer player) {
				payload.handler().accept(player, message);
			}
		});
	}
}
