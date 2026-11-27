package com.vvvlg.fairtrade.version;

import com.mojang.serialization.MapCodec;

import java.util.List;
import java.util.function.Function;

import net.minecraft.core.HolderSet;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The few calls that differ between the Minecraft versions the mod is built for. Every version has its own copy
 * of this class under versions/&lt;version&gt;/src; this one is for 26.3.
 */
public final class VersionBridge {
	private VersionBridge() {
	}

	/** Sets the front text of a sign, the same line on the filtered side. */
	public static void setFrontText(SignBlockEntity sign, List<Component> lines, DyeColor color, boolean glowing) {
		sign.setText(new SignText(lines, lines, color, glowing), SignTextSlot.FRONT);
	}

	/** 26.3 has no block codecs: nothing calls a block's codec(). */
	public static <B extends Block> MapCodec<B> blockCodec(Function<BlockBehaviour.Properties, B> factory) {
		throw new UnsupportedOperationException("Minecraft 26.3 has no block codecs");
	}

	/** The trades a villager of a level picks its offers from. */
	public static HolderSet<VillagerTrade> trades(TradeSet set) {
		return set.trades();
	}

	/** Shows the item with one of the mod's models (only with the mod's content on: every client has the models then). */
	public static void itemModel(ItemStack stack, Identifier model) {
		stack.set(DataComponents.ITEM_MODEL, model);
	}

	/** Shows a cracked bell (see CrackedBell) with the mod's model of it; the same as {@link #itemModel} here. */
	public static void bellModel(ItemStack stack, Identifier model) {
		itemModel(stack, model);
	}

	/** The structure templates (structure blocks' .nbt) the server knows. */
	public static StructureTemplateManager templates(MinecraftServer server) {
		return server.getStructureTemplateManager();
	}

	/** A map icon of the mod: drawn on item frames too, not counted. 26.3 has no map colour or exploration flag. */
	public static MapDecorationType mapDecoration(Identifier asset) {
		return new MapDecorationType(asset, true, false);
	}
}
