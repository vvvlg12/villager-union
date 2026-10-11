package com.vvvlg.fairtrade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.union.AttitudeChart;
import com.vvvlg.fairtrade.union.JournalWords;
import com.vvvlg.fairtrade.union.UnionJournal;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class LangFilesTest {
	private static final Path RESOURCES = ProjectFiles.of("src/main/resources");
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
				SpeechLines.Family lines = SpeechLines.state(state.key());
				for (int i = 1; i <= lines.variants(); i++) {
					assertTrue(en.containsKey(lines.key(i)), "missing variant " + i + " of " + state);
				}
			}
		}
	}

	/** The union tablet's journal: a line for every kind of entry, a word for every trend, the villagers' names in both forms. */
	@Test
	void everyJournalLineIsWritten() throws IOException {
		Map<String, String> en = lang("en_us");
		for (UnionJournal.Kind kind : UnionJournal.Kind.values()) {
			assertTrue(en.containsKey(JournalWords.key(kind)), "missing journal line " + kind);
		}

		for (AttitudeChart.Change change : AttitudeChart.Change.values()) {
			assertTrue(en.containsKey("fairtrade.tablet.trend." + change.key()), "missing trend " + change);
		}

		for (JournalWords.Form form : List.of(JournalWords.Form.WITH, JournalWords.Form.WHOM)) {
			for (String who : List.of("minecraft:librarian", "minecraft:nitwit", "", UnionJournal.Entry.CHILD)) {
				assertTrue(en.containsKey(JournalWords.whoKey(who, form)), "missing " + who + " " + form);
			}

			assertTrue(en.containsKey(JournalWords.otherKey(form)), "missing other " + form);
		}
	}

	/** Every family of the villagers' lines has each of its variants, in both languages, and no more. */
	@Test
	void everyLineHasAllItsVariants() throws IOException {
		for (String language : new String[] {"en_us", "ru_ru"}) {
			Map<String, String> lang = lang(language);
			for (SpeechLines.Family family : SpeechLines.all()) {
				for (int i = 1; i <= family.variants(); i++) {
					assertTrue(lang.containsKey(family.key(i)), language + " misses " + family.key(i));
				}

				assertFalse(lang.containsKey(family.key(family.variants() + 1)), language + " has more than " + family.prefix() + family.variants());
				assertFalse(lang.containsKey(family.prefix().substring(0, family.prefix().length() - 1)),
					language + " still has the line without a number: " + family.prefix());
			}
		}

		// The chants for a villager name it in Russian's dative: every profession has the form.
		Map<String, String> en = lang("en_us");
		for (String who : List.of("minecraft:librarian", "minecraft:nitwit", "", UnionJournal.Entry.CHILD)) {
			assertTrue(en.containsKey(JournalWords.whoKey(who, JournalWords.Form.TO)), "missing " + who + " to");
		}

		assertTrue(en.containsKey(JournalWords.otherKey(JournalWords.Form.TO)));
		assertTrue(en.containsKey("fairtrade.speech.line"));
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

	/** Players find long dashes jarring: texts use a colon, a comma, other words, or a plain hyphen. */
	@Test
	void noLongDashes() throws IOException {
		for (String language : new String[] {"en_us", "ru_ru"}) {
			for (Map.Entry<String, String> entry : lang(language).entrySet()) {
				assertFalse(entry.getValue().contains("—") || entry.getValue().contains("–"),
					language + " " + entry.getKey() + " has a long dash: " + entry.getValue());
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

	/**
	 * Every complete key written in the code ("fairtrade.laws.saved") exists. Keys the code builds from a prefix
	 * ("fairtrade.fatigue." + level.key()) are checked against the values the prefix is completed with.
	 */
	@Test
	void everyKeyUsedInTheCodeExists() throws IOException {
		Map<String, String> en = lang("en_us");
		Pattern literal = Pattern.compile("\"((?:fairtrade|block\\.fairtrade|item\\.fairtrade)\\.[a-z0-9_.]*)\"");
		List<String> missing = new ArrayList<>();
		int found = 0;
		List<Path> roots = new ArrayList<>(List.of(ProjectFiles.of("src/main/java"), ProjectFiles.of("src/client/java")));
		// And what differs per Minecraft version, versions/<version>/src.
		try (Stream<Path> versions = Files.list(ProjectFiles.of("versions"))) {
			versions.map(version -> version.resolve("src")).filter(Files::isDirectory).forEach(roots::add);
		}

		for (Path root : roots) {
			try (Stream<Path> files = Files.walk(root)) {
				for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
					Matcher matcher = literal.matcher(Files.readString(file, StandardCharsets.UTF_8));
					while (matcher.find()) {
						String key = matcher.group(1);
						found++;
						if (key.endsWith(".") || key.endsWith("_")) {
							// A prefix: something with it must exist.
							if (en.keySet().stream().noneMatch(k -> k.startsWith(key))) {
								missing.add(key + "* (" + file.getFileName() + ")");
							}
						} else if (!en.containsKey(key) && !key.equals("fairtrade.id")) {
							missing.add(key + " (" + file.getFileName() + ")");
						}
					}
				}
			}
		}

		assertTrue(found > 50, "the key scan found only " + found + " keys, the pattern is probably broken");
		assertTrue(missing.isEmpty(), "keys used in the code but missing in en_us: " + missing);

		for (FatigueMath.Level level : FatigueMath.Level.values()) {
			assertTrue(en.containsKey("fairtrade.fatigue." + level.key()), "fatigue level " + level);
		}

		for (String source : List.of("default", "village", "personal")) {
			assertTrue(en.containsKey("fairtrade.laws.source." + source), "laws source " + source);
		}

		for (String field : List.of("wake_up", "work_start", "work_end", "bedtime")) {
			assertTrue(en.containsKey("fairtrade.laws.field." + field), "laws field " + field);
		}

		for (TraderState state : TraderState.values()) {
			assertTrue(en.containsKey("fairtrade.state." + state.key()), "state " + state);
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
