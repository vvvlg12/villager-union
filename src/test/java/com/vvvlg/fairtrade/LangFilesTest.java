package com.vvvlg.fairtrade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.trader.TradeFeedback;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class LangFilesTest {
	private static final Path RESOURCES = Path.of("src/main/resources");
	private static final Pattern ARGUMENT = Pattern.compile("%(\\d+\\$)?s");

	private static Map<String, String> lang(String language) throws IOException {
		try (Reader reader = Files.newBufferedReader(RESOURCES.resolve("assets/fairtrade/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() { }.getType());
		}
	}

	@Test
	void languagesHaveTheSameKeys() throws IOException {
		assertEquals(new TreeSet<>(lang("en_us").keySet()), new TreeSet<>(lang("ru_ru").keySet()));
	}

	@Test
	void languagesHaveTheSameArguments() throws IOException {
		Map<String, String> en = lang("en_us");
		Map<String, String> ru = lang("ru_ru");
		for (String key : en.keySet()) {
			assertEquals(countArguments(en.get(key)), countArguments(ru.get(key)), "argument count differs for " + key);
		}
	}

	@Test
	void everyPenaltyStateHasAllVariants() throws IOException {
		Map<String, String> en = lang("en_us");
		for (TraderState state : TraderState.values()) {
			assertTrue(en.containsKey("fairtrade.state." + state.key()), "missing state name " + state);
			if (state.isPenalty()) {
				for (int i = 1; i <= TradeFeedback.VARIANTS; i++) {
					assertTrue(en.containsKey("fairtrade.state." + state.key() + "." + i), "missing variant " + i + " of " + state);
				}
			}
		}
	}

	@Test
	void noEmojiOrSymbolsTheGameFontLacks() throws IOException {
		for (String language : new String[] {"en_us", "ru_ru"}) {
			for (Map.Entry<String, String> entry : lang(language).entrySet()) {
				boolean supplementary = entry.getValue().codePoints().anyMatch(Character::isSupplementaryCodePoint);
				assertFalse(supplementary, language + " " + entry.getKey() + " uses a character outside the BMP");
			}
		}
	}

	@Test
	void everyRuleLabelIsTranslated() throws IOException {
		Map<String, String> en = lang("en_us");
		try (Stream<Path> files = Files.walk(RESOURCES.resolve("data"))) {
			for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
				JsonObject rule = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
				for (String list : new String[] {"required", "scored"}) {
					if (!rule.has(list)) {
						continue;
					}

					for (JsonElement condition : rule.getAsJsonArray(list)) {
						JsonElement label = condition.getAsJsonObject().get("label");
						if (label != null) {
							assertTrue(en.containsKey(label.getAsString()), file + " uses untranslated label " + label);
						}
					}
				}
			}
		}
	}

	@Test
	void everyAdvancementTextIsTranslated() throws IOException {
		Map<String, String> en = lang("en_us");
		try (Stream<Path> files = Files.list(RESOURCES.resolve("data/fairtrade/advancement"))) {
			for (Path file : files.toList()) {
				JsonObject display = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("display");
				for (String field : new String[] {"title", "description"}) {
					JsonObject text = display.getAsJsonObject(field);
					String key = text.get("translate").getAsString();
					assertTrue(en.containsKey(key), file + " uses untranslated " + key);
					// Players without the mod see the fallback, which should say the same as the English text.
					assertEquals(en.get(key), text.get("fallback").getAsString(), file + " fallback differs from en_us " + key);
				}
			}
		}
	}

	private static int countArguments(String text) {
		Matcher matcher = ARGUMENT.matcher(text);
		int count = 0;
		while (matcher.find()) {
			count++;
		}

		return count;
	}
}
