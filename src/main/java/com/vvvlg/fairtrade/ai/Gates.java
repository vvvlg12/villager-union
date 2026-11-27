package com.vvvlg.fairtrade.ai;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Villagers opening fence gates, like vanilla's villagers open wooden doors: the path finder lets a villager
 * through a gate it may open (see WalkNodeEvaluatorMixin), it opens the gate on the way and closes it behind
 * itself. Which gates: {@link GatePolicy}, by default only those of its own shop, so the gate in its counter lets
 * it in and out while pens and farms fenced with gates keep villagers in.
 */
public final class Gates {
	/** Vanilla's door behavior runs at the same priority, first thing in the core package. */
	public static final int PRIORITY = 0;

	/** Gates the villager opened and has to close. Not saved: an unloaded villager leaves them as they are. */
	private static final Attachment<Set<BlockPos>> OPENED = Platform.INSTANCE.attachment(FairTrade.id("opened_gates"), null);

	private Gates() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/** Whether this villager may open the gate at pos. */
	public static boolean mayOpen(Villager villager, BlockPos gate) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled) {
			return false;
		}

		return switch (config.shops.villagersOpenGates) {
			case ALWAYS -> true;
			case NEVER -> false;
			case OWN_SHOP -> villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
				.filter(site -> site.dimension().equals(villager.level().dimension()))
				.map(site -> site.pos().closerToCenterThan(Vec3.atCenterOf(gate), config.shops.gateRadius))
				.orElse(false);
		};
	}

	/** For the path finder: a closed gate this mob, a villager, may open is a door to it. */
	public static boolean passable(@Nullable Mob mob, BlockGetter level, BlockPos pos) {
		if (!(mob instanceof Villager villager)) {
			return false;
		}

		BlockState state = level.getBlockState(pos);
		return state.getBlock() instanceof FenceGateBlock && !state.getValue(FenceGateBlock.OPEN) && mayOpen(villager, pos);
	}

	/** In the villager's core package: opens gates on its path and closes the ones it went through. */
	public static OneShot<Villager> create() {
		return BehaviorBuilder.create(i -> i.group(i.registered(MemoryModuleType.PATH))
			.apply(i, pathMemory -> (level, villager, timestamp) -> {
				Optional<Path> path = i.tryGet(pathMemory);
				Node from = null;
				Node to = null;
				if (path.isPresent() && !path.get().notStarted() && !path.get().isDone()) {
					from = path.get().getPreviousNode();
					to = path.get().getNextNode();
					open(level, villager, from);
					open(level, villager, to);
				}

				closeBehind(level, villager, from, to);
				return false;
			}));
	}

	private static void open(ServerLevel level, Villager villager, @Nullable Node node) {
		if (node == null) {
			return;
		}

		BlockPos pos = node.asBlockPos();
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof FenceGateBlock) || state.getValue(FenceGateBlock.OPEN) || !mayOpen(villager, pos)) {
			return;
		}

		setOpen(level, villager, pos, state, true);
		Set<BlockPos> opened = new HashSet<>(OPENED.getOrElse(villager, Set.of()));
		opened.add(pos.immutable());
		OPENED.set(villager, Set.copyOf(opened));
	}

	/**
	 * Closes the gates the villager opened once it is through: not the ones on the step it is taking, and not while
	 * someone stands in the gateway.
	 */
	private static void closeBehind(ServerLevel level, Villager villager, @Nullable Node from, @Nullable Node to) {
		Set<BlockPos> opened = OPENED.get(villager);
		if (opened == null) {
			return;
		}

		Set<BlockPos> left = new HashSet<>();
		for (BlockPos gate : opened) {
			if (from != null && from.asBlockPos().equals(gate) || to != null && to.asBlockPos().equals(gate)) {
				left.add(gate);
				continue;
			}

			if (!level.isLoaded(gate)) {
				continue;
			}

			BlockState state = level.getBlockState(gate);
			if (!(state.getBlock() instanceof FenceGateBlock) || !state.getValue(FenceGateBlock.OPEN)) {
				continue;
			}

			// Left open while somebody stands in it, but never for a hostile mob: the gate shuts in its face.
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(gate).inflate(0.2), entity -> entity.isAlive() && !(entity instanceof Enemy)).isEmpty()) {
				left.add(gate);
				continue;
			}

			setOpen(level, villager, gate, state, false);
		}

		OPENED.set(villager, left.isEmpty() ? null : Set.copyOf(left));
	}

	private static void setOpen(ServerLevel level, Villager villager, BlockPos pos, BlockState state, boolean open) {
		level.setBlock(pos, state.setValue(FenceGateBlock.OPEN, open), Block.UPDATE_CLIENTS | Block.UPDATE_IMMEDIATE);
		level.playSound(null, pos, open ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE, SoundSource.BLOCKS, 1.0F,
			level.getRandom().nextFloat() * 0.1F + 0.9F);
		level.gameEvent(villager, open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE, pos);
	}

	/** For tests: gates the villager still has to close. */
	public static Set<BlockPos> toClose(Villager villager) {
		return OPENED.getOrElse(villager, Set.of());
	}
}
