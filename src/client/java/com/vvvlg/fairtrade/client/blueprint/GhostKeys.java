package com.vvvlg.fairtrade.client.blueprint;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.FairTrade;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Keys for the blueprint ghost, in a category of their own in Controls. Fabric and NeoForge register categories
 * differently, so the mod loaders make the category and register the keys.
 */
public final class GhostKeys {
	public static final Identifier CATEGORY = FairTrade.id("blueprints");

	/** What each key does, and the key it has until the player changes it. */
	public enum Key {
		/** A layer up (Page Up, as in Litematica). */
		LAYER_UP(InputConstants.KEY_PAGEUP),
		LAYER_DOWN(InputConstants.KEY_PAGEDOWN),
		/** All layers, only one, every layer up to one. */
		LAYERS(InputConstants.KEY_HOME),
		/** Straight to the next layer still to build. */
		NEXT_LAYER(InputConstants.KEY_K),
		/** The axis the arrows move the ghost along: X, Y, Z, none. */
		MOVE_AXIS(InputConstants.KEY_N),
		MOVE_PLUS(InputConstants.KEY_RIGHT),
		MOVE_MINUS(InputConstants.KEY_LEFT),
		/** The up and down arrows move it too, whichever the player reaches for. */
		MOVE_PLUS_2(InputConstants.KEY_UP),
		MOVE_MINUS_2(InputConstants.KEY_DOWN),
		/** The panel of materials still needed. */
		MATERIALS(InputConstants.KEY_M),
		/** Who sees the ghost besides the player. */
		SHARE(InputConstants.KEY_J);

		final int defaultKey;

		Key(int defaultKey) {
			this.defaultKey = defaultKey;
		}

		String translationKey() {
			return "key.fairtrade.ghost_" + this.name().toLowerCase(Locale.ROOT);
		}
	}

	private static final Map<Key, KeyMapping> MAPPINGS = new EnumMap<>(Key.class);

	private GhostKeys() {
	}

	/** Makes the keys in the given category, for the mod loader to register. */
	public static List<KeyMapping> create(KeyMapping.Category category) {
		List<KeyMapping> made = new ArrayList<>();
		for (Key key : Key.values()) {
			KeyMapping mapping = new KeyMapping(key.translationKey(), key.defaultKey, category);
			MAPPINGS.put(key, mapping);
			made.add(mapping);
		}

		return made;
	}

	/** The key itself, for tests. */
	public static @Nullable KeyMapping mapping(Key key) {
		return MAPPINGS.get(key);
	}

	/** How many times each key was pressed since the last tick. */
	static Map<Key, Integer> presses() {
		Map<Key, Integer> presses = new EnumMap<>(Key.class);
		MAPPINGS.forEach((key, mapping) -> {
			int count = 0;
			while (mapping.consumeClick()) {
				count++;
			}

			presses.put(key, count);
		});
		return presses;
	}
}
