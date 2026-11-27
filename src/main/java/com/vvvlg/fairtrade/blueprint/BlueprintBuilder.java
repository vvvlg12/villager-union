package com.vvvlg.fairtrade.blueprint;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.laws.BellProtection;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.network.BuildBlueprintPayload;
import com.vvvlg.fairtrade.network.GhostDonePayload;
import com.vvvlg.fairtrade.network.PlayerCooldown;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Builds a blueprint where its ghost stands, for players in creative mode ({@link InstantBuild}): block by block over
 * {@code blueprints.build_seconds}, layer by layer from the ground up with the sound of each block going in, or at
 * once with 0. Blocks go in without updates, taking their shape from their neighbours (fences join, panes connect),
 * as structures do.
 * Blocks holding something (chests, bells with laws) are left where they are.
 */
public final class BlueprintBuilder {
	/** The building must be this close to the player: no building in someone else's village from afar. */
	private static final double REACH = 64.0;
	private static final int COOLDOWN_TICKS = 20;
	private static final Map<ServerPlayer, Long> LAST_BUILD = new WeakHashMap<>();
	/** A ghost says its building stands once a second at most: each time the server checks every block of it. */
	private static final PlayerCooldown DONE = new PlayerCooldown(20L);

	private BlueprintBuilder() {
	}

	public static boolean allowed(ServerPlayer player, InstantBuild rule) {
		return player.isCreative() && switch (rule) {
			case CREATIVE -> true;
			// Alone in a world of one's own, the player is its operator whether cheats are on or not.
			case OPERATORS -> Ownership.isOperator(player) || Ownership.isSolo(player.level().getServer());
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
		if (JOBS.stream().anyMatch(job -> job.player().equals(player.getUUID()))) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.build.busy"));
			return;
		}

		// Built at once or block by block, the same way: every block is checked as it goes in (see changeable).
		int[] skipped = new int[1];
		List<Cell> cells = cells(player, blueprint.shape(), placement, skipped);
		double seconds = config.blueprints.buildSeconds;
		int perTick = seconds <= 0 || !request.animated() ? Math.max(1, cells.size()) : Math.max(1, (int) Math.ceil(cells.size() / (seconds * 20.0)));
		JOBS.add(new Job(player.getUUID(), player.level(), cells, perTick, new LinkedHashSet<>(), new int[1], skipped));
	}

