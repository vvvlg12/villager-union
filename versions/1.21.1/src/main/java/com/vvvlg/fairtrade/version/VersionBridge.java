package com.vvvlg.fairtrade.version;

import com.mojang.serialization.MapCodec;

import java.util.List;
import java.util.function.Function;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.saveddata.maps.MapDecorationType;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * The few calls that differ between the Minecraft versions the mod is built for. Every version has its own copy
 * of this class under versions/&lt;version&gt;/src; this one is for 1.21.1.
 */
public final class VersionBridge {
	private VersionBridge() {
	}

	/** Sets the front text of a sign, the same line on the filtered side. */
	public static void setFrontText(SignBlockEntity sign, List<Component> lines, DyeColor color, boolean glowing) {
		Component[] messages = lines.toArray(Component[]::new);
		sign.setText(new SignText(messages, messages, color, glowing), true);
	}

	/** Every block asks for a codec of its type. */
	public static <B extends Block> MapCodec<B> blockCodec(Function<BlockBehaviour.Properties, B> factory) {
		return BlockBehaviour.simpleCodec(factory);
	}

	/** 1.21.1 has no item model component (1.21.2+): the item keeps the model of its kind (paper). */
	public static void itemModel(ItemStack stack, ResourceLocation model) {
	}

	/** The custom model data of a cracked bell: the bell model (assets/minecraft/models/item/bell.json here) switches to the mod's. */
	public static final int CRACKED_BELL = 73_001;

	/** Shows a cracked bell (see CrackedBell) with the mod's model of it: by custom model data, 1.21.1 has no item model component. */
	public static void bellModel(ItemStack stack, ResourceLocation model) {
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(CRACKED_BELL));
	}

	/** The structure templates (structure blocks' .nbt) the server knows. */
	public static StructureTemplateManager templates(MinecraftServer server) {
		return server.getStructureManager();
	}

	/** A map icon of the mod: drawn on item frames too, not counted. */
	public static MapDecorationType mapDecoration(ResourceLocation asset) {
		return new MapDecorationType(asset, true, -1, false, false);
	}
}
