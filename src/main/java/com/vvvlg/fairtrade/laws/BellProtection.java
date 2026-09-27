package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/**
 * Owned bells can be made to survive explosions and withers (explosion_proof_owned_bells). A bell hangs on the block
 * next to it and drops when that block goes, so the blocks right around an owned bell are spared as well.
 */
public final class BellProtection {
	private BellProtection() {
	}

	/** Whether an explosion or a wither must leave this block alone. */
	public static boolean isProtected(BlockGetter level, BlockPos pos, BlockState state) {
		FairTradeConfig.Laws config = ConfigManager.get().laws;
		if (!config.enabled || !config.explosionProofOwnedBells) {
			return false;
		}

		return state.is(Blocks.BELL) ? ownedLaws(level, pos) != null : ownedBellAround(level, pos) != null;
	}

	/** The laws of an owned bell right next to this block (which may be what holds it up), or null. */
	public static @Nullable BlockPos ownedBellAround(BlockGetter level, BlockPos pos) {
		for (Direction direction : Direction.values()) {
			BlockPos neighbor = pos.relative(direction);
			if (level.getBlockState(neighbor).is(Blocks.BELL) && ownedLaws(level, neighbor) != null) {
				return neighbor;
			}
		}

		return null;
	}

	private static @Nullable VillageLaws ownedLaws(BlockGetter level, BlockPos bell) {
		VillageLaws laws = level.getBlockEntity(bell) instanceof BellBlockEntity entity ? entity.getAttached(Laws.VILLAGE_LAWS) : null;
		return laws != null && laws.isOwned() ? laws : null;
	}
}
