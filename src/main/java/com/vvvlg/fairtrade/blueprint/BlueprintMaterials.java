package com.vvvlg.fairtrade.blueprint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractCauldronBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/** What a player needs in hand to build a blueprint: the items its blocks are placed from. */
public final class BlueprintMaterials {
	private BlueprintMaterials() {
	}

	/** An item and how many of it, more than a stack holds. */
	public record Material(Item item, int count) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Material> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.registry(Registries.ITEM), Material::item,
			ByteBufCodecs.VAR_INT, Material::count,
			Material::new
		);
	}

	/** Every item the building takes, the most needed first. */
	public static List<Material> of(BlueprintShape shape) {
		Map<Item, Integer> totals = new LinkedHashMap<>();
		shape.counts().forEach((state, cells) -> {
			for (ItemStack stack : items(state)) {
				totals.merge(stack.getItem(), stack.getCount() * cells, Integer::sum);
			}
		});

		List<Material> materials = new ArrayList<>();
		totals.forEach((item, count) -> materials.add(new Material(item, count)));
		materials.sort(Comparator.comparingInt(Material::count).reversed()
			.thenComparing(material -> BuiltInRegistries.ITEM.getKey(material.item()).toString()));
		return materials;
	}

	/**
	 * The items one block is placed from: a double slab is two slabs, a door counts once (for its lower half), a
	 * potted fern is a pot and a fern, water is a bucket. Blocks no item places (fire, portals) take nothing.
	 */
	public static List<ItemStack> items(BlockState state) {
		if (state.is(Blocks.WATER) || state.is(Blocks.LAVA)) {
			boolean source = state.getValue(BlockStateProperties.LEVEL) == 0;
			return source ? List.of(new ItemStack(state.is(Blocks.WATER) ? Items.WATER_BUCKET : Items.LAVA_BUCKET)) : List.of();
		}

		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF) && state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
			|| state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
			return List.of();
		}

		if (state.getBlock() instanceof FlowerPotBlock pot && pot.getPotted() != Blocks.AIR) {
			return List.of(new ItemStack(Items.FLOWER_POT), new ItemStack(pot.getPotted().asItem()));
		}

		// A filled cauldron has no item of its own: a cauldron and a bucket of what is in it.
		if (state.getBlock() instanceof AbstractCauldronBlock && !state.is(Blocks.CAULDRON)) {
			Item filling = state.is(Blocks.WATER_CAULDRON) ? Items.WATER_BUCKET : state.is(Blocks.LAVA_CAULDRON) ? Items.LAVA_BUCKET
				: state.is(Blocks.POWDER_SNOW_CAULDRON) ? Items.POWDER_SNOW_BUCKET : null;
			return filling == null ? List.of(new ItemStack(Items.CAULDRON)) : List.of(new ItemStack(Items.CAULDRON), new ItemStack(filling));
		}

		// Farmland and paths are dirt with a hoe or a shovel taken to it.
		if (state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH)) {
			return List.of(new ItemStack(Items.DIRT));
		}

		Item item = state.getBlock().asItem();
		if (item == Items.AIR) {
			return List.of();
		}

		int count = 1;
		if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
			count = 2;
		} else if (state.hasProperty(BlockStateProperties.CANDLES)) {
			count = state.getValue(BlockStateProperties.CANDLES);
		} else if (state.hasProperty(BlockStateProperties.PICKLES)) {
			count = state.getValue(BlockStateProperties.PICKLES);
		} else if (state.hasProperty(BlockStateProperties.EGGS)) {
			count = state.getValue(BlockStateProperties.EGGS);
		} else if (state.is(Blocks.SNOW)) {
			count = state.getValue(BlockStateProperties.LAYERS);
		}

		return List.of(new ItemStack(item, count));
	}
}
