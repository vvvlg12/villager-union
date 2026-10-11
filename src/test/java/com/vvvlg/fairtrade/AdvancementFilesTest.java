package com.vvvlg.fairtrade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/** The "Villager Union" tab: every advancement the code grants has its file, its texts, and a sound tree. */
class AdvancementFilesTest {
	private static final Path FOLDER = ProjectFiles.of("src/main/resources/data/fairtrade/advancement");
	private static final Path CODE = ProjectFiles.of("src/main/java/com/vvvlg/fairtrade/advancement/FairTradeAdvancements.java");
	private static final Pattern ID = Pattern.compile("FairTrade\\.id\\(\"([a-z_]+)\"\\)");

	private static Map<String, String> lang(String language) throws IOException {
		Path file = ProjectFiles.of("src/main/resources/assets/fairtrade/lang/" + language + ".json");
		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() { }.getType());
		}
	}

	private static Map<String, JsonObject> advancements() throws IOException {
		Map<String, JsonObject> all = new HashMap<>();
		try (Stream<Path> files = Files.list(FOLDER)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
				String name = file.getFileName().toString();
				all.put(name.substring(0, name.length() - ".json".length()), JsonParser.parseString(Files.readString(file)).getAsJsonObject());
			}
		}

		return all;
	}

	@Test
	void everyAdvancementTheCodeGrantsHasAFile() throws IOException {
		Map<String, JsonObject> all = advancements();
		Matcher matcher = ID.matcher(Files.readString(CODE));
		Set<String> granted = new HashSet<>();
		while (matcher.find()) {
			granted.add(matcher.group(1));
		}

		assertTrue(granted.size() >= 20, "only " + granted.size() + " advancements");
		assertEquals(all.keySet(), granted);
	}

	@Test
	void theTreeHangsTogetherAndEveryLineIsWritten() throws IOException {
		Map<String, JsonObject> all = advancements();
		Map<String, String> en = lang("en_us");
		Map<String, String> ru = lang("ru_ru");
		int hidden = 0;
		int challenges = 0;
		for (Map.Entry<String, JsonObject> entry : all.entrySet()) {
			String id = entry.getKey();
			JsonObject advancement = entry.getValue();
			if (!id.equals("root")) {
				String parent = advancement.get("parent").getAsString();
				assertTrue(parent.startsWith("fairtrade:") && all.containsKey(parent.substring("fairtrade:".length())), id + ": no parent " + parent);
			}

			JsonObject display = advancement.getAsJsonObject("display");
			for (String part : new String[] {"title", "description"}) {
				JsonObject text = display.getAsJsonObject(part);
				String key = text.get("translate").getAsString();
				assertEquals("advancements.fairtrade." + id + "." + part, key);
				assertTrue(en.containsKey(key) && ru.containsKey(key), "missing " + key);
				assertEquals(en.get(key), text.get("fallback").getAsString(), "the fallback of " + key + " isn't the English text");
			}

			// An icon of the mod's: the advancement goes with its items when they aren't registered, on either loader.
			// NeoForge 26.x calls the condition neoforge:registered (item_exists until 1.21.1): an unknown one stops every world loading.
			String icon = display.getAsJsonObject("icon").get("id").getAsString();
			if (icon.startsWith("fairtrade:")) {
				assertTrue(advancement.toString().contains("\"fabric:registry_contains\"") && advancement.toString().contains("\"" + icon + "\""),
					id + ": no Fabric condition on its icon");
				JsonElement neoforge = advancement.get("neoforge:conditions");
				assertTrue(neoforge != null && neoforge.toString().contains("neoforge:registered") && neoforge.toString().contains(icon),
					id + ": no NeoForge condition on its icon");
			}

			// Every criterion is required.
			Set<String> required = new HashSet<>();
			advancement.getAsJsonArray("requirements").forEach(list -> list.getAsJsonArray().forEach(c -> required.add(c.getAsString())));
			assertEquals(advancement.getAsJsonObject("criteria").keySet(), required, id);
			if (advancement.has("rewards")) {
				int experience = advancement.getAsJsonObject("rewards").get("experience").getAsInt();
				assertTrue(experience > 0 && experience <= 100, id + ": " + experience + " experience");
			}

			hidden += display.has("hidden") && display.get("hidden").getAsBoolean() ? 1 : 0;
			challenges += display.has("frame") && display.get("frame").getAsString().equals("challenge") ? 1 : 0;
		}

		assertTrue(hidden >= 4, "hidden: " + hidden);
		assertTrue(challenges >= 2, "challenges: " + challenges);
		// The thanks thrice: one criterion each time, for the progress the screen shows.
		assertEquals(3, all.get("three_thanks").getAsJsonObject("criteria").size());
		assertFalse(all.get("root").has("parent"));
	}
}
