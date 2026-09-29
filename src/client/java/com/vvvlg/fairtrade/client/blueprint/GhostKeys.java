package com.vvvlg.fairtrade.client.blueprint;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Keys for the blueprint ghost's layers, as Litematica has them: Page Up and Page Down go a layer up and down, Home
 * switches between all layers, only this layer and every layer up to this one. The mod loaders register them in a
 * category of their own; Fabric and NeoForge register categories differently, so they make it.
 */
public final class GhostKeys {
	public static final Identifier CATEGORY = FairTrade.id("blueprints");

	private static @Nullable KeyMapping layerUp;
	private static @Nullable KeyMapping layerDown;
	private static @Nullable KeyMapping layers;

	private GhostKeys() {
	}

	/** Makes the keys in the given category, for the mod loader to register. */
	public static List<KeyMapping> create(KeyMapping.Category category) {
		layerUp = new KeyMapping("key.fairtrade.ghost_layer_up", InputConstants.KEY_PAGEUP, category);
		layerDown = new KeyMapping("key.fairtrade.ghost_layer_down", InputConstants.KEY_PAGEDOWN, category);
		layers = new KeyMapping("key.fairtrade.ghost_layers", InputConstants.KEY_HOME, category);
		return List.of(layerUp, layerDown, layers);
	}

	/** The keys themselves, for tests: up, down, layers. */
	public static List<KeyMapping> keys() {
		return layerUp == null || layerDown == null || layers == null ? List.of() : List.of(layerUp, layerDown, layers);
	}

	/** How many times each key was pressed since the last tick: up, down, layers. */
	static int[] presses() {
		return new int[] {count(layerUp), count(layerDown), count(layers)};
	}

	private static int count(@Nullable KeyMapping key) {
		int count = 0;
		while (key != null && key.consumeClick()) {
			count++;
		}

		return count;
	}
}