	/**
	 * A player's ghost says its building stands: if every block of it is there (the block, whichever way it is turned)
	 * and the player is at it, they built a workshop from a blueprint.
	 */
	public static void built(ServerPlayer player, GhostDonePayload done) {
		if (DONE.busy(player)) {
			return;
		}

		FairTradeConfig config = ConfigManager.get();
		Blueprint blueprint = config.enabled && config.blueprints.enabled ? BlueprintManager.INSTANCE.find(done.id()).orElse(null) : null;
		if (blueprint == null) {
			return;
		}

		BlueprintShape shape = blueprint.shape();
		BlueprintPlacement placement = BlueprintPlacement.of(done.origin(), done.rotation(), shape);
		Vec3 middle = Vec3.atBottomCenterOf(done.origin()).add(placement.turnedWidth() / 2.0, 0, placement.turnedDepth() / 2.0);
		if (player.position().distanceToSqr(middle) > REACH * REACH) {
			return;
		}

		ServerLevel level = player.level();
		for (int y = 0; y < shape.height(); y++) {
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, y, z);
					BlockPos pos = placement.world(x, y, z);
					if (state != null && !state.isAir() && (!level.isLoaded(pos) || !level.getBlockState(pos).is(state.getBlock()))) {
						return;
					}
				}
			}
		}

		FairTradeAdvancements.award(player, FairTradeAdvancements.BY_THE_BLUEPRINT);
	}

	// ---- Built block by block ------------------------------------------------------------------------------------

	/** A block to put in place, where it goes. */
	private record Cell(BlockPos pos, BlockState state) {
	}

	/**
	 * A building going up for a player.
	 *
	 * @param cells   the blocks in the order they go in
	 * @param perTick how many go in each tick, so the whole building takes about {@code blueprints.build_seconds}
	 * @param changed the blocks put in so far
	 * @param next    the next cell to put in, in an array to change it in place
	 * @param skipped how many blocks were left as they are (see changeable), in an array to count them in place
	 */
	private record Job(UUID player, ServerLevel level, List<Cell> cells, int perTick, Set<BlockPos> changed, int[] next, int[] skipped) {
	}

	private static final List<Job> JOBS = new ArrayList<>();

	/**
	 * The blocks that differ from the blueprint, layer by layer from the ground up, and on each layer in a wave from
	 * the corner nearest the player: the building rises in front of the one who called it up.
	 */
	private static List<Cell> cells(ServerPlayer player, BlueprintShape shape, BlueprintPlacement placement, int[] skipped) {
		ServerLevel level = player.level();
		Vec3 from = player.position();
		List<Cell> cells = new ArrayList<>();
		for (int y = 0; y < shape.height(); y++) {
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, y, z);
					BlockPos pos = placement.world(x, y, z);
					if (state == null || !level.isLoaded(pos)) {
						continue;
					}

					BlockState wanted = state.rotate(placement.rotation());
					if (level.getBlockState(pos) == wanted) {
						continue;
					}

					if (player.mayInteract(level, pos) && changeable(level, pos, Set.of())) {
						cells.add(new Cell(pos, wanted));
					} else {
						skipped[0]++;
					}
				}
			}
		}

		BlockPos min = placement.world(0, 0, 0);
		BlockPos max = placement.world(shape.width() - 1, 0, shape.depth() - 1);
		int cornerX = Math.abs(from.x - min.getX()) <= Math.abs(from.x - max.getX()) ? min.getX() : max.getX();
		int cornerZ = Math.abs(from.z - min.getZ()) <= Math.abs(from.z - max.getZ()) ? min.getZ() : max.getZ();
		cells.sort(Comparator.<Cell>comparingInt(cell -> cell.pos().getY())
			.thenComparingInt(cell -> Math.abs(cell.pos().getX() - cornerX) + Math.abs(cell.pos().getZ() - cornerZ)));
		return cells;
	}

	/**
	 * Whether building may change the block here: inside the world and its border, loaded, not holding anything (a
	 * chest, a bell with laws), not unbreakable (bedrock, a portal frame), and not a bell or the block a bell hangs on.
	 * A bell this building put up itself doesn't count. Whether the player may touch the spot (spawn protection,
	 * claims that hook it) is checked when the job begins.
	 */
	static boolean changeable(ServerLevel level, BlockPos pos, Set<BlockPos> ours) {
		if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.isLoaded(pos)) {
			return false;
		}

		BlockState there = level.getBlockState(pos);
		if (level.getBlockEntity(pos) != null || there.getDestroySpeed(level, pos) < 0.0F || there.is(Blocks.BELL)) {
			return false;
		}

		BlockPos bell = BellProtection.bellHeldBy(level, pos);
		return bell == null || ours.contains(bell);
	}

	/** Called at the end of every server tick: the buildings going up get their next blocks. */
	public static void tick(MinecraftServer server) {
		if (JOBS.isEmpty()) {
			return;
		}

		Iterator<Job> jobs = JOBS.iterator();
		while (jobs.hasNext()) {
			Job job = jobs.next();
			if (job.next()[0] >= job.cells().size() || step(job)) {
				finish(server, job);
				jobs.remove();
			}
		}
	}

	/** This tick's blocks of the job, with their sound and a puff of their particles; true once all are in. */
	private static boolean step(Job job) {
		ServerLevel level = job.level();
		Cell sounded = null;
		for (int i = 0; i < job.perTick() && job.next()[0] < job.cells().size(); i++) {
			Cell cell = job.cells().get(job.next()[0]++);
			// Checked again: the world may have changed since the job began (a bell hung up, a chest put down).
			if (!changeable(level, cell.pos(), job.changed())) {
				job.skipped()[0]++;
				continue;
			}

			if (!level.setBlock(cell.pos(), cell.state(), Block.UPDATE_CLIENTS)) {
				continue;
			}

			job.changed().add(cell.pos());
			// Fences and panes join the ones already there as they go in, not all at the end.
			shape(level, cell.pos());
			for (Direction side : Direction.values()) {
				shape(level, cell.pos().relative(side));
			}

			if (!cell.state().isAir()) {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, cell.state()), cell.pos().getX() + 0.5, cell.pos().getY() + 0.5,
					cell.pos().getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.0);
				sounded = cell;
			}
		}

		// One sound a tick, however many blocks: a quick patter, not a roar.
		if (sounded != null) {
			SoundType sound = sounded.state().getSoundType();
			level.playSound(null, sounded.pos(), sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1.0F) / 2.0F, sound.getPitch() * 0.8F);
		}

		return job.next()[0] >= job.cells().size();
	}

	/**
	 * A fence, pane or wall joins its neighbours. Only those as the building goes up: a door's lower half without its
	 * upper one, or a bed's foot without its head, would break; the rest take their shape at the end.
	 */
	private static void shape(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof CrossCollisionBlock) && !(state.getBlock() instanceof WallBlock)) {
			return;
		}

		BlockState shaped = Block.updateFromNeighbourShapes(state, level, pos);
		if (shaped != state) {
			level.setBlock(pos, shaped, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}
	}

	/** Done: every block takes its shape and the neighbours hear of it (as at once), and the player hears how many went in. */
	private static void finish(MinecraftServer server, Job job) {
		ServerLevel level = job.level();
		for (BlockPos pos : job.changed()) {
			BlockState state = level.getBlockState(pos);
			BlockState shaped = Block.updateFromNeighbourShapes(state, level, pos);
			if (shaped != state) {
				level.setBlock(pos, shaped, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}

			level.updateNeighborsAt(pos, shaped.getBlock());
		}

		ServerPlayer player = server.getPlayerList().getPlayer(job.player());
		if (player != null) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.build.done", job.changed().size()));
			if (job.skipped()[0] > 0) {
				player.sendSystemMessage(ServerText.tr("fairtrade.build.skipped", job.skipped()[0]));
			}
		}
	}

	/** Whether a building is going up for the player; for tests. */
	public static boolean building(UUID player) {
		return JOBS.stream().anyMatch(job -> job.player().equals(player));
	}

	/** The server stops: buildings still going up stop where they are. */
	public static void clear() {
		JOBS.clear();
	}
}
