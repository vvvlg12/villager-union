package com.vvvlg.fairtrade.text;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vvvlg.fairtrade.FairTrade;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import org.jspecify.annotations.Nullable;

/**
 * Server-side translatable texts. Players with the mod see their own language; players without it
 * see the fallback, which is taken from the mod's lang file for the configured server language.
 */
public final class ServerText {
	private static final String DEFAULT_LANGUAGE = "en_us";

	private static volatile Map<String, String> fallbacks = Map.of();

	private ServerText() {
	}

	public static void load(String language) {
		String normalized = language.toLowerCase(Locale.ROOT);
		Map<String, String> loaded = read(normalized);
		if (loaded == null && !normalized.equals(DEFAULT_LANGUAGE)) {
			FairTrade.LOGGER.warn("No language file for server_language '{}', using {}", language, DEFAULT_LANGUAGE);
			loaded = read(DEFAULT_LANGUAGE);
		}

		fallbacks = loaded == null ? Map.of() : Map.copyOf(loaded);
	}

	public static MutableComponent tr(String key, Object... args) {
		return Component.translatableWithFallback(key, fallbacks.get(key), args);
	}

	/** Fallback text for a key in the server language, if there is one. */
	public static @Nullable String fallback(String key) {
		return fallbacks.get(key);
	}

	/** Reads a lang file shipped with the mod; returns null when it doesn't exist. */
	public static @Nullable Map<String, String> read(String language) {
		String resource = "/assets/" + FairTrade.MOD_ID + "/lang/" + language + ".json";
		try (InputStream stream = ServerText.class.getResourceAsStream(resource)) {
			if (stream == null) {
				return null;
			}

			try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
				return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() { }.getType());
			}
		} catch (IOException | RuntimeException e) {
			FairTrade.LOGGER.error("Failed to read language file {}", resource, e);
			return null;
		}
	}
}
