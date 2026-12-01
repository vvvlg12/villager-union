package com.vvvlg.fairtrade.union;

import com.google.common.collect.ImmutableMap;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.crafting.WorkAnimation;
import com.vvvlg.fairtrade.debug.ModProfiler;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.PositionTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Part of the villager's idle activity, which the schedule gives a rallying villager (see {@code Laws}): it walks to a
 * place in a ring round the bell or the prisoner's cell, stands there facing the middle with a placard up, now and then
 * angry and shaking it. A raid or a zombie takes the villager out of the idle activity, and so out of the rally.
 *
 * <p>At a rally against a player who ignored rallies before, one of the picketers goes up to the prisoner's cell and
 * breaks it open, and the prisoner walks to the bell (see {@link Breakout}).
 *
 * <p>Gathered to thank a player, the villagers stand in the same ring round the bell with little flags, look at the
 * player while they are near, wave and cheer.
 */
public final class RallyBehavior extends Behavior<Villager> {
	/** Priority in the idle package: before vanilla's strolls and chats (2). */
	public static final int PRIORITY = 1;
	private static final float SPEED = 0.6F;
	/** How far off a rallying villager still turns to face a player it can see. */
	private static final double WATCH_RANGE = 16.0;
	/** Rings round the bell and round a prisoner, in blocks. */
	private static final int BELL_RING = 4;
	private static final int PICKET_RING = 3;
	/** Places tried round the ring before standing wherever the walk ends. */
	private static final int TRIES = 16;
	/** Ticks to get to its place; after that it rallies where it stands. */
	private static final int WALK_TICKS = 20 * 30;
	/** A place it found no path to for this long (a ring spot inside a neighbouring cell): it stays where it got to. */
	private static final long STUCK_TICKS = 40L;
	/** The centre (the prisoner) moving this little keeps the villager's place in the ring. */
	private static final int CENTER_MOVES = 2;
	/** Children run this much further out than the grown-ups stand, from place to place round the ring. */
	private static final int CHILD_RING_EXTRA = 2;
	private static final int CHILD_STEPS = 8;
	private static final float CHILD_SPEED = 0.7F;
	/** Ticks a child runs for a place before it makes for the next one. */
	private static final int CHILD_RUN_TICKS = 20 * 3;
	/** Close enough to its place: a grown-up may stand in it, and the child would push against them. */
	private static final double CHILD_ARRIVED = 1.5;
	/** A child that has hardly moved (blocks a tick) for this many ticks is stuck: it makes for the next place. */
	private static final double STILL_DISTANCE = 0.03;
	private static final int CHILD_STILL_TICKS = 20;
	/** Children make only for places a block up or down from the middle: one on top of a wall they can't get to. */
	private static final int CHILD_CLIMB = 1;
	/** Heights tried for a place, from the ring's own. */
	private static final int[] CLIMBS = {0, 1, -1, 2, -2};
	/** The board's picture on a child's little flag. */
	public static final String FLAG_PICTURE = "flag";
	private static final String MARK = "fairtrade_rally";

	private @Nullable BlockPos center;
	private @Nullable BlockPos place;
	private int ticks;
	private boolean arrived;
	private boolean gaveUp;
	private long nextShout;
	/** Where a child is going round the ring, and which way. */
	private double angle;
	private int direction = 1;
	/** Where the child was a tick ago, and for how many ticks it has hardly moved. */
	private @Nullable Vec3 lastPosition;
	private int still;

	public RallyBehavior() {
		super(ImmutableMap.of(
			MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED,
			MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED
		), 20 * 60 * 60);
	}

	/**
	 * The placard the villager holds up, or a sign with the mod's content off. Its board shows one of the demands, a
	 * slogan or the culprit's face (only while the culprit is online, so their skin is at hand): see
	 * {@link UnionMath#placardPicture}.
	 */
	public static ItemStack placard(Villager villager, ServerLevel level, UnionState.Rally rally) {
		Item item = FairTradeContent.placard();
		if (item == null) {
			return marked(new ItemStack(Items.OAK_SIGN));
		}

		ServerPlayer culprit = level.getServer().getPlayerList().getPlayer(rally.culprit());
		String picture = Union.PLACARD_PICTURE.getOrElse(villager, UnionMath.placardPicture(villager.getUUID(), rally.demands(), culprit != null,
			rally.promiseBroken()));
		ItemStack stack = picture(item, picture);
		if (culprit != null && picture.equals(UnionMath.CULPRIT_PICTURE)) {
			stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(culprit.getGameProfile()));
		}

