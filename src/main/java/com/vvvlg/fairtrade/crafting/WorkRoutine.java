package com.vvvlg.fairtrade.crafting;

import com.google.common.collect.ImmutableMap;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.ai.Counter;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * Part of the WORK activity: while a villager makes something (see {@link Crafting}) and a player is near enough to
 * see it, it goes round the stations of its trade ({@link WorkSteps}), holds what it works on and makes the sounds
 * of the work. One round takes as long as the making: the step it is at follows the job's progress, so a player who
 * comes by halfway finds it at the anvil, and the thing is in its hands when it is done. It holds its walk target
 * all the while, so the other work behaviors (strolls, standing behind the counter) leave it alone, and vanilla's
 * behaviors that put things in its hands (showing its trades, bone meal) wait. Players are kept off the places it
 * works at. Only looks: the making itself goes on in {@link Crafting#tick} whether anyone watches or not.
 */
public final class WorkRoutine extends Behavior<Villager> {
	/** How far from its workstation a villager looks for its stations, around and up or down. */
	private static final int REACH = 6;
	private static final int HEIGHT = 2;
	/** Stations of a kind tried, the nearest to the workstation first, before a step is left out. */
	private static final int CANDIDATES = 4;
	/** Nobody to watch farther away than this: the villager just stands at its counter. */
	private static final double WATCHED_WITHIN = 48.0;
	/** A place it can't get to in this long is given up: it works from where it got to. */
	private static final int WALK_TICKS = 200;
	/** When the thing is made, it holds it up this long. */
	private static final int SHOW_TICKS = 40;
	/** A villager that found nowhere to work looks again after this long. */
	private static final int RETRY_TICKS = 200;
	private static final float SPEED = 0.5F;
	/** Players this near the villager are kept off its places. */
	private static final double KEEP_OUT_RANGE = 12.0;
	private static final double PUSH = 0.35;
	/** How often a player who keeps getting in the way is told so. */
	private static final int WARN_TICKS = 60;
	/** Marks what a villager holds for its work, so only that is taken from its hands afterwards. */
	private static final String MARK = "fairtrade_work";

	/** Not saved: the places of a villager going round its stations now. */
	private static final Attachment<AtWork> AT_WORK = Platform.INSTANCE.attachment(FairTrade.id("at_work"), null);

	private final List<Planned> plan = new ArrayList<>();
	private final Map<UUID, Long> warned = new HashMap<>();
	private List<WorkSteps.Step> steps = List.of();
	/** The offer being made, -1 between jobs. */
	private int job = -1;
	/** The planned step it is at, -1 before the first. */
	private int current = -1;
	private boolean arrived;
	private boolean gaveUp;
	private int ticks;
	private long showUntil;
	private long retryAt;
	/** A station or place went missing: the routine ends and is planned anew. */
	private boolean lost;

	/** Where a villager at work stands at its stations. */
	public record AtWork(List<BlockPos> places) {
	}

	/** A step with the station found for it in this shop and the place to stand at it; {@code index} among the profession's steps. */
	private record Planned(int index, WorkSteps.Step step, BlockPos station, BlockPos place) {
	}

	public WorkRoutine() {
		super(ImmutableMap.of(
			MemoryModuleType.JOB_SITE, MemoryStatus.VALUE_PRESENT,
			MemoryModuleType.WALK_TARGET, MemoryStatus.REGISTERED,
			MemoryModuleType.LOOK_TARGET, MemoryStatus.REGISTERED
		), 20 * 60 * 30);
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	/** Whether the villager is going round its stations now. */
	public static boolean atWork(Villager villager) {
		return AT_WORK.has(villager);
	}

	/** Where the villager stands at its stations, if it is going round them now. */
	public static @Nullable AtWork places(Villager villager) {
		return AT_WORK.get(villager);
	}

	/** Whether the stack is something a villager took up for its work. */
	public static boolean isWorkItem(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().contains(MARK);
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		long now = level.getGameTime();
		return (now + villager.getId()) % 20 == 0 && now >= this.retryAt && wanted(level, villager) && this.planFor(level, villager, now);
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long timestamp) {
		// A trade stops it at once; the rest is looked at once a second.
		return !this.lost && villager.getTradingPlayer() == null
			&& (timestamp < this.showUntil || (timestamp + villager.getId()) % 20 != 0 || wanted(level, villager));
	}

	/** Making something, not trading, working at its shop, and somebody near enough to see it. */
	private static boolean wanted(ServerLevel level, Villager villager) {
		return Crafting.enabled() && ConfigManager.get().crafting.animations && !Crafting.jobs(villager).isEmpty()
			&& villager.getTradingPlayer() == null && level.hasNearbyAlivePlayer(villager.getX(), villager.getY(), villager.getZ(), WATCHED_WITHIN)
			&& Crafting.working(villager, level);
	}

	// ---- Planning ------------------------------------------------------------------------------------------------

	/** Finds the stations of the villager's steps around its workstation and the places to work at them; false if none. */
	private boolean planFor(ServerLevel level, Villager villager, long now) {
		this.plan.clear();
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (site.isEmpty() || !site.get().dimension().equals(level.dimension())) {
			return false;
		}

		BlockPos workstation = site.get().pos();
		String profession = villager.getVillagerData().profession().unwrapKey().map(key -> key.identifier().getPath()).orElse("");
		this.steps = WorkSteps.of(profession);
		for (int index = 0; index < this.steps.size(); index++) {
			WorkSteps.Step step = this.steps.get(index);
			Planned planned = step.station() == null ? atWorkstation(level, villager, workstation, index, step)
				: atStation(level, villager, workstation, index, step);
			if (planned != null) {
				this.plan.add(planned);
			}
		}

		if (this.plan.isEmpty()) {
			this.retryAt = now + RETRY_TICKS;
			return false;
		}

		return true;
	}

	/** The workstation's step: behind the counter if the shop has one, beside the workstation if not. */
	private static @Nullable Planned atWorkstation(ServerLevel level, Villager villager, BlockPos workstation, int index, WorkSteps.Step step) {
		Optional<BlockPos> counter = Counter.find(level, workstation);
		if (counter.isPresent() && reachable(villager, counter.get())) {
			return new Planned(index, step, workstation, counter.get());
		}

		BlockPos place = placeBy(level, villager, workstation, workstation, false);
		return place == null ? null : new Planned(index, step, workstation, place);
	}

	/** The step's station nearest to the workstation that the villager can get to. */
	private static @Nullable Planned atStation(ServerLevel level, Villager villager, BlockPos workstation, int index, WorkSteps.Step step) {
		List<BlockPos> stations = new ArrayList<>();
		for (BlockPos pos : BlockPos.betweenClosed(workstation.offset(-REACH, -HEIGHT, -REACH), workstation.offset(REACH, HEIGHT, REACH))) {
			int dx = pos.getX() - workstation.getX();
			int dz = pos.getZ() - workstation.getZ();
			if (dx * dx + dz * dz <= REACH * REACH && step.station().test(level.getBlockState(pos))) {
				stations.add(pos.immutable());
			}
		}

		stations.sort(Comparator.comparingDouble(pos -> pos.distSqr(workstation)));
		for (BlockPos station : stations.subList(0, Math.min(CANDIDATES, stations.size()))) {
			BlockPos place = placeBy(level, villager, station, workstation, step.atFluid());
			if (place != null) {
				return new Planned(index, step, station, place);
			}
		}

		return null;
	}

	/**
	 * A place beside the station to work at: room for a villager on a floor that is no work block, near enough to
	 * the workstation, and a way there. Level with the station or a step below it (an anvil on a counter); above
	 * it only at a fluid, which may be sunk in the floor. The nearest to the workstation first.
	 */
	private static @Nullable BlockPos placeBy(ServerLevel level, Villager villager, BlockPos station, BlockPos workstation, boolean fluid) {
		List<BlockPos> places = new ArrayList<>();
		for (int dy : fluid ? new int[] {0, 1, -1} : new int[] {0, -1}) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos place = station.relative(side).above(dy);
				if (standable(level, place) && Vec3.atBottomCenterOf(place).distanceTo(Vec3.atCenterOf(workstation)) <= Crafting.WORKPLACE - 0.6) {
					places.add(place);
				}
			}
		}

		places.sort(Comparator.comparingDouble(place -> place.distSqr(workstation)));
		for (BlockPos place : places) {
			if (reachable(villager, place)) {
				return place;
			}
		}

		return null;
	}

	/**
	 * Room for a villager (a carpet is no obstacle), not in fire, crops or a bush, no fluid, and a floor under it
	 * that is no work block.
	 */
	private static boolean standable(ServerLevel level, BlockPos place) {
		BlockPos below = place.below();
		BlockState floor = level.getBlockState(below);
		BlockState at = level.getBlockState(place);
		VoxelShape feet = at.getCollisionShape(level, place);
		return (feet.isEmpty() || feet.max(Direction.Axis.Y) <= 0.2)
			&& !at.is(BlockTags.FIRE) && !at.is(BlockTags.CROPS) && !at.is(Blocks.SWEET_BERRY_BUSH) && !at.is(Blocks.POWDER_SNOW)
			&& level.getBlockState(place.above()).getCollisionShape(level, place.above()).isEmpty()
			&& level.getFluidState(place).isEmpty() && level.getFluidState(place.above()).isEmpty()
			&& !floor.getCollisionShape(level, below).isEmpty() && !WorkSteps.workBlock(floor);
	}

	/** Whether the villager can walk to the place, by its own pathfinding (which keeps it off work blocks). */
	private static boolean reachable(Villager villager, BlockPos place) {
		if (isAt(villager, place)) {
			return true;
		}

		Path path = villager.getNavigation().createPath(place, 0);
		Node end = path == null ? null : path.getEndNode();
		return end != null && end.x == place.getX() && end.z == place.getZ() && Math.abs(end.y - place.getY()) <= 1;
	}

	// ---- Working -------------------------------------------------------------------------------------------------

	@Override
	protected void start(ServerLevel level, Villager villager, long timestamp) {
		// Whatever it works on stays with it if it dies.
		villager.setDropChance(EquipmentSlot.MAINHAND, 0.0F);
		// Next to the forge's lava is where it works. Vanilla's paths shun every cell beside lava or fire as much as
		// eight others, and went over walls and bells rather than along the forge.
		villager.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, 0.0F);
		this.job = -1;
		this.current = -1;
		this.showUntil = 0;
		this.lost = false;
		AT_WORK.set(villager, new AtWork(this.plan.stream().map(Planned::place).distinct().toList()));
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long timestamp) {
		this.keepOut(level, villager, timestamp);
		List<CraftingState.Job> jobs = Crafting.jobs(villager);
		CraftingState.Job job = jobs.isEmpty() ? null : jobs.getFirst();
		if (this.job >= 0 && (job == null || job.offer() != this.job)) {
			this.done(villager, timestamp);
		}

		if (timestamp < this.showUntil || job == null) {
			stay(villager);
			return;
		}

		if (job.offer() != this.job) {
			this.job = job.offer();
			this.current = -1;
		}

		int step = this.stepAt(job.progress() / (double) job.duration());
		if (step != this.current) {
			this.current = step;
			this.arrived = false;
			this.gaveUp = false;
			this.ticks = 0;
			villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
		}

		Planned planned = this.plan.get(this.current);
		if (this.ticks % 20 == 0 && !this.stillThere(level, planned)) {
			this.lost = true;
			return;
		}

		if (!this.arrived) {
			if (isAt(villager, planned.place())) {
				this.arrived = true;
				this.ticks = 0;
			} else if (++this.ticks > WALK_TICKS) {
				this.arrived = true;
				this.gaveUp = true;
				this.ticks = 0;
			} else {
				walkTo(villager, planned.place());
			}
		}

		if (this.arrived) {
			if (this.gaveUp || isAt(villager, planned.place())) {
				stay(villager);
			} else {
				// Pushed off its place: back to it.
				walkTo(villager, planned.place());
			}

			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(planned.station()));
			if (villager.position().distanceToSqr(Vec3.atCenterOf(planned.station())) < 3.0 * 3.0) {
				planned.step().effect().play(level, villager, planned.station(), this.ticks);
			}

			this.ticks++;
		}

		hold(villager, this.inHand(villager));
	}

	/** The planned step for this much of the job done, by the steps' shares of the time. */
	private int stepAt(double done) {
		int total = 0;
		for (Planned planned : this.plan) {
			total += planned.step().share();
		}

		double at = done * total;
		for (int i = 0; i < this.plan.size(); i++) {
			at -= this.plan.get(i).step().share();
			if (at < 0) {
				return i;
			}
		}

		return this.plan.size() - 1;
	}

	/**
	 * What it holds at this point of the round: what it took up at the steps before (an ingot at the lava) or made
	 * at them (the sword on the anvil), and this step's own thing once it is there. Steps left out count too: in a
	 * shop without lava it has the ingot at the water.
	 */
	private ItemStack inHand(Villager villager) {
		Planned planned = this.plan.get(this.current);
		ItemStack held = ItemStack.EMPTY;
		for (int index = 0; index <= planned.index(); index++) {
			WorkSteps.Step step = this.steps.get(index);
			boolean here = index == planned.index();
			if (step.holds() != null && (!here || this.arrived)) {
				held = new ItemStack(step.holds());
			}

			if (step.makesResult() && !here) {
				held = this.result(villager, this.job);
			}
		}

		return held;
	}

	/** The job is done (or vanilla restocked the offer): it holds up what it made a moment, then goes on. */
	private void done(Villager villager, long timestamp) {
		ItemStack made = this.result(villager, this.job);
		if (!made.isEmpty()) {
			hold(villager, made);
			villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
			this.showUntil = timestamp + SHOW_TICKS;
		}

		this.job = -1;
		this.current = -1;
	}

	/** Whether the step's station and place are still there: somebody may have broken the anvil, or built over the place. */
	private boolean stillThere(ServerLevel level, Planned planned) {
		BlockState station = level.getBlockState(planned.station());
		boolean stationThere = planned.step().station() == null ? !station.isAir() : planned.step().station().test(station);
		return stationThere && (this.gaveUp || standable(level, planned.place()));
	}

	/** What the villager makes in this job: the goods of the offer. */
	private ItemStack result(Villager villager, int offer) {
		MerchantOffers offers = villager.getOffers();
		return offer >= 0 && offer < offers.size() ? offers.get(offer).getResult().copy() : ItemStack.EMPTY;
	}

	private static void walkTo(Villager villager, BlockPos place) {
		villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(place, SPEED, 0));
	}

	/** Kept where it stands: its walk target is its own block, reached at once, and no other behavior sends it off. */
	private static void stay(Villager villager) {
		villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(villager.blockPosition(), SPEED, 0));
	}

	/** In the place's cell, as a walk there ends. */
	private static boolean isAt(Villager villager, BlockPos place) {
		return Math.abs(villager.getX() - (place.getX() + 0.5)) < 0.5 && Math.abs(villager.getZ() - (place.getZ() + 0.5)) < 0.5
			&& Math.abs(villager.getY() - place.getY()) < 1.0;
	}

	/** Puts the stack in the villager's hand, marked as its work, unless it holds that already. */
	private static void hold(Villager villager, ItemStack stack) {
		ItemStack held = villager.getMainHandItem();
		if (stack.isEmpty() ? held.isEmpty() : ItemStack.isSameItem(held, stack) && isWorkItem(held)) {
			return;
		}

		ItemStack marked = stack.copy();
		if (!marked.isEmpty()) {
			CompoundTag tag = new CompoundTag();
			tag.putBoolean(MARK, true);
			marked.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		}

		villager.setItemSlot(EquipmentSlot.MAINHAND, marked);
	}

	// ---- Players in the way --------------------------------------------------------------------------------------

	/** Players standing at the villager's places, or in its way to the next one, are pushed off them. */
	private void keepOut(ServerLevel level, Villager villager, long timestamp) {
		AtWork atWork = AT_WORK.get(villager);
		if (atWork == null || !ConfigManager.get().crafting.keepPlayersOut) {
			return;
		}

		List<BlockPos> cells = new ArrayList<>(atWork.places());
		Path path = villager.getNavigation().getPath();
		if (!this.arrived && path != null) {
			for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
				cells.add(path.getNodePos(i));
			}
		}

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || player.isPassenger() || player.isSleeping() || player.distanceToSqr(villager) > KEEP_OUT_RANGE * KEEP_OUT_RANGE) {
				continue;
			}

			for (BlockPos cell : cells) {
				AABB box = new AABB(cell.getX() + 0.1, cell.getY(), cell.getZ() + 0.1, cell.getX() + 0.9, cell.getY() + 1.8, cell.getZ() + 0.9);
				if (player.getBoundingBox().intersects(box)) {
					push(level, player, cell, cells, villager);
					this.warn(player, villager, timestamp);
					break;
				}
			}
		}
	}

	/**
	 * Out of the cell, into a free one beside it that is none of the villager's: the one the player is nearest to,
	 * away from the villager when it stands right in the middle. With no such cell, straight away from the middle.
	 */
	private static void push(ServerLevel level, ServerPlayer player, BlockPos cell, List<BlockPos> cells, Villager villager) {
		double dx = player.getX() - (cell.getX() + 0.5);
		double dz = player.getZ() - (cell.getZ() + 0.5);
		double fromX = cell.getX() + 0.5 - villager.getX();
		double fromZ = cell.getZ() + 0.5 - villager.getZ();
		Direction best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (Direction side : Direction.Plane.HORIZONTAL) {
			BlockPos next = cell.relative(side);
			if (cells.contains(next) || !open(level, next) || !open(level, next.above())) {
				continue;
			}

			double score = side.getStepX() * dx + side.getStepZ() * dz + 0.01 * (side.getStepX() * fromX + side.getStepZ() * fromZ);
			if (score > bestScore) {
				best = side;
				bestScore = score;
			}
		}

		if (best != null) {
			dx = best.getStepX();
			dz = best.getStepZ();
		}

		double length = Math.sqrt(dx * dx + dz * dz);
		if (length < 0.01) {
			dx = fromX;
			dz = fromZ;
			length = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
		}

		player.setDeltaMovement(dx / length * PUSH, player.getDeltaMovement().y, dz / length * PUSH);
		player.connection.send(new ClientboundSetEntityMotionPacket(player));
	}

	private static boolean open(ServerLevel level, BlockPos pos) {
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
	}

	private void warn(ServerPlayer player, Villager villager, long timestamp) {
		Long last = this.warned.get(player.getUUID());
		if (last == null || timestamp - last >= WARN_TICKS) {
			this.warned.put(player.getUUID(), timestamp);
			player.sendOverlayMessage(ServerText.tr("fairtrade.crafting.keep_out", villager.getDisplayName()));
		}
	}

	@Override
	protected void stop(ServerLevel level, Villager villager, long timestamp) {
		AT_WORK.remove(villager);
		villager.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, PathType.FIRE_IN_NEIGHBOR.getMalus());
		hold(villager, ItemStack.EMPTY);
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
		this.warned.clear();
	}
}
