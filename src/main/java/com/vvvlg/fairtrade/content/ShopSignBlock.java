package com.vvvlg.fairtrade.content;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * Shop sign: shows OPEN while the owner of the workstation next to it is at the shop, CLOSED otherwise.
 * Emits a redstone signal while open; a comparator reads the shop tier (0-3).
 * Only existing signs update, via their own scheduled tick, never a global one.
 */
public class ShopSignBlock extends HorizontalDirectionalBlock {
	public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
	public static final IntegerProperty TIER = IntegerProperty.create("tier", 0, 3);
	/** Ticks between updates: 1.5 seconds. */
	public static final int UPDATE_INTERVAL = 30;

	private static final VoxelShape SHAPE_NORTH_SOUTH = Block.box(1, 0, 6, 15, 15, 10);
	private static final VoxelShape SHAPE_EAST_WEST = Block.box(6, 0, 1, 10, 15, 15);

	public ShopSignBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any()
			.setValue(FACING, Direction.NORTH)
			.setValue(OPEN, false)
			.setValue(TIER, 0));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(ShopSignBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, OPEN, TIER);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		// The painted side faces the player who placed it.
		return this.defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(FACING).getAxis() == Direction.Axis.X ? SHAPE_EAST_WEST : SHAPE_NORTH_SOUTH;
	}

	@Override
	protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (!oldState.is(this)) {
			level.scheduleTick(pos, this, 2);
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockState updated = ShopSigns.refresh(state, level, pos);
		if (updated != state) {
			// UPDATE_ALL notifies neighbours and comparators of the new signal.
			level.setBlock(pos, updated, Block.UPDATE_ALL);
			if (updated.getValue(OPEN) != state.getValue(OPEN) && ConfigManager.get().effects.signClick) {
				level.playSound(null, pos, updated.getValue(OPEN) ? SoundEvents.WOODEN_BUTTON_CLICK_ON : SoundEvents.WOODEN_BUTTON_CLICK_OFF,
					SoundSource.BLOCKS, 0.5F, updated.getValue(OPEN) ? 0.8F : 0.6F);
			}
		}

		level.scheduleTick(pos, this, UPDATE_INTERVAL);
	}

	@Override
	protected boolean isSignalSource(BlockState state) {
		return true;
	}

	@Override
	protected int ownSignal(BlockState state, BlockGetter level, BlockPos pos) {
		return state.getValue(OPEN) ? 15 : 0;
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return state.getValue(TIER);
	}
}
