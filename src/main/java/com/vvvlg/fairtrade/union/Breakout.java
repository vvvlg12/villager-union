package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.crafting.WorkAnimation;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.ConfinementCheck;

import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The picketers free the prisoner, at a rally against a player who ignored rallies before (see
 * {@link UnionMath#breaksOut}). By default (jailbreak_mode ESCAPE) it slips out after a while round the cell and turns
 * up at the bell, a note left in the cell. With BREAK, after a while round the cell, one of them goes up to its wall and breaks an opening in
 * it (one soft block, or a soft wall two blocks high: wood, glass, a fence, a door, a trapdoor; never stone), or the
 * boat the prisoner is kept in. The blocks drop as items, the boat too. The prisoner walks to the bell with the picket
 * round it, and the rally is over.
 *
 * <p>Nothing here is saved: after a restart the picket starts its wait again.
 */
public final class Breakout {
	/** Ticks the picket stands round the cell before the villagers set about it. */
	private static final int PICKET_TICKS = 20 * 30;
	/** Seconds of blows the opening takes to break. */
	private static final int BREAK_SECONDS = 6;
	/** The breaker hits the block from this close. */
	private static final double REACH = 2.5;
	/**
	 * Ticks the breaker has to get that close; after that it hits from where it got to, if that is this close (a cell
	 * in a crowded hall, a boat out on the water).
	 */
	private static final int APPROACH_TICKS = 20 * 20;
	private static final double FAR_REACH = 8.0;
	/** Ticks the freed villager has to get to the bell; the rally is over then wherever it is. */
	private static final int WALK_TICKS = 20 * 30;
	/** The freed villager is at the bell this close to it. */
	private static final double AT_BELL = 3.0;
	/** Cells of the cell looked through for its walls: more than any cell a villager counts as locked up in. */
	private static final int CELL_LIMIT = 256;
	/** Damage that breaks a boat or a minecart at one blow. */
	private static final float VEHICLE_BLOW = 100.0F;

	/** What the picketers may break of a cell (jailbreak_mode BREAK): wood and glass by default. */
	private static final TagKey<Block> CAGE_BREAKABLE = TagKey.create(Registries.BLOCK, FairTrade.id("cage_breakable"));
	/** The breakout going on, by bell. */
	private static final Map<GlobalPos, Job> JOBS = new HashMap<>();

	private Breakout() {
	}

	/**
	 * @param prisoner  whom they break out
	 * @param since     the game time the picket started round it
	 * @param targets   the blocks of the opening (one, or two one above the other); empty before they pick it, or while
	 *                  the prisoner is in a boat
	 * @param breaker   the villager breaking it; null before one goes
	 * @param sent      the game time the breaker set off
	 * @param blows     seconds of blows so far
	 * @param freedAt   the game time the prisoner got out; 0 before
	 * @param gaveUp    no opening would let the prisoner out: the picket only pickets
	 */
	private record Job(UUID prisoner, long since, List<BlockPos> targets, @Nullable UUID breaker, long sent, int blows, long freedAt, boolean gaveUp) {
		Job {
			targets = List.copyOf(targets);
		}

		static Job start(UUID prisoner, long since) {
			return new Job(prisoner, since, List.of(), null, 0L, 0, 0L, false);
		}

		Job aiming(List<BlockPos> targets) {
			return new Job(this.prisoner, this.since, targets, null, 0L, 0, 0L, false);
		}

		Job sending(UUID breaker, long now) {
			return new Job(this.prisoner, this.since, this.targets, breaker, now, 0, 0L, false);
		}

		Job hit(int blows) {
			return new Job(this.prisoner, this.since, this.targets, this.breaker, this.sent, blows, 0L, false);
		}

		Job givenUp() {
			return new Job(this.prisoner, this.since, List.of(), null, 0L, 0, 0L, true);
		}

		Job freed(long now) {
			return new Job(this.prisoner, this.since, List.of(), null, 0L, 0, now, false);
		}
	}

	static void clear() {
		JOBS.clear();
	}

	/** The breakout at the bell is over (with its rally): the cracks go. */
	static void end(ServerLevel level, BlockPos bell) {
		Job job = JOBS.remove(GlobalPos.of(level.dimension(), bell));
		if (job != null && job.breaker() != null && level.getEntity(job.breaker()) instanceof Villager breaker) {
			uncrack(level, breaker, job.targets());
		}
	}

	private static void uncrack(ServerLevel level, Villager breaker, List<BlockPos> targets) {
		for (int i = 0; i < targets.size(); i++) {
			level.destroyBlockProgress(crackId(breaker, i), targets.get(i), -1);
		}
	}

	/** One breaker cracks up to two blocks at once: each needs its own id (the client keeps one crack per id). */
	private static int crackId(Villager breaker, int index) {
		return index == 0 ? breaker.getId() : -1 - breaker.getId();
	}

	/** The world lets mobs break blocks. */
	static boolean mobGriefing(ServerLevel level) {
		return level.getGameRules().get(GameRules.MOB_GRIEFING);
	}

	/**
	 * Whether a breakout may go on at the bell as far as the world goes: always for an escape (nothing is broken), for
	 * a break only with the mobGriefing game rule on; once the prisoner is out it always may.
	 */
	static boolean mayBreakOut(ServerLevel level, BlockPos bell) {
		return freeing(level, bell) || ConfigManager.get().rallies.jailbreakMode != JailbreakMode.BREAK || mobGriefing(level);
	}

	/** The blocks the picketers break or are about to; empty when none. For tests and the debug. */
	public static List<BlockPos> targets(ServerLevel level, BlockPos bell) {
		Job job = JOBS.get(GlobalPos.of(level.dimension(), bell));
		return job != null ? job.targets() : List.of();
	}

	/** The prisoner got out and is on its way to the bell: the rally waits for it rather than ending as met. */
	public static boolean freeing(ServerLevel level, BlockPos bell) {
		Job job = JOBS.get(GlobalPos.of(level.dimension(), bell));
		return job != null && job.freedAt() > 0L;
	}

	/**
	 * Where the villager goes straight to instead of its place in the ring: the breaker to the block it breaks (or the
	 * boat), the freed prisoner to the bell. Null for everybody else.
	 */
	static @Nullable BlockPos walkTo(ServerLevel level, BlockPos bell, Villager villager) {
		Job job = JOBS.get(GlobalPos.of(level.dimension(), bell));
		if (job == null) {
			return null;
		}

		if (job.freedAt() > 0L) {
			return villager.getUUID().equals(job.prisoner()) ? bell : null;
		}

		if (!villager.getUUID().equals(job.breaker())) {
			return null;
		}

		if (!job.targets().isEmpty()) {
			return job.targets().getFirst();
		}

		return level.getEntity(job.prisoner()) instanceof Villager prisoner ? prisoner.blockPosition() : null;
	}

	/** The prisoner's boat or minecart, if it is kept in one (not a horse or another living mount). */
	private static @Nullable Entity vehicle(Villager prisoner) {
		Entity vehicle = prisoner.getVehicle();
		return vehicle != null && !(vehicle instanceof LivingEntity) ? vehicle : null;
	}

	/**
	 * The breakout, a second at a time, while the rally pickets the prisoner and {@link UnionMath#breaksOut} holds.
	 * Picketers: the grown-ups rallying. True once the freed prisoner is at the bell (or has had time enough to get
	 * there): the rally is over.
	 */
	static boolean step(ServerLevel level, BlockPos bell, UnionState.Rally rally, Villager prisoner, List<Villager> picketers) {
		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		long now = level.getGameTime();
		Job job = JOBS.get(key);
		if (job == null || !job.prisoner().equals(prisoner.getUUID())) {
			end(level, bell);
			JOBS.put(key, Job.start(prisoner.getUUID(), now));
			return false;
		}

		if (job.freedAt() > 0L) {
			return prisoner.position().closerThan(Vec3.atCenterOf(bell), AT_BELL) || now - job.freedAt() > WALK_TICKS;
		}

		if (job.gaveUp() || now - job.since() < PICKET_TICKS) {
			return false;
		}

		if (ConfigManager.get().rallies.jailbreakMode != JailbreakMode.BREAK) {
			// Nothing broken: the prisoner turns up at the bell and walks the last steps with the picket.
			escape(level, bell, rally, prisoner);
			JOBS.put(key, job.freed(now));
			return false;
		}

		Entity vehicle = vehicle(prisoner);
		if (vehicle == null && (job.targets().isEmpty() || job.targets().stream().allMatch(target -> open(level, target)))) {
			// Picked anew if somebody broke or opened the blocks meanwhile, or the boat is gone.
			end(level, bell);
			List<BlockPos> targets = breach(level, bell, prisoner);
			job = targets.isEmpty() ? job.givenUp() : job.aiming(targets);
			JOBS.put(key, job);
			if (targets.isEmpty()) {
				return false;
			}
		} else if (vehicle != null && !job.targets().isEmpty()) {
			end(level, bell);
			job = job.aiming(List.of());
			JOBS.put(key, job);
		}

		Vec3 at = vehicle != null ? vehicle.position() : Vec3.atCenterOf(job.targets().getFirst());
		Villager breaker = job.breaker() != null && level.getEntity(job.breaker()) instanceof Villager known && picketers.contains(known) ? known : null;
		if (breaker == null) {
			for (Villager villager : picketers) {
				if (breaker == null || villager.distanceToSqr(at) < breaker.distanceToSqr(at)) {
					breaker = villager;
				}
			}

			if (breaker == null) {
				return false;
			}

			if (job.breaker() == null) {
				Union.tell(level, bell, rally.culprit(), ServerText.tr("fairtrade.union.breaking", bell.getX(), bell.getZ()).withStyle(ChatFormatting.RED));
			}

			JOBS.put(key, job.sending(breaker.getUUID(), now));
			return false;
		}

		// Close enough, or as close as it got (a crowded hall, a boat on the water).
		double distance = breaker.position().distanceTo(at);
		if (distance > REACH + 1.0 && (now - job.sent() < APPROACH_TICKS || distance > FAR_REACH)) {
			return false;
		}

		int blows = job.blows() + 1;
		breaker.getLookControl().setLookAt(at);
		WorkAnimation.swing(level, breaker);
		if (vehicle != null) {
			level.playSound(null, vehicle.blockPosition(), SoundEvents.WOOD_HIT, SoundSource.NEUTRAL, 1.0F, 0.8F);
		} else {
			for (int i = 0; i < job.targets().size(); i++) {
				BlockPos target = job.targets().get(i);
				SoundType sound = level.getBlockState(target).getSoundType();
				level.playSound(null, target, sound.getHitSound(), SoundSource.BLOCKS, sound.getVolume(), sound.getPitch() * 0.8F);
				level.destroyBlockProgress(crackId(breaker, i), target, UnionMath.cracks(blows, BREAK_SECONDS));
			}
		}

		if (blows < BREAK_SECONDS) {
			JOBS.put(key, job.hit(blows));
			return false;
		}

		if (!Platform.INSTANCE.mobMayGrief(level, breaker)) {
			// The world (or a protection mod) doesn't let mobs break things here: the picket only pickets.
			if (vehicle == null) {
				uncrack(level, breaker, job.targets());
			}

			JOBS.put(key, job.givenUp());
			return false;
		}

		if (vehicle != null) {
			breakVehicle(level, vehicle, prisoner, breaker);
		} else {
			uncrack(level, breaker, job.targets());
			for (BlockPos target : job.targets()) {
				// The block itself drops, glass too (a player would need silk touch for it). Only one still soft: a player
				// may have put stone or obsidian there during the blows (the cell is then looked at again, below).
				BlockState state = level.getBlockState(target);
				if (!soft(level, target, state)) {
					continue;
				}

				ItemStack drop = new ItemStack(state.getBlock());
				if (level.destroyBlock(target, false, breaker) && !drop.isEmpty()) {
					Block.popResource(level, target, drop);
				}
			}
		}

		breaker.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.0F);
		FairTradeConfig.Detection detection = ConfigManager.get().detection;
		if (vehicle(prisoner) == null && ConfinementCheck.isConfined(prisoner, detection.minFreeArea, detection.floodFillLimit)) {
			// Out of the boat but still in a cell, or a cell inside a cell: the next opening at once.
			JOBS.put(key, Job.start(prisoner.getUUID(), now - PICKET_TICKS));
			return false;
		}

		JOBS.put(key, job.freed(now));
		return false;
	}

	/**
	 * Breaks the boat (or minecart) the prisoner is kept in, as a player's blows would: it drops as an item, a chest
	 * boat its chest's things too. If it doesn't break (a vehicle that takes no damage from a villager), it is taken
	 * apart anyway and drops as its item.
	 */
	private static void breakVehicle(ServerLevel level, Entity vehicle, Villager prisoner, Villager breaker) {
		vehicle.hurtServer(level, level.damageSources().mobAttack(breaker), VEHICLE_BLOW);
		if (vehicle.isAlive()) {
			ItemStack drop = vehicle.getPickResult();
			prisoner.stopRiding();
			if (drop != null && !drop.isEmpty()) {
				vehicle.spawnAtLocation(level, drop);
			}

			vehicle.discard();
		}

		if (prisoner.isPassenger()) {
			prisoner.stopRiding();
		}
	}

	/**
	 * The prisoner slips out (jailbreak_mode ESCAPE): out of its boat, a note left where it stood, and it turns up by
	 * the bell, a puff of smoke at both ends. Nothing is broken, so it works whatever the cell is made of and wherever
	 * mobs may not break blocks.
	 */
	private static void escape(ServerLevel level, BlockPos bell, UnionState.Rally rally, Villager prisoner) {
		if (prisoner.isPassenger()) {
			prisoner.stopRiding();
		}

		Vec3 from = prisoner.position();
		ItemStack note = new ItemStack(Items.PAPER);
		note.set(DataComponents.CUSTOM_NAME, ServerText.tr("fairtrade.union.note.name").withStyle(ChatFormatting.GOLD));
		note.set(DataComponents.LORE, new ItemLore(List.of(ServerText.tr("fairtrade.union.note.text").withStyle(ChatFormatting.GRAY))));
		prisoner.spawnAtLocation(level, note);
		level.sendParticles(ParticleTypes.POOF, from.x, from.y + 0.8, from.z, 12, 0.3, 0.5, 0.3, 0.02);

		BlockPos spot = spotNear(prisoner, bell);
		prisoner.getNavigation().stop();
		prisoner.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
		level.sendParticles(ParticleTypes.POOF, spot.getX() + 0.5, spot.getY() + 0.8, spot.getZ() + 0.5, 12, 0.3, 0.5, 0.3, 0.02);
		prisoner.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.0F);
		Union.tell(level, bell, rally.culprit(), ServerText.tr("fairtrade.union.escaped", prisoner.getDisplayName()).withStyle(ChatFormatting.RED));
	}

	/** Where by the bell the escaped prisoner turns up: the nearest spot it can stand on, else right above the bell. */
	private static BlockPos spotNear(Villager prisoner, BlockPos bell) {
		List<BlockPos> spots = new ArrayList<>();
		for (int dy = -1; dy <= 1; dy++) {
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					if (dx != 0 || dz != 0) {
						spots.add(bell.offset(dx, dy, dz));
					}
				}
			}
		}

		spots.sort(Comparator.comparingDouble(spot -> spot.distSqr(bell)));
		for (BlockPos spot : spots) {
			if (ConfinementCheck.isStandable(prisoner, spot)) {
				return spot;
			}
		}

		return bell.above();
	}

	/**
	 * What the breakout at the bell is up to, for /fairtrade rally debug: why it doesn't start, or what is broken now.
	 */
	static Component status(ServerLevel level, BlockPos bell, UnionState state) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		UnionMath.BreakoutBlock block = UnionMath.breakoutBlock(state, config, mayBreakOut(level, bell));
		String key = "fairtrade.union.debug.breakout.";
		if (block == UnionMath.BreakoutBlock.TOO_FEW_IGNORED) {
			UnionState.Rally rally = state.activeRally().orElseThrow();
			return ServerText.tr(key + "too_few_ignored", rally.culpritName(), state.grievance(rally.culprit()).ignored(), Math.max(1, config.jailbreakAfter));
		}

		if (block != UnionMath.BreakoutBlock.READY) {
			return ServerText.tr(key + block.name().toLowerCase(Locale.ROOT));
		}

		UUID prisonerId = state.activeRally().orElseThrow().prisoner().orElseThrow();
		Job job = JOBS.get(GlobalPos.of(level.dimension(), bell));
		if (!(level.getEntity(prisonerId) instanceof Villager prisoner) || !prisoner.isAlive()) {
			return ServerText.tr(key + "prisoner_gone");
		}

		if (job == null || !job.prisoner().equals(prisonerId)) {
			return ServerText.tr(key + "starting");
		}

		long now = level.getGameTime();
		if (job.freedAt() > 0L) {
			return ServerText.tr(key + "freed", prisoner.getDisplayName());
		}

		if (job.gaveUp()) {
			return ServerText.tr(key + "gave_up", prisoner.getDisplayName());
		}

		if (now - job.since() < PICKET_TICKS) {
			return ServerText.tr(key + "waiting", (PICKET_TICKS - (now - job.since()) + 19) / 20);
		}

		Villager breaker = job.breaker() != null && level.getEntity(job.breaker()) instanceof Villager known ? known : null;
		Entity vehicle = vehicle(prisoner);
		if (breaker == null) {
			return ServerText.tr(key + "no_breaker");
		}

		Vec3 at = vehicle != null ? vehicle.position() : job.targets().isEmpty() ? prisoner.position() : Vec3.atCenterOf(job.targets().getFirst());
		if (job.blows() == 0) {
			return ServerText.tr(key + "walking", breaker.getDisplayName(), String.format(Locale.ROOT, "%.1f", breaker.position().distanceTo(at)));
		}

		if (vehicle != null) {
			return ServerText.tr(key + "breaking_boat", breaker.getDisplayName(), job.blows(), BREAK_SECONDS);
		}

		BlockPos first = job.targets().getFirst();
		return ServerText.tr(key + "breaking", breaker.getDisplayName(), level.getBlockState(first).getBlock().getName(), first.getX(), first.getY(),
			first.getZ(), job.targets().size(), job.blows(), BREAK_SECONDS);
	}

	/** Nothing to break there any more: the block is gone or open. */
	private static boolean open(ServerLevel level, BlockPos pos) {
		return cell(level, pos) == UnionMath.Cell.OPEN;
	}

	/**
	 * The opening of the prisoner's cell that lets it out, the side nearest the bell first: its one or two blocks;
	 * empty if no opening will do (a stone wall, a wall two blocks thick).
	 */
	private static List<BlockPos> breach(ServerLevel level, BlockPos bell, Villager prisoner) {
		FairTradeConfig.Detection detection = ConfigManager.get().detection;
		LongSet cells = ConfinementCheck.standableCells(prisoner, CELL_LIMIT, detection.floodFillLimit);
		List<BlockPos[]> walls = new ArrayList<>();
		for (long packed : cells) {
			BlockPos cell = BlockPos.of(packed);
			for (Direction direction : Direction.Plane.HORIZONTAL) {
				BlockPos wall = cell.relative(direction);
				if (!cells.contains(wall.asLong()) && !cells.contains(wall.above().asLong()) && !cells.contains(wall.below().asLong())) {
					walls.add(new BlockPos[] {wall, wall.relative(direction)});
				}
			}
		}

		walls.sort(Comparator.comparingDouble(wall -> wall[0].distSqr(bell)));
		List<UnionMath.Side> sides = new ArrayList<>();
		for (BlockPos[] wall : walls) {
			BlockPos beyond = wall[1];
			sides.add(new UnionMath.Side(cell(level, wall[0]), cell(level, wall[0].above()),
				ConfinementCheck.isStandable(prisoner, beyond) || ConfinementCheck.isStandable(prisoner, beyond.below())));
		}

		Optional<UnionMath.Breach> breach = UnionMath.breach(sides);
		if (breach.isEmpty()) {
			return List.of();
		}

		BlockPos feet = walls.get(breach.get().side())[0];
		List<BlockPos> targets = new ArrayList<>();
		if (breach.get().feet()) {
			targets.add(feet);
		}

		if (breach.get().head()) {
			targets.add(feet.above());
		}

		return targets;
	}

	/** What the block is, for breaking out. */
	private static UnionMath.Cell cell(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getCollisionShape(level, pos).isEmpty()) {
			return UnionMath.Cell.OPEN;
		}

		if (!soft(level, pos, state)) {
			return UnionMath.Cell.HARD;
		}

		return state.getBlock() instanceof DoorBlock ? UnionMath.Cell.DOOR : UnionMath.Cell.SOFT;
	}

	/**
	 * What the villagers can break by hand: blocks tagged fairtrade:cage_breakable (wood and glass by default; never
	 * stone, obsidian or metal), nothing unbreakable and nothing with things in it (a chest, a barrel).
	 */
	private static boolean soft(ServerLevel level, BlockPos pos, BlockState state) {
		return state.is(CAGE_BREAKABLE) && !state.hasBlockEntity() && state.getDestroySpeed(level, pos) >= 0.0F;
	}
}
