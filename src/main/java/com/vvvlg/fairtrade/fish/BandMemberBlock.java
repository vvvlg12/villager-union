package com.vvvlg.fairtrade.fish;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * A member of the wall band (a drummer crab, a bass frog, a turtle with cymbals), hung on a wall near a singing fish: when
 * the fish sings it plays along (see {@link SingingFish#band}). Its pose is a block state, 0 at rest and 1 or 2 on the
 * beats it moves between, so it needs no block entity. A click makes it play one hit.
 */
public class BandMemberBlock extends HorizontalDirectionalBlock {
	public static final EnumProperty<BandKind> KIND = EnumProperty.create("kind", BandKind.class);
	/** 0 at rest; 1 and 2, the two poses of a beat. */
	public static final IntegerProperty POSE = IntegerProperty.create("pose", 0, 2);
	private static final VoxelShape SHAPE_NORTH = Block.box(0.5, 1.8, 9.0, 15.5, 14.2, 16.0);
	private static final VoxelShape SHAPE_SOUTH = Block.box(0.5, 1.8, 0.0, 15.5, 14.2, 7.0);
	private static final VoxelShape SHAPE_WEST = Block.box(9.0, 1.8, 0.5, 16.0, 14.2, 15.5);
	private static final VoxelShape SHAPE_EAST = Block.box(0.0, 1.8, 0.5, 7.0, 14.2, 15.5);

	public BandMemberBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, BandKind.CRAB).setValue(POSE, 0));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(BandMemberBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, KIND, POSE);
	}

	/** On the side of a block, looking away from it. */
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

	/** A click: one hit of its instrument, and its beat. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (level instanceof ServerLevel serverLevel) {
			BandKind kind = state.getValue(KIND);
			NoteBlockInstrument instrument = switch (kind) {
				case CRAB -> NoteBlockInstrument.BASEDRUM;
				case FROG -> NoteBlockInstrument.BASS;
				case TURTLE -> NoteBlockInstrument.CHIME;
			};
			serverLevel.playSound(null, pos, instrument.getSoundEvent().value(), SoundSource.RECORDS, 0.8F, kind == BandKind.FROG ? 0.8F : 1.0F);
			if (kind == BandKind.TURTLE) {
				serverLevel.playSound(null, pos, NoteBlockInstrument.HAT.getSoundEvent().value(), SoundSource.RECORDS, 0.6F, 1.2F);
			}

			serverLevel.setBlockAndUpdate(pos, state.setValue(POSE, 1));
			serverLevel.scheduleTick(pos, this, 4);
		}

		return InteractionResult.SUCCESS;
	}

	/** After its hit it is at rest again (a fish that sings sets the pose again on the next beat). */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(POSE) != 0) {
			level.setBlockAndUpdate(pos, state.setValue(POSE, 0));
		}
	}
}
