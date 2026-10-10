package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.crafting.WorkAnimation;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.ConfinementCheck;

import it.unimi.dsi.fastutil.longs.LongSet;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The picketers break the prisoner out, at a rally against a player who ignored rallies before (see
 * {@link UnionMath#breaksOut}): after a while round the cell, one of them goes up to its wall and breaks one soft block
 * of it (wood, glass, a fence, a door, a trapdoor; never stone), or the boat the prisoner is kept in. The block drops
 * as an item. The prisoner walks to the bell with the picket round it, and the rally is over.
 *
 * <p>Nothing here is saved: after a restart the picket starts its wait again.
 */
final class Breakout {
	/** Ticks the picket stands round the cell before the villagers set about it. */
	private static final int PICKET_TICKS = 20 * 30;
	/** Seconds of blows the block takes to break. */
	private static final int BREAK_SECONDS = 6;
	/** The breaker hits the block from this close. */
	private static final double REACH = 2.5;
	/** Ticks the freed villager has to get to the bell; the rally is over then wherever it is. */
	private static final int WALK_TICKS = 20 * 30;
	/** The freed villager is at the bell this close to it. */
	private static final double AT_BELL = 3.0;
	/** Cells of the cell looked through for its walls: more than any cell a villager counts as locked up in. */
	private static final int CELL_LIMIT = 256;
	/** Damage that breaks a boat or a minecart at one blow. */
	private static final float VEHICLE_BLOW = 100.0F;

	/** The breakout going on, by bell. */
	private static final Map<GlobalPos, Job> JOBS = new HashMap<>();

	private Breakout() {
	}

	/**
	 * @param prisoner  whom they break out
	 * @param since     the game time the picket started round it
	 * @param target    the block they break; null before they pick it, or while the prisoner is in a boat
	 * @param breaker   the villager breaking it; null before one goes
	 * @param blows     seconds of blows so far
	 * @param freedAt   the game time the prisoner got out; 0 before
	 * @param gaveUp    no one block would let the prisoner out: the picket only pickets
	 */
	private record Job(UUID prisoner, long since, @Nullable BlockPos target, @Nullable UUID breaker, int blows, long freedAt, boolean gaveUp) {
		Job with(@Nullable BlockPos target, @Nullable UUID breaker, int blows) {
			return new Job(this.prisoner, this.since, target, breaker, blows, this.freedAt, this.gaveUp);
		}
	}

	static void clear() {
		JOBS.clear();
	}

	/** The breakout at the bell is over (with its rally): the cracks go. */
	static void end(ServerLevel level, BlockPos bell) {
		Job job = JOBS.remove(GlobalPos.of(level.dimension(), bell));
		if (job != null && job.target() != null && job.breaker() != null && level.getEntity(job.breaker()) instanceof Villager breaker) {
			level.destroyBlockProgress(breaker.getId(), job.target(), -1);
		}
	}

	/** The world lets mobs break blocks. */
	static boolean mobGriefing(ServerLevel level) {
		return level.getGameRules().get(GameRules.MOB_GRIEFING);
	}

	/** The prisoner got out and is on its way to the bell: the rally waits for it rather than ending as met. */
	static boolean freeing(ServerLevel level, BlockPos bell) {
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

		if (job.target() != null) {
			return job.target();
		}

		return level.getEntity(job.prisoner()) instanceof Villager prisoner ? prisoner.blockPosition() : null;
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
			JOBS.put(key, new Job(prisoner.getUUID(), now, null, null, 0, 0L, false));
			return false;
		}

		if (job.freedAt() > 0L) {
			return prisoner.position().closerThan(Vec3.atCenterOf(bell), AT_BELL) || now - job.freedAt() > WALK_TICKS;
		}

		if (job.gaveUp() || now - job.since() < PICKET_TICKS) {
			return false;
		}

		Entity vehicle = prisoner.getVehicle();
		boolean boat = vehicle != null && !(vehicle instanceof LivingEntity);
		BlockPos target = job.target();
		if (boat) {
			target = null;
		} else if (target == null || open(level, target)) {
			// Picked anew if somebody broke or opened the block meanwhile.
			end(level, bell);
			target = breach(level, bell, prisoner);
			if (target == null) {
				JOBS.put(key, new Job(job.prisoner(), job.since(), null, null, 0, 0L, true));
				return false;
			}

			job = new Job(job.prisoner(), job.since(), target, null, 0, 0L, false);
			JOBS.put(key, job);
		}

		Vec3 at = boat ? vehicle.position() : Vec3.atCenterOf(target);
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

			JOBS.put(key, job.with(target, breaker.getUUID(), 0));
			return false;
		}

		if (breaker.position().distanceTo(at) > REACH + 1.0) {
			// On its way there.
			JOBS.put(key, job.with(target, breaker.getUUID(), job.blows()));
			return false;
		}

		int blows = job.blows() + 1;
		breaker.getLookControl().setLookAt(at);
		WorkAnimation.swing(level, breaker);
		if (boat) {
			level.playSound(null, vehicle.blockPosition(), SoundEvents.WOOD_HIT, SoundSource.NEUTRAL, 1.0F, 0.8F);
		} else {
			SoundType sound = level.getBlockState(target).getSoundType();
			level.playSound(null, target, sound.getHitSound(), SoundSource.BLOCKS, sound.getVolume(), sound.getPitch() * 0.8F);
			level.destroyBlockProgress(breaker.getId(), target, UnionMath.cracks(blows, BREAK_SECONDS));
		}

		if (blows < BREAK_SECONDS) {
			JOBS.put(key, job.with(target, breaker.getUUID(), blows));
			return false;
		}

		if (boat) {
			// Breaks like a boat a player breaks: it drops as an item (a chest boat its chest's things too).
			vehicle.hurtServer(level, level.damageSources().mobAttack(breaker), VEHICLE_BLOW);
			if (prisoner.isPassenger()) {
				prisoner.stopRiding();
			}
		} else {
			// The block itself drops, glass too (a player would need silk touch for it).
			ItemStack drop = new ItemStack(level.getBlockState(target).getBlock());
			level.destroyBlockProgress(breaker.getId(), target, -1);
			level.destroyBlock(target, false, breaker);
			if (!drop.isEmpty()) {
				Block.popResource(level, target, drop);
			}
		}

		breaker.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.0F);
		JOBS.put(key, new Job(job.prisoner(), job.since(), null, null, blows, now, false));
		return false;
	}

	/** Nothing to break there any more: the block is gone or open. */
	private static boolean open(ServerLevel level, BlockPos pos) {
		return cell(level, pos) == UnionMath.Cell.OPEN;
	}

	/**
	 * The one block of the prisoner's cell whose breaking lets it out, the side nearest the bell first; null if one
	 * block won't do (a stone wall, a wall two blocks thick).
	 */
	private static @Nullable BlockPos breach(ServerLevel level, BlockPos bell, Villager prisoner) {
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
		return breach.map(b -> b.head() ? walls.get(b.side())[0].above() : walls.get(b.side())[0]).orElse(null);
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
	 * Wood or glass the villagers can break by hand: logs, planks, fences, gates, doors, trapdoors, panes. Never stone,
	 * obsidian or metal, nothing unbreakable and nothing with things in it (a chest, a barrel).
	 */
	private static boolean soft(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.hasBlockEntity() || state.getDestroySpeed(level, pos) < 0.0F) {
			return false;
		}

		if (state.is(BlockTags.LOGS) || state.is(BlockTags.PLANKS) || state.is(BlockTags.WOODEN_FENCES) || state.is(BlockTags.FENCE_GATES)
			|| state.is(BlockTags.WOODEN_DOORS) || state.is(BlockTags.WOODEN_TRAPDOORS) || state.is(BlockTags.IMPERMEABLE)) {
			return true;
		}

		SoundType sound = state.getSoundType();
		return sound == SoundType.WOOD || sound == SoundType.GLASS || sound == SoundType.BAMBOO_WOOD || sound == SoundType.CHERRY_WOOD
			|| sound == SoundType.NETHER_WOOD;
	}
}
