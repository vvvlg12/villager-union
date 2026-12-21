package com.vvvlg.fairtrade.fish;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Block;

/** A wall band member as an item: its name is its kind's (the drummer crab, the bass frog, the cymbal turtle). */
public class BandMemberItem extends BlockItem {
	public BandMemberItem(Block block, Properties properties) {
		super(block, properties);
	}

	/** The kind of band member a stack puts up, by its block state; the crab by default. */
	public static BandKind kind(ItemStack stack) {
		BlockItemStateProperties state = stack.get(DataComponents.BLOCK_STATE);
		String name = state == null ? null : state.properties().get(BandMemberBlock.KIND.getName());
		for (BandKind kind : BandKind.values()) {
			if (kind.getSerializedName().equals(name)) {
				return kind;
			}
		}

		return BandKind.CRAB;
	}

	@Override
	public Component getName(ItemStack stack) {
		return Component.translatable("block.fairtrade.band_member." + kind(stack).getSerializedName());
	}
}
