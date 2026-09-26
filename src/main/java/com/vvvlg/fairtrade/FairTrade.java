package com.vvvlg.fairtrade;

import com.vvvlg.fairtrade.command.FairTradeCommand;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.text.ServerText;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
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
