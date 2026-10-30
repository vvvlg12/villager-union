package com.vvvlg.fairtrade.content;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.market.BoardSignal;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.market.MarketMap;
import com.vvvlg.fairtrade.version.VersionBridge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * Market board: right-click lists the traders around it (see {@link MarketBoard}); with an empty map it makes the market
 * map ({@link MarketMap}). A comparator reads how many shops round it are open ({@link BoardSignal}).
 */
public class MarketBoardBlock extends HorizontalDirectionalBlock {
	private static final VoxelShape SHAPE_NORTH_SOUTH = Block.box(0, 0, 6, 16, 16, 10);
	private static final VoxelShape SHAPE_EAST_WEST = Block.box(6, 0, 0, 10, 16, 16);

	public MarketBoardBlock(BlockBehaviour.Properties properties) {
		super(properties);
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH));
	}

	/** Minecraft 26.2 asks every block for a codec of its type; in 26.3 this overrides nothing. */
	protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
		return VersionBridge.blockCodec(MarketBoardBlock::new);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING);
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		// The notices face the player who placed it.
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

	/** A board the world put up was never placed: a random tick starts its round of counts. */
	@Override
	protected boolean isRandomlyTicking(BlockState state) {
		return true;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (!level.getBlockTicks().hasScheduledTick(pos, this)) {
			level.scheduleTick(pos, this, 2);
		}
	}

	/** Counts the open shops round it for the comparators (see {@link BoardSignal}), every market_board.signal_seconds. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (BoardSignal.recount(level, pos)) {
			level.updateNeighbourForOutputSignal(pos, this);
		}

		level.scheduleTick(pos, this, ConfigManager.get().marketBoard.signalSeconds * 20);
	}

	@Override
	protected boolean hasAnalogOutputSignal(BlockState state) {
		return BoardSignal.enabled();
	}

	@Override
	protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
		return BoardSignal.signal(level, pos);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		if (player instanceof ServerPlayer serverPlayer) {
			// An empty map in hand becomes the market map; otherwise the board lists the traders.
			InteractionHand hand = player.getMainHandItem().is(Items.MAP) ? InteractionHand.MAIN_HAND
				: player.getOffhandItem().is(Items.MAP) ? InteractionHand.OFF_HAND : null;
			if (hand == null || !MarketMap.make(serverPlayer, pos, hand, ConfigManager.get())) {
				MarketBoard.open(serverPlayer, pos);
			}
		}

		return InteractionResult.SUCCESS;
	}
}
