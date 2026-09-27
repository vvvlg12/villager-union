package com.vvvlg.fairtrade.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The building a store (tier 3) needs, around a workstation, for tests: plank floor and roof, stone brick walls on
 * three sides with two windows and a gate, a slab counter and a flower pot. The front, north of the workstation
 * where the villager stands, stays open. Each profession adds its signature items itself.
 */
final class Stores {
	private Stores() {
	}

	static void room(ServerLevel level, BlockPos anchor) {
		for (int x = -3; x <= 3; x++) {
			for (int z = -2; z <= 4; z++) {
				level.setBlockAndUpdate(anchor.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState());
				level.setBlockAndUpdate(anchor.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
			}
		}

		for (int y = 0; y <= 3; y++) {
			for (int z = -2; z <= 4; z++) {
				level.setBlockAndUpdate(anchor.offset(-3, y, z), Blocks.STONE_BRICKS.defaultBlockState());
				level.setBlockAndUpdate(anchor.offset(3, y, z), Blocks.STONE_BRICKS.defaultBlockState());
			}

			for (int x = -2; x <= 2; x++) {
				level.setBlockAndUpdate(anchor.offset(x, y, 4), Blocks.STONE_BRICKS.defaultBlockState());
			}
		}

		level.setBlockAndUpdate(anchor.offset(3, 1, 0), Blocks.GLASS_PANE.defaultBlockState());
		level.setBlockAndUpdate(anchor.offset(3, 1, 1), Blocks.GLASS_PANE.defaultBlockState());
		BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
		level.setBlockAndUpdate(anchor.offset(3, 0, 2), door);
		level.setBlockAndUpdate(anchor.offset(3, 1, 2), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		level.setBlockAndUpdate(anchor.offset(-2, 0, -1), Blocks.OAK_SLAB.defaultBlockState());
		level.setBlockAndUpdate(anchor.offset(2, 0, -1), Blocks.OAK_SLAB.defaultBlockState());
		level.setBlockAndUpdate(anchor.offset(1, 0, 3), Blocks.POTTED_POPPY.defaultBlockState());
	}
}
