package com.vvvlg.fairtrade.config;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.FieldNamingPolicy;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.vvvlg.fairtrade.ProjectFiles;
import com.vvvlg.fairtrade.ai.GatePolicy;
import com.vvvlg.fairtrade.blueprint.InstantBuild;
import com.vvvlg.fairtrade.union.JailbreakMode;
import com.vvvlg.fairtrade.core.CombineMode;
import com.vvvlg.fairtrade.core.VehicleBehavior;
import com.vvvlg.fairtrade.laws.SchedulePermission;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** The settings screen labels every setting and section from the lang files: a new setting needs its text. */
class ConfigLabelsTest {
	private static Map<String, String> lang(String language) throws IOException {
		try (Reader reader = Files.newBufferedReader(ProjectFiles.of("src/main/resources/assets/fairtrade/lang/" + language + ".json"), StandardCharsets.UTF_8)) {
			return new Gson().fromJson(reader, new TypeToken<Map<String, String>>() { }.getType());
		}
	}

	@Test
	void everySettingHasALabel() throws IOException {
		List<String> missing = new ArrayList<>();
		for (String language : List.of("en_us", "ru_ru")) {
			Map<String, String> lang = lang(language);
			collect(new FairTradeConfig(), "", lang, language, missing);
			for (Class<?> type : List.of(CombineMode.class, VehicleBehavior.class, SchedulePermission.class, GatePolicy.class, InstantBuild.class, JailbreakMode.class)) {
				for (Object value : type.getEnumConstants()) {
					String key = "fairtrade.config.enum." + ((Enum<?>) value).name().toLowerCase(Locale.ROOT);
					if (!lang.containsKey(key)) {
						missing.add(language + ": " + key);
					}
				}
			}
		}

		assertTrue(missing.isEmpty(), "settings without a label: " + missing);
	}

	private static void collect(Object target, String path, Map<String, String> lang, String language, List<String> missing) {
		for (Field field : target.getClass().getDeclaredFields()) {
			if (!Modifier.isPublic(field.getModifiers()) || Modifier.isStatic(field.getModifiers()) || field.getName().equals("configVersion")) {
				continue;
			}

			String key = (path.isEmpty() ? "" : path + ".") + FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES.translateName(field);
			Class<?> type = field.getType();
			boolean leaf = type.isPrimitive() || type.isEnum() || type == String.class || type == List.class;
			String labelKey = leaf ? "fairtrade.config." + key : "fairtrade.config.section." + key;
			if (!lang.containsKey(labelKey)) {
				missing.add(language + ": " + labelKey);
			}

			if (!leaf) {
				try {
					collect(field.get(target), key, lang, language, missing);
				} catch (IllegalAccessException e) {
					throw new AssertionError(e);
				}
			}
		}
	}
}
