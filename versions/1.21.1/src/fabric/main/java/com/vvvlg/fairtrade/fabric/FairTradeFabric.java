package com.vvvlg.fairtrade.fabric;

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

import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;

/**
 * The mod on Fabric for 1.21.1: hooks the shared code into Fabric API's events and registries. The 1.21.1 build has
 * its own copy of this class (versions/1.21.1/src/fabric): Fabric API's names and result types differ from 26.x.
 */
public final class FairTradeFabric implements ModInitializer {
	/** The phase the mod's use callbacks run in, after Fabric's default one. */
	private static final ResourceLocation LATE = FairTrade.id("late");

	private static final List<ResourceKey<CreativeModeTab>> TABS = List.of(
		CreativeModeTabs.TOOLS_AND_UTILITIES, CreativeModeTabs.FUNCTIONAL_BLOCKS, CreativeModeTabs.REDSTONE_BLOCKS);

	@Override
	public void onInitialize() {
		FairTrade.init();

		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("shop_rules"), ShopRuleManager.INSTANCE));
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("blueprints"), BlueprintManager.INSTANCE));
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("holidays"), HolidayManager.INSTANCE));
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("fish_songs"), FishSongs.INSTANCE));
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("village_names"), VillageNameManager.INSTANCE));
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("village_ranks"), RankManager.INSTANCE));
		ResourceManagerHelper.get(PackType.SERVER_DATA).registerReloadListener(new Identified(FairTrade.id("fairs"), FairManager.INSTANCE));
		CommandRegistrationCallback.EVENT.register(GameEvents::registerCommands);
		ServerLifecycleEvents.SERVER_STOPPED.register(GameEvents::serverStopped);
		ServerTickEvents.END_SERVER_TICK.register(GameEvents::serverTick);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> GameEvents.playerJoined(server, handler.getPlayer()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> GameEvents.playerLeft(server, handler.getPlayer()));
		// The use callbacks run before the block or the villager reacts, e.g. before the trading screen opens. In a phase
		// after the default one: protection mods (claims) listen in the default phase and get to say no first.
		UseBlockCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
		UseEntityCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
		UseItemCallback.EVENT.addPhaseOrdering(Event.DEFAULT_PHASE, LATE);
		UseBlockCallback.EVENT.register(LATE, GameEvents::useBlock);
		UseEntityCallback.EVENT.register(LATE, GameEvents::useEntity);
		UseItemCallback.EVENT.register(LATE, (player, level, hand) -> {
			InteractionResult result = GameEvents.useItem(player, level, hand);
			return new InteractionResultHolder<>(result, player.getItemInHand(hand));
		});
		PlayerBlockBreakEvents.BEFORE.register(GameEvents::mayBreak);
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> GameEvents.broken(level, player, pos, state));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> GameEvents.gone(entity));
		ServerLivingEntityEvents.MOB_CONVERSION.register((previous, converted, keepEquipment) -> GameEvents.gone(previous));
		FairTradeNetwork.TO_CLIENT.forEach(FairTradeFabric::registerToClient);
		FairTradeNetwork.TO_SERVER.forEach(FairTradeFabric::registerToServer);

		if (ConfigManager.get().registerContent) {
			FairTradeContent.registerBlocks((key, block) -> Registry.register(BuiltInRegistries.BLOCK, key, block));
			FairTradeContent.registerItems((key, item) -> Registry.register(BuiltInRegistries.ITEM, key, item));
			FairTradeContent.registerBlockEntities((key, type) -> Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, key, type));
			FairTradeContent.registerMapDecorations((key, type) -> Registry.register(BuiltInRegistries.MAP_DECORATION_TYPE, key, type));
			FairTradeContent.registerCreativeTab(FabricItemGroup.builder(), (key, tab) -> Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, key, tab));
			for (ResourceKey<CreativeModeTab> tab : TABS) {
				ItemGroupEvents.modifyEntriesEvent(tab).register(entries -> FairTradeContent.creativeTab(tab).forEach(entries::accept));
			}
		}
	}

	private static <T extends CustomPacketPayload> void registerToClient(FairTradeNetwork.ToClient<T> payload) {
		PayloadTypeRegistry.playS2C().register(payload.type(), payload.codec());
	}

	private static <T extends CustomPacketPayload> void registerToServer(FairTradeNetwork.ToServer<T> payload) {
		PayloadTypeRegistry.playC2S().register(payload.type(), payload.codec());
		ServerPlayNetworking.registerGlobalReceiver(payload.type(), (message, context) -> payload.handler().accept(context.player(), message));
	}

	/** A reload listener with the id Fabric API wants it registered under. */
	private record Identified(ResourceLocation id, PreparableReloadListener listener) implements IdentifiableResourceReloadListener {
		@Override
		public ResourceLocation getFabricId() {
			return id;
		}

		@Override
		public Collection<ResourceLocation> getFabricDependencies() {
			return List.of();
		}

		@Override
		public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager manager, ProfilerFiller prepareProfiler,
			ProfilerFiller applyProfiler, Executor backgroundExecutor, Executor gameExecutor) {
			return listener.reload(barrier, manager, prepareProfiler, applyProfiler, backgroundExecutor, gameExecutor);
		}
	}
}