		return stack;
	}

	/** What a child waves at a rally: a little flag on a stick; nothing with the mod's content off. */
	public static ItemStack flag() {
		Item item = FairTradeContent.placard();
		return item != null ? picture(item, FLAG_PICTURE) : ItemStack.EMPTY;
	}

	private static ItemStack picture(Item item, String picture) {
		ItemStack stack = marked(new ItemStack(item));
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(picture), List.of()));
		return stack;
	}

	private static ItemStack marked(ItemStack stack) {
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(MARK, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		return stack;
	}

	/** What the villager holds up at the rally: a placard, or a child's flag; a flag for everybody at a thanks. */
	public static ItemStack rallyItem(Villager villager, ServerLevel level, Union.Rallying rallying) {
		if (rallying.thanks()) {
			// With the mod's content off, a poppy.
			ItemStack flag = flag();
			return flag.isEmpty() ? marked(new ItemStack(Items.POPPY)) : flag;
		}

		return rallying.child() || rallying.rally() == null ? flag() : placard(villager, level, rallying.rally());
	}

	/** Whether the stack is a placard a villager took up for a rally. */
	public static boolean isPlacard(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().contains(MARK);
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		return Union.rallying(villager) != null && villager.getTradingPlayer() == null;
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long timestamp) {
		return Union.rallying(villager) != null;
	}

	@Override
	protected void start(ServerLevel level, Villager villager, long timestamp) {
		this.center = null;
		this.place = null;
		this.nextShout = timestamp + 20 + villager.getRandom().nextInt(60);
		this.angle = startAngle(villager);
		this.direction = villager.getRandom().nextBoolean() ? 1 : -1;
		this.lastPosition = null;
		this.still = 0;
		// Its placard stays with it if it dies; tick hands it one.
		villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long timestamp) {
		long started = ModProfiler.start();
		this.rally(level, villager, timestamp);
		ModProfiler.stop(ModProfiler.Section.UNION, started);
	}

	private void rally(ServerLevel level, Villager villager, long timestamp) {
		Union.Rallying rallying = Union.rallying(villager);
		if (rallying == null) {
			return;
		}

		if (rallying.walkTo() != null) {
			// Breaking the prisoner out, or the prisoner set free on its way to the bell; back to its place afterwards.
			villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(rallying.walkTo(), SPEED, 1));
			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(rallying.walkTo()));
			this.place = null;
			return;
		}

		if (rallying.child()) {
			this.runAround(level, villager, rallying, timestamp);
			return;
		}

		Player thanked = Union.thanked(level, rallying);
		if (rallying.giver() && thanked != null) {
			// Takes the player the gift; back to its place in the ring afterwards, if the thanks goes on.
			villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(thanked, SPEED, 1));
			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(thanked, true));
			this.place = null;
			return;
		}

		if (this.place == null || this.center == null || !rallying.center().closerThan(this.center, CENTER_MOVES + 0.5)) {
			// The prisoner moved away, or the rally just started.
			this.center = rallying.center();
			this.place = placeFor(level, villager, rallying);
			this.ticks = 0;
			this.arrived = false;
			this.gaveUp = false;
			// A note from before (a shop or a bed it found no way to) says nothing of this place.
			villager.getBrain().eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
		}

		if (!this.arrived) {
			// Vanilla notes when it found no path to the walk target; asked again every tick, it would search again and
			// again (each a big search) all the rally long.
			Optional<Long> stuck = villager.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
			if (near(villager, this.place, 1.0)) {
				this.arrived = true;
			} else if (++this.ticks > WALK_TICKS || stuck.isPresent() && level.getGameTime() - stuck.get() > STUCK_TICKS) {
				this.arrived = true;
				this.gaveUp = true;
			} else {
				villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(this.place, SPEED, 0));
			}
		}

		if (this.arrived) {
			if (!this.gaveUp && !near(villager, this.place, 2.5)) {
				// Pushed out of the ring: back to its place.
				this.arrived = false;
			} else {
				villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(villager.blockPosition(), SPEED, 0));
			}
		}

		// Faces the players it rallies at, or the bell (the prisoner's cage on a picket); never each other across the ring.
		Player watched = thanked != null ? thanked : watched(level, villager, rallying);
		PositionTracker look = watched != null ? new EntityTracker(watched, true)
			: new BlockPosTracker(rallying.picket() ? this.center.above() : rallying.bell());
		villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, look);
		if (!isPlacard(villager.getMainHandItem()) && villager.getTradingPlayer() == null) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, rallyItem(villager, level, rallying));
		}

		if (this.arrived && timestamp >= this.nextShout) {
			this.nextShout = timestamp + 60 + villager.getRandom().nextInt(100);
			WorkAnimation.swing(level, villager);
			if (rallying.thanks()) {
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 2, 0.2, 0.1, 0.2, 0.0);
				if (villager.getRandom().nextInt(3) == 0) {
					villager.playSound(SoundEvents.VILLAGER_CELEBRATE, 0.6F, 0.9F + villager.getRandom().nextFloat() * 0.3F);
				}
			} else {
				level.sendParticles(ParticleTypes.ANGRY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
				if (villager.getRandom().nextInt(3) == 0) {
					villager.playSound(SoundEvents.VILLAGER_NO, 0.6F, 0.8F + villager.getRandom().nextFloat() * 0.3F);
				}
			}
		}
	}

	/** The culprit if it can see them, else the nearest player it can see; null with nobody in sight. */
	private static @Nullable Player watched(ServerLevel level, Villager villager, Union.Rallying rallying) {
		Player best = null;
		double bestDistance = WATCH_RANGE * WATCH_RANGE;
		for (Player player : level.players()) {
			if (player.isSpectator() || !player.isAlive()) {
				continue;
			}

			double distance = player.distanceToSqr(villager);
			if (distance > WATCH_RANGE * WATCH_RANGE || !villager.hasLineOfSight(player)) {
				continue;
			}

			if (rallying.rally() != null && player.getUUID().equals(rallying.rally().culprit())) {
				return player;
			}

			if (distance < bestDistance) {
				best = player;
				bestDistance = distance;
			}
		}

		return best;
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long timestamp) {
		if (isPlacard(villager.getMainHandItem())) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}

		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
		this.center = null;
		this.place = null;
	}

	/**
	 * A child at the rally, like at a village fair: it runs round the grown-ups from place to place on a wider ring, its
	 * little flag up, now and then turning back, jumping and cheering.
	 */
	private void runAround(ServerLevel level, Villager child, Union.Rallying rallying, long timestamp) {
		this.still = this.lastPosition != null && child.position().distanceToSqr(this.lastPosition) < STILL_DISTANCE * STILL_DISTANCE ? this.still + 1 : 0;
		this.lastPosition = child.position();
		if (this.place == null || !rallying.center().equals(this.center) || near(child, this.place, CHILD_ARRIVED) || ++this.ticks > CHILD_RUN_TICKS
			|| this.still > CHILD_STILL_TICKS) {
			if (this.place != null) {
				if (child.getRandom().nextInt(5) == 0) {
					this.direction = -this.direction;
				}

				if (child.onGround() && child.getRandom().nextInt(3) == 0) {
					child.getJumpControl().jump();
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, child.getX(), child.getEyeY() + 0.3, child.getZ(), 2, 0.2, 0.1, 0.2, 0.0);
				}
			}

			this.center = rallying.center();
			int radius = (rallying.picket() ? PICKET_RING : BELL_RING) + CHILD_RING_EXTRA;
			// On round the ring to a place it isn't at already; a wall in the way (every place on that side is the same
			// one, the nearest it can stand in) turns it back.
			BlockPos next = null;
			for (int i = 0; i < 2 * CHILD_STEPS && (next == null || near(child, next, CHILD_ARRIVED)); i++) {
				if (i == CHILD_STEPS) {
					this.direction = -this.direction;
				}

				this.angle += this.direction * Mth.TWO_PI / CHILD_STEPS;
				next = placeNear(child, this.center, radius, this.angle, CHILD_CLIMB);
			}

			this.place = next;
			this.ticks = 0;
			this.still = 0;
		}

		child.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(this.place, CHILD_SPEED, 0));
		if (!isPlacard(child.getMainHandItem())) {
			ItemStack flag = rallyItem(child, level, rallying);
			if (!flag.isEmpty()) {
				child.setItemSlot(EquipmentSlot.MAINHAND, flag);
			}
		}

		if (timestamp >= this.nextShout) {
			this.nextShout = timestamp + 80 + child.getRandom().nextInt(120);
			child.makeSound(SoundEvents.VILLAGER_CELEBRATE);
		}
	}

	private static boolean near(Villager villager, BlockPos place, double distance) {
		return villager.position().distanceToSqr(place.getX() + 0.5, villager.getY(), place.getZ() + 0.5) <= distance * distance
			&& Math.abs(villager.getY() - place.getY()) < 2.0;
	}

	/**
	 * Its place in the ring: each villager has its own angle (from its id), and the first cell it can stand in near
	 * there, going round from it. None at all: the middle, and the walk ends as near as it gets.
	 */
	private static BlockPos placeFor(ServerLevel level, Villager villager, Union.Rallying rallying) {
		return placeNear(villager, rallying.center(), rallying.picket() ? PICKET_RING : BELL_RING, startAngle(villager), 2);
	}

	public static double startAngle(Villager villager) {
		return (villager.getUUID().getLeastSignificantBits() & 0xFFFF) / 65536.0 * Mth.TWO_PI;
	}

	/** The first cell the villager can stand in on the ring, going round both ways from the angle; or the middle. */
	public static BlockPos placeNear(Mob mob, BlockPos center, int radius, double start, int climb) {
		for (int i = 0; i < TRIES; i++) {
			// Round both ways from its own angle: 0, +1, -1, +2...
			int step = (i + 1) / 2 * (i % 2 == 0 ? -1 : 1);
			double angle = start + step * Mth.TWO_PI / TRIES;
			BlockPos column = center.offset(Mth.floor(Math.cos(angle) * radius + 0.5), 0, Mth.floor(Math.sin(angle) * radius + 0.5));
			for (int dy : CLIMBS) {
				if (Math.abs(dy) > climb) {
					continue;
				}

				BlockPos pos = column.above(dy);
				if (WalkNodeEvaluator.getPathTypeStatic(mob, pos) == PathType.WALKABLE) {
					return pos;
				}
			}
		}

		return center;
	}
}
