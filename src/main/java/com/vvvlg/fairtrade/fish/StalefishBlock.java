package com.vvvlg.fairtrade.fish;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The Stalefish: a singing fish that hung over a campfire as a legend and dried. It sings no more; it plays chess. A
 * click opens a game against it (see {@link Stalefish}). Hung on a wall like the singing fish, no block entity: the games
 * are the server's, by player.
 */
public class StalefishBlock extends HorizontalDirectionalBlock {
	private static final VoxelShape SHAPE_NORTH = Block.box(0.5, 1.8, 11.0, 15.5, 14.2, 16.0);
	private static final VoxelShape SHAPE_SOUTH = Block.box(0.5, 1.8, 0.0, 15.5, 14.2, 5.0);
	private static final VoxelShape SHAPE_WEST = Block.box(11.0, 1.8, 0.5, 16.0, 14.2, 15.5);
	private static final VoxelShape SHAPE_EAST = Block.box(0.0, 1.8, 0.5, 5.0, 14.2, 15.5);

	public StalefishBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(StalefishBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction face = context.getClickedFace();
		if (face.getAxis().isVertical()) {
			return null;
		}

		BlockState state = this.defaultBlockState().setValue(FACING, face);
		return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		Direction facing = state.getValue(FACING);
		BlockPos wall = pos.relative(facing.getOpposite());
		return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
		BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		if (direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)) {
			return Blocks.AIR.defaultBlockState();
		}

		return super.updateShape(state, level, ticks, pos, direction, neighborPos, neighborState, random);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return switch (state.getValue(FACING)) {
			case SOUTH -> SHAPE_SOUTH;
			case WEST -> SHAPE_WEST;
			case EAST -> SHAPE_EAST;
			default -> SHAPE_NORTH;
		};
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (player instanceof ServerPlayer serverPlayer) {
			Stalefish.open(serverPlayer, pos);
		}

		return InteractionResult.SUCCESS;
	}
}
