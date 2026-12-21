package com.vvvlg.fairtrade.fish;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/** The singing fish as an item: a fancy one (sold by master fishermen) is called the deluxe singing fish. */
public class SingingFishItem extends BlockItem {
	public SingingFishItem(Block block, Properties properties) {
		super(block, properties);
	}

	/** Whether a stack is a fancy fish, by the block state it puts up. */
	public static boolean fancy(ItemStack stack) {
		BlockItemStateProperties state = stack.get(DataComponents.BLOCK_STATE);
		return state != null && "true".equals(state.properties().get(SingingFishBlock.FANCY.getName()));
	}

	@Override
	public Component getName(ItemStack stack) {
		return fancy(stack) ? Component.translatable("block.fairtrade.singing_fish.deluxe") : super.getName(stack);
	}
}
