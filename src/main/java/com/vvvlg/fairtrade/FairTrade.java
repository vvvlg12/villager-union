package com.vvvlg.fairtrade;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.ai.Counter;
import com.vvvlg.fairtrade.ai.Gates;
import com.vvvlg.fairtrade.calendar.Calendars;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.calendar.VillageDays;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.laws.BellLink;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.leisure.Lunch;
import com.vvvlg.fairtrade.market.Demand;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.tips.Tips;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The mod, whatever loads it. The loader's own entry point (FairTradeFabric, FairTradeNeoForge) calls {@link #init}
 * first, then hooks {@link GameEvents}, the payloads of {@code FairTradeNetwork} and, with register_content on, the
 * blocks and items of {@code FairTradeContent} into the loader.
 */
public final class FairTrade {
	public static final String MOD_ID = "fairtrade";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private FairTrade() {
	}

	public static void init() {
		ConfigManager.load();
		ServerText.load(ConfigManager.get().serverLanguage);
		// Every class that keeps data on villagers, bells or levels, so it is all known while the game starts (NeoForge
		// takes none later). Registered even with content off: hired villagers and bell laws live in saved data too.
		Contracts.init();
		Laws.init();
		Days.init();
		VillageDays.init();
		Calendars.init();
		Ownership.init();
		Tips.init();
		Affinity.init();
		VillageTrust.init();
		Elders.init();
		Leisure.init();
		Lunch.init();
		Crafting.init();
		Orders.init();
		TradeController.init();
		Markets.init();
		Demand.init();
		Union.init();
		BellLink.init();
		Counter.init();
		Gates.init();
		JobSites.init();
		if (!ConfigManager.get().registerContent) {
			LOGGER.info("register_content is off: no blocks or items, clients without the mod can join");
		}

		LOGGER.debug("Bellringer on {}", Platform.INSTANCE.name());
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
