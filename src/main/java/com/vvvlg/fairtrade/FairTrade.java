package com.vvvlg.fairtrade;

import com.vvvlg.fairtrade.ai.Counter;
import com.vvvlg.fairtrade.ai.Gates;
import com.vvvlg.fairtrade.command.FairTradeCommand;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.ShopHighlights;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.jobsite.LedgerBinding;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.CouncilPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.LocateTraderPayload;
import com.vvvlg.fairtrade.network.MarketBoardPayload;
import com.vvvlg.fairtrade.network.OpenConfigPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.text.ServerText;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class FairTrade implements ModInitializer {
	public static final String MOD_ID = "fairtrade";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		ConfigManager.load();
		ServerText.load(ConfigManager.get().serverLanguage);

		ResourceLoader.get(PackType.SERVER_DATA).registerReloadListener(id("shop_rules"), ShopRuleManager.INSTANCE);
		CommandRegistrationCallback.EVENT.register(FairTradeCommand::register);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> ShopRegistry.INSTANCE.clear());
		// Payloads are only sent to clients that announced support, so registering them never locks vanilla clients out.
		PayloadTypeRegistry.clientboundPlay().register(TraderStatusPayload.TYPE, TraderStatusPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(MarketBoardPayload.TYPE, MarketBoardPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(LocateTraderPayload.TYPE, LocateTraderPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LawsScreenPayload.TYPE, LawsScreenPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(SaveLawsPayload.TYPE, SaveLawsPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(CouncilPayload.TYPE, CouncilPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(OpenConfigPayload.TYPE, OpenConfigPayload.CODEC);
		// Hired villagers keep their contract in saved data even while content is off.
		Contracts.init();
		// Laws live in saved data too, and bells work without content.
		Laws.init();
		Leisure.init();
		Markets.init();
		Counter.init();
		Gates.init();
		LawActions.register();
		JobSites.register();
		LedgerBinding.register();
		ModProfiler.register();

		if (ConfigManager.get().registerContent) {
			FairTradeContent.register();
			ShopHighlights.register();
		} else {
			LOGGER.info("register_content is off: no blocks or items, clients without the mod can join");
		}
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	/** Logs at INFO level when debug_logging is enabled in the config. */
	public static void debug(String message, Object... args) {
		if (ConfigManager.get().debugLogging) {
			LOGGER.info("[debug] " + message, args);
		}
	}
}
