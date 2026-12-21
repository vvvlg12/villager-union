package com.vvvlg.fairtrade.fish;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * The singing fish, hung on a wall (see {@link SingingFish}). Its kind comes from the item (the fish it was crafted
 * from), as a block state, so the item's block state component carries it both ways. A click presses its button,
 * a sneaking click picks the next song, redstone dust in hand charges it; a redstone signal presses the button too.
 */
public class SingingFishBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public static final EnumProperty<FishKind> KIND = EnumProperty.create("kind", FishKind.class);
	/** A fancy fish (sold by master fishermen) sings every song; a plain one (crafted) is the game's own fish and knows one. */
	public static final BooleanProperty FANCY = BooleanProperty.create("fancy");
	private static final VoxelShape SHAPE_NORTH = Block.box(0.5, 2.5, 11.0, 15.5, 14.0, 16.0);
	private static final VoxelShape SHAPE_SOUTH = Block.box(0.5, 2.5, 0.0, 15.5, 14.0, 5.0);
	private static final VoxelShape SHAPE_WEST = Block.box(11.0, 2.5, 0.5, 16.0, 14.0, 15.5);
	private static final VoxelShape SHAPE_EAST = Block.box(0.0, 2.5, 0.5, 5.0, 14.0, 15.5);

	public SingingFishBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, FishKind.COD).setValue(FANCY, false));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(SingingFishBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, KIND, FANCY);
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

	/** Whoever hung it answers for its night songs started by redstone. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (placer instanceof Player player && level.getBlockEntity(pos) instanceof SingingFishBlockEntity fish) {
			fish.memory.owner = player.getUUID().toString();
			fish.setChanged();
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)
			|| !(level.getBlockEntity(pos) instanceof SingingFishBlockEntity fish)) {
			return InteractionResult.SUCCESS;
		}

		ItemStack held = player.getMainHandItem();
		if (held.is(Items.REDSTONE) && SingingFish.charge(serverLevel, pos, fish, player, held)) {
			return InteractionResult.SUCCESS;
		}

		if (held.is(Items.CLOCK) && SingingFish.alarm(serverLevel, pos, fish, player)) {
			return InteractionResult.SUCCESS;
		}

		if (held.is(Items.HONEY_BOTTLE) && SingingFish.honey(serverLevel, pos, fish, player, held)) {
			return InteractionResult.SUCCESS;
		}

		if (held.getItem() instanceof SongSheet && SingingFish.learn(serverLevel, pos, state, fish, player, held)) {
			return InteractionResult.SUCCESS;
		}

		// Any lightning rod, copper of whatever age: an antenna.
		if (net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).getPath().endsWith("lightning_rod") && SingingFish.radio(serverLevel, pos, fish, player)) {
			return InteractionResult.SUCCESS;
		}

		if (player.isSecondaryUseActive()) {
			SingingFish.cycle(serverLevel, pos, state, fish, serverPlayer);
		} else {
			SingingFish.press(serverLevel, pos, state, fish, serverPlayer);
		}

		return InteractionResult.SUCCESS;
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return true;
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return level.getBlockEntity(pos) instanceof SingingFishBlockEntity fish ? SingingFish.signal(fish, level.getGameTime()) : 0;
	}

	@Override
	public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SingingFishBlockEntity(pos, state);
	}

	@Override
	public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != FairTradeContent.singingFishEntity()) {
			return null;
		}

		return (tickLevel, pos, tickState, entity) -> SingingFish.tick((ServerLevel) tickLevel, pos, tickState, (SingingFishBlockEntity) entity);
	}
}
