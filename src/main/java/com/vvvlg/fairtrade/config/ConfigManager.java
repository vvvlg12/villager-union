package com.vvvlg.fairtrade.config;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;

/** Loads and saves config/fairtrade.json. */
public final class ConfigManager {
	private static final Gson GSON = new GsonBuilder()
		.setPrettyPrinting()
		.disableHtmlEscaping()
		.setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES)
		.create();

	private static volatile FairTradeConfig current = new FairTradeConfig();

	private ConfigManager() {
	}

	public static FairTradeConfig get() {
		return current;
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve(FairTrade.MOD_ID + ".json");
	}

	/**
	 * Reads the config file, creating it with defaults when missing.
	 * On a broken file the previous settings stay active and the file is left untouched.
	 *
	 * @return whether the file was read successfully
	 */
	public static boolean load() {
		Path path = path();
		if (Files.notExists(path)) {
			FairTradeConfig defaults = new FairTradeConfig();
			current = defaults;
			save(defaults);
			return true;
		}

		try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
			FairTradeConfig loaded = GSON.fromJson(reader, FairTradeConfig.class);
			if (loaded == null) {
				loaded = new FairTradeConfig();
			}

			loaded.sanitize();
			current = loaded;
			// Writing back adds fields introduced by newer versions and normalizes clamped values.
			save(loaded);
			return true;
		} catch (IOException | JsonParseException e) {
			FairTrade.LOGGER.error("Failed to read {}, keeping previous settings", path, e);
			return false;
		}
	}

	/** A deep copy of the settings in force, to edit without touching them. */
	public static FairTradeConfig copy() {
		return GSON.fromJson(GSON.toJson(current), FairTradeConfig.class);
	}

	/**
	 * Puts edited settings in force and writes them to the file, as /fairtrade reload would after editing it.
	 * Out-of-range values are clamped first. register_content still needs a restart.
	 */
	public static void apply(FairTradeConfig edited) {
		edited.sanitize();
		current = edited;
		save(edited);
		ServerText.load(edited.serverLanguage);
		ShopRegistry.INSTANCE.clear();
	}

	private static void save(FairTradeConfig config) {
		Path path = path();
		try {
			Files.createDirectories(path.getParent());
			try (Writer writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
				GSON.toJson(config, writer);
			}
		} catch (IOException e) {
			FairTrade.LOGGER.error("Failed to write {}", path, e);
		}
	}
}
