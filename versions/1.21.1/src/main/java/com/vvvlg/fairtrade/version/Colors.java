package com.vvvlg.fairtrade.version;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * The colour families 26.x gathers in Blocks.WOOL.pick(color): on 1.21.1 each colour is a block of its own. The shared
 * sources are sent here (port.java.replace).
 */
public final class Colors {
	private Colors() {
	}

	private static Block block(DyeColor color, String kind) {
		return BuiltInRegistries.BLOCK.get(ResourceLocation.withDefaultNamespace(color.getName() + "_" + kind));
	}

	public static Block wool(DyeColor color) {
		return block(color, "wool");
	}

	public static Block carpet(DyeColor color) {
		return block(color, "carpet");
	}

	public static Block bed(DyeColor color) {
		return block(color, "bed");
	}

	public static Block candle(DyeColor color) {
		return block(color, "candle");
	}

	public static Block wallBanner(DyeColor color) {
		return block(color, "wall_banner");
	}

	public static Item bannerItem(DyeColor color) {
		return block(color, "banner").asItem();
	}

	public static Item woolItem(DyeColor color) {
		return wool(color).asItem();
	}
}
