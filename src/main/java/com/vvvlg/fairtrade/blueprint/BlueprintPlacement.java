package com.vvvlg.fairtrade.blueprint;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Rotation;

/**
 * Where a blueprint stands in the world: the lowest north-west corner of its box and how it is turned. Cells turn the
 * way structures do, and so do the blocks ({@code BlockState.rotate}).
 *
 * @param width  the blueprint's size along x before turning
 * @param depth  the blueprint's size along z before turning
 */
public record BlueprintPlacement(BlockPos origin, Rotation rotation, int width, int depth) {
	public static BlueprintPlacement of(BlockPos origin, Rotation rotation, BlueprintShape shape) {
		return new BlueprintPlacement(origin.immutable(), rotation, shape.width(), shape.depth());
	}

	/** Where cell (x, y, z) of the blueprint lands. */
	public BlockPos world(int x, int y, int z) {
		return switch (this.rotation) {
			case NONE -> this.origin.offset(x, y, z);
			case CLOCKWISE_90 -> this.origin.offset(this.depth - 1 - z, y, x);
			case CLOCKWISE_180 -> this.origin.offset(this.width - 1 - x, y, this.depth - 1 - z);
			case COUNTERCLOCKWISE_90 -> this.origin.offset(z, y, this.width - 1 - x);
		};
	}

	private boolean sideways() {
		return this.rotation == Rotation.CLOCKWISE_90 || this.rotation == Rotation.COUNTERCLOCKWISE_90;
	}

	/** Size along x in the world, turned. */
	public int turnedWidth() {
		return this.sideways() ? this.depth : this.width;
	}

	/** Size along z in the world, turned. */
	public int turnedDepth() {
		return this.sideways() ? this.width : this.depth;
	}
}
