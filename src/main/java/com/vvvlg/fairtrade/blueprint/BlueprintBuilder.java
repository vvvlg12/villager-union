package com.vvvlg.fairtrade.blueprint;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.network.BuildBlueprintPayload;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Builds a blueprint at once where its ghost stands, for players in creative mode ({@link InstantBuild}). Blocks go in
 * without updates first, then take their shape from their neighbours (fences join, panes connect), as structures do.
 * Blocks holding something (chests, bells with laws) are left where they are.
 */
public final class BlueprintBuilder {
	/** The building must be this close to the player: no building in someone else's village from afar. */
	private static final double REACH = 64.0;
	private static final int COOLDOWN_TICKS = 20;
	private static final Map<ServerPlayer, Long> LAST_BUILD = new WeakHashMap<>();

	private BlueprintBuilder() {
	}

	public static boolean allowed(ServerPlayer player, InstantBuild rule) {
		return player.isCreative() && switch (rule) {
			case CREATIVE -> true;
			case OPERATORS -> Ownership.isOperator(player);
			case NEVER -> false;
		};
	}

	/** A player asked to build the blueprint where its ghost stands. */
	public static void build(ServerPlayer player, BuildBlueprintPayload request) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.blueprints.enabled) {
			return;
		}

		if (!allowed(player, config.blueprints.buildNow)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.build.not_allowed"));
			return;
		}

		long now = player.level().getGameTime();
		Long last = LAST_BUILD.get(player);
		if (last != null && now >= last && now - last < COOLDOWN_TICKS) {
			return;
		}

		Blueprint blueprint = BlueprintManager.INSTANCE.find(request.id()).orElse(null);
		if (blueprint == null) {
			return;
		}

		BlueprintPlacement placement = BlueprintPlacement.of(request.origin(), request.rotation(), blueprint.shape());
		Vec3 middle = Vec3.atBottomCenterOf(request.origin()).add(placement.turnedWidth() / 2.0, 0, placement.turnedDepth() / 2.0);
		if (player.position().distanceToSqr(middle) > REACH * REACH) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.build.too_far"));
			return;
		}

		LAST_BUILD.put(player, now);
		int changed = build(player.level(), blueprint.shape(), placement);
		player.sendOverlayMessage(ServerText.tr("fairtrade.build.done", changed));
	}

	/** Puts the blueprint's blocks in place; returns how many blocks changed. */
	public static int build(ServerLevel level, BlueprintShape shape, BlueprintPlacement placement) {
		List<BlockPos> changed = new ArrayList<>();
		for (int y = 0; y < shape.height(); y++) {
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, y, z);
					BlockPos pos = placement.world(x, y, z);
					if (state == null || !level.isLoaded(pos)) {
						continue;
					}

					BlockState wanted = state.rotate(placement.rotation());
					BlockState there = level.getBlockState(pos);
					if (there == wanted || level.getBlockEntity(pos) != null) {
						continue;
					}

					if (level.setBlock(pos, wanted, Block.UPDATE_CLIENTS)) {
						changed.add(pos);
					}
				}
			}
		}

		for (BlockPos pos : changed) {
			BlockState state = level.getBlockState(pos);
			BlockState shaped = Block.updateFromNeighbourShapes(state, level, pos);
			if (shaped != state) {
				level.setBlock(pos, shaped, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}

			level.updateNeighborsAt(pos, shaped.getBlock());
		}

		return changed.size();
	}
}
