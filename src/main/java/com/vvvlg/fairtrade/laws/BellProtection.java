package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;

import org.jspecify.annotations.Nullable;

/**
 * Owned bells can be made to survive explosions and withers (explosion_proof_owned_bells). A bell hangs on the block
 * next to it (or stands on the one below) and drops when that block goes, so that block is spared as well; the other
 * blocks round the bell are not, so a bell put against someone's wall doesn't shield the wall. A bell with a rally
 * going on is spared the same way, owned or not: the rally would be gone with it.
 */
public final class BellProtection {
	private BellProtection() {
	}

	/** Whether an explosion or a wither must leave this block alone. */
	public static boolean isProtected(BlockGetter level, BlockPos pos, BlockState state) {
		FairTradeConfig.Laws config = ConfigManager.get().laws;
		boolean owned = config.enabled && config.explosionProofOwnedBells;
		if (state.is(Blocks.BELL)) {
			return owned && (ownedLaws(level, pos) != null || villageBell(level, pos)) || rallying(level, pos);
		}

		BlockPos bell = bellHeldBy(level, pos);
		return bell != null && (owned && (ownedLaws(level, bell) != null || villageBell(level, bell)) || rallying(level, bell));
	}

	/** A free bell a village meets at, guarded like an owned one (ownership.protect_village_bells). */
	private static boolean villageBell(BlockGetter level, BlockPos bell) {
		FairTradeConfig.Ownership config = ConfigManager.get().ownership;
		return config.enabled && config.protectVillageBells && level instanceof ServerLevel server && Union.villagersOf(server, bell).stream().anyMatch(v -> !v.isBaby());
	}

	/** The owned bell this block holds up, or null. */
	public static @Nullable BlockPos ownedBellAround(BlockGetter level, BlockPos pos) {
		BlockPos bell = bellHeldBy(level, pos);
		return bell != null && ownedLaws(level, bell) != null ? bell : null;
	}

	/** A bell, owned or not, that this block holds up (the bell drops if the block goes), or null. */
	public static @Nullable BlockPos bellHeldBy(BlockGetter level, BlockPos pos) {
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = pos.relative(direction);
			BlockState state = level.getBlockState(neighbor);
			if (state.is(Blocks.BELL) && state.hasProperty(BellBlock.ATTACHMENT)
				&& supportSides(state.getValue(BellBlock.ATTACHMENT), state.getValue(BellBlock.FACING)).contains(direction.getOpposite())) {
				return neighbor;
			}
		}

		return null;
	}

	/**
	 * The sides of a bell its holders are on: below for one on the floor, above for one hanging from the ceiling, the
	 * way it faces for one on a wall, and both ways for one between two walls.
	 */
	static List<Direction> supportSides(BellAttachType attachment, Direction facing) {
		return switch (attachment) {
			case FLOOR -> List.of(Direction.DOWN);
			case CEILING -> List.of(Direction.UP);
			case SINGLE_WALL -> List.of(facing);
			case DOUBLE_WALL -> List.of(facing, facing.getOpposite());
		};
	}

	/** Whether a rally is going on at this bell. */
	public static boolean rallying(BlockGetter level, BlockPos bell) {
		if (!Union.enabled() || !(level instanceof ServerLevel serverLevel)) {
			return false;
		}

		UnionState state = Union.peek(serverLevel, bell);
		return state != null && state.activeRally().isPresent();
	}

	private static @Nullable VillageLaws ownedLaws(BlockGetter level, BlockPos bell) {
		VillageLaws laws = level.getBlockEntity(bell) instanceof BellBlockEntity entity ? Laws.VILLAGE_LAWS.get(entity) : null;
		return laws != null && laws.isOwned() ? laws : null;
	}
}
