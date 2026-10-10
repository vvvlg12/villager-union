package com.vvvlg.fairtrade.union;

import com.google.common.collect.ImmutableMap;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.crafting.WorkAnimation;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;

import org.jspecify.annotations.Nullable;

/**
 * Part of the villager's idle activity, which the schedule gives a rallying villager (see {@code Laws}): it walks to a
 * place in a ring round the bell or the prisoner's cell, stands there facing the middle with a placard up, now and then
 * angry and shaking it. A raid or a zombie takes the villager out of the idle activity, and so out of the rally.
 */
public final class RallyBehavior extends Behavior<Villager> {
	/** Priority in the idle package: before vanilla's strolls and chats (2). */
	public static final int PRIORITY = 1;
	private static final float SPEED = 0.6F;
	/** Rings round the bell and round a prisoner, in blocks. */
	private static final int BELL_RING = 4;
	private static final int PICKET_RING = 3;
	/** Places tried round the ring before standing wherever the walk ends. */
	private static final int TRIES = 16;
	/** Ticks to get to its place; after that it rallies where it stands. */
	private static final int WALK_TICKS = 20 * 30;
	private static final String MARK = "fairtrade_rally";

	private @Nullable BlockPos center;
	private @Nullable BlockPos place;
	private int ticks;
	private boolean arrived;
	private boolean gaveUp;
	private long nextShout;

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
		ItemStack stack = new ItemStack(item != null ? item : Items.OAK_SIGN);
		CompoundTag tag = new CompoundTag();
		tag.putBoolean(MARK, true);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		if (item == null) {
			return stack;
		}

		ServerPlayer culprit = level.getServer().getPlayerList().getPlayer(rally.culprit());
		String picture = UnionMath.placardPicture(villager.getUUID(), rally.demands(), culprit != null);
		stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(picture), List.of()));
		if (culprit != null && picture.equals(UnionMath.CULPRIT_PICTURE)) {
			stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(culprit.getGameProfile()));
		}

		return stack;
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
		// Its placard stays with it if it dies; tick hands it one.
		villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long timestamp) {
		Union.Rallying rallying = Union.rallying(villager);
		if (rallying == null) {
			return;
		}

		if (this.place == null || !rallying.center().equals(this.center)) {
			// The prisoner moved, or the rally just started.
			this.center = rallying.center();
			this.place = placeFor(level, villager, rallying);
			this.ticks = 0;
			this.arrived = false;
			this.gaveUp = false;
		}

		if (!this.arrived) {
			if (near(villager, this.place, 1.0)) {
				this.arrived = true;
			} else if (++this.ticks > WALK_TICKS) {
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

		villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(this.center.above()));
		if (!isPlacard(villager.getMainHandItem()) && villager.getTradingPlayer() == null) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, placard(villager, level, rallying.rally()));
		}

		if (this.arrived && timestamp >= this.nextShout) {
			this.nextShout = timestamp + 60 + villager.getRandom().nextInt(100);
			WorkAnimation.swing(level, villager);
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
			if (villager.getRandom().nextInt(3) == 0) {
				villager.playSound(SoundEvents.VILLAGER_NO, 0.6F, 0.8F + villager.getRandom().nextFloat() * 0.3F);
			}
		}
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

	private static boolean near(Villager villager, BlockPos place, double distance) {
		return villager.position().distanceToSqr(place.getX() + 0.5, villager.getY(), place.getZ() + 0.5) <= distance * distance
			&& Math.abs(villager.getY() - place.getY()) < 2.0;
	}

	/**
	 * Its place in the ring: each villager has its own angle (from its id), and the first cell it can stand in near
	 * there, going round from it. None at all: the middle, and the walk ends as near as it gets.
	 */
	private static BlockPos placeFor(ServerLevel level, Villager villager, Union.Rallying rallying) {
		BlockPos center = rallying.center();
		int radius = rallying.picket() ? PICKET_RING : BELL_RING;
		double start = (villager.getUUID().getLeastSignificantBits() & 0xFFFF) / 65536.0 * Mth.TWO_PI;
		for (int i = 0; i < TRIES; i++) {
			// Round both ways from its own angle: 0, +1, -1, +2...
			int step = (i + 1) / 2 * (i % 2 == 0 ? -1 : 1);
			double angle = start + step * Mth.TWO_PI / TRIES;
			BlockPos column = center.offset(Mth.floor(Math.cos(angle) * radius + 0.5), 0, Mth.floor(Math.sin(angle) * radius + 0.5));
			for (int dy : new int[] {0, 1, -1, 2, -2}) {
				BlockPos pos = column.above(dy);
				if (WalkNodeEvaluator.getPathTypeStatic(villager, pos) == PathType.WALKABLE) {
					return pos;
				}
			}
		}

		return center;
	}
}
