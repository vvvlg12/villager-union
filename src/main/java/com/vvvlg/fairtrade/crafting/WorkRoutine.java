package com.vvvlg.fairtrade.crafting;

import com.google.common.collect.ImmutableMap;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.ai.Counter;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.Showcases;
import com.vvvlg.fairtrade.mixin.FurnaceAccessor;
import com.vvvlg.fairtrade.order.OrderGoods;
import com.vvvlg.fairtrade.order.OrderState;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.speech.Speech;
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
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import org.jspecify.annotations.Nullable;

/**
 * Part of the WORK activity: while a villager makes something (see {@link Crafting}) and a player is near enough to
 * see it, it goes round the stations of its trade ({@link WorkSteps}), holds what it works on and makes the sounds
 * of the work. One round takes as long as the making: the step it is at follows the job's progress, so a player who
 * comes by halfway finds it at the anvil, and the thing is in its hands when it is done. It holds its walk target
 * all the while, so the other work behaviors (strolls, standing behind the counter) leave it alone, and vanilla's
 * behaviors that put things in its hands (showing its trades, bone meal) wait. The station it works at can't be
 * used by players meanwhile, and an oven, a campfire or candles burn while it works there. Only looks: the making
 * itself goes on in {@link Crafting#tick} whether anyone watches or not.
 */
public final class WorkRoutine extends Behavior<Villager> {
	/** How far from its workstation a villager looks for its stations, around and up or down. */
	static final int REACH = 10;
	private static final int HEIGHT = 3;
	/** Stations of a kind tried, the nearest to the workstation first, before a step is left out. */
	private static final int CANDIDATES = 6;
	/** Stations of a kind a villager keeps in mind for a step, to take another when one is in use. */
	private static final int SPOTS = 3;
	/** Nobody to watch farther away than this: the villager just stands at its counter. */
	private static final double WATCHED_WITHIN = 48.0;
	/** A place it can't get to in this long is given up: it works from where it got to. */
	private static final int WALK_TICKS = 200;
	/** When the thing is made, it holds it up this long. */
	private static final int SHOW_TICKS = 40;
	/** A villager that found nowhere to work looks again after this long. */
	private static final int RETRY_TICKS = 200;
	private static final float SPEED = 0.5F;
	/** Marks what a villager holds for its work, so only that is taken from its hands afterwards. */
	private static final String MARK = "fairtrade_work";
	private static final int NONE = -1;
	/** The key of an idle round ({@link Idle}): no offer nor order has it. */
	private static final int IDLE_KEY = Integer.MIN_VALUE;
	/** Idle rounds going on, by villager; not saved. */
	private static final Map<UUID, Idle> IDLE = new HashMap<>();
	/** When each villager may start its next idle round. */
	private static final Map<UUID, Long> NEXT_IDLE = new HashMap<>();

	/** Not saved: the station a villager going round its stations works at now. */
	private static final Attachment<AtWork> AT_WORK = Platform.INSTANCE.attachment(FairTrade.id("at_work"), null);
	/** Saved: the oven, campfire or candles a villager lit for its work, put out if the game stopped meanwhile. */
	private static final Attachment<BlockPos> LIT = Platform.INSTANCE.attachment(FairTrade.id("work_lit"), BlockPos.CODEC);

	private final List<Planned> plan = new ArrayList<>();
	private List<WorkSteps.Step> steps = List.of();
	/** The key of what is being made ({@link Making}), {@link #NONE} between jobs. */
	private int job = NONE;
	/** What is being made. */
	private ItemStack made = ItemStack.EMPTY;
	/** The planned step it is at, -1 before the first. */
	private int current = -1;
	/** The station and place it works at for the current step, null while it waits for one. */
	private @Nullable Spot spot;
	private boolean arrived;
	private boolean gaveUp;
	private int ticks;
	private long showUntil;
	private long retryAt;
	/** A station or place went missing: the routine ends and is planned anew. */
	private boolean lost;
	/** The oven, campfire or candles it lit, to put out when it leaves them. */
	private @Nullable BlockPos lit;

	/**
	 * A villager going round its stations.
	 *
	 * @param station the station it works at now, null on its way
	 * @param target  the station it is at or on its way to, null while it waits for one; no other villager takes it
	 * @param place   where it stands or will stand to work at it
	 * @param planned how many steps of its round it found a station for (the others are left out)
	 * @param steps   how many steps its round has
	 */
	public record AtWork(@Nullable BlockPos station, @Nullable BlockPos target, @Nullable BlockPos place, int planned, int steps) {
	}

	/** A station for a step and the place to stand at it. */
	private record Spot(BlockPos station, BlockPos place) {
	}

	/**
	 * A step with the stations found for it in this shop, the nearest to the workstation first: when another villager
	 * works at one (smiths sharing a forge), it takes the next, or waits. {@code index} among the profession's steps.
	 */
	private record Planned(int index, WorkSteps.Step step, List<Spot> spots) {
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

	/** The villager's round, if it is going round its stations now. */
	public static @Nullable AtWork atWorkOf(Villager villager) {
		return AT_WORK.get(villager);
	}

	/** The station the villager works at now, if it is going round them and has got to one. */
	public static @Nullable BlockPos station(Villager villager) {
		AtWork atWork = AT_WORK.get(villager);
		return atWork == null ? null : atWork.station();
	}

	/** Whether the stack is something a villager took up for its work. */
	public static boolean isWorkItem(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().contains(MARK);
	}

	/**
	 * A player right-clicks a block: not one a villager works at now (its furnace while it smokes the meat, the
	 * cauldron of lava it heats an ingot in). Placing a block against it, sneaking with the block in hand, goes on.
	 */
	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (!(level instanceof ServerLevel serverLevel) || player.isSpectator() || !ConfigManager.get().crafting.lockStations || !Crafting.enabled()
			|| player.isSecondaryUseActive() && !player.getItemInHand(hand).isEmpty()) {
			return InteractionResult.PASS;
		}

		BlockPos pos = hit.getBlockPos();
		for (Villager villager : serverLevel.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(REACH + 2))) {
			if (pos.equals(station(villager))) {
				if (player instanceof ServerPlayer serverPlayer) {
					Speech.sayTo(serverPlayer, Speech.line(villager, ServerText.tr("fairtrade.crafting.in_use")).overlay());
				}

				return InteractionResult.FAIL;
			}
		}

		return InteractionResult.PASS;
	}

	@Override
	protected boolean checkExtraStartConditions(ServerLevel level, Villager villager) {
		long now = level.getGameTime();
		if ((now + villager.getId()) % 20 != 0 || now < this.retryAt) {
			return false;
		}

		if (level.hasNearbyAlivePlayer(villager.getX(), villager.getY(), villager.getZ(), WATCHED_WITHIN)) {
			maybeIdle(level, villager, now);
		}

		return wanted(level, villager) && this.planFor(level, villager, now);
	}

	@Override
	protected boolean canStillUse(ServerLevel level, Villager villager, long timestamp) {
		// A trade stops it at once; the rest is looked at once a second.
		return !this.lost && villager.getTradingPlayer() == null
			&& (timestamp < this.showUntil || (timestamp + villager.getId()) % 20 != 0 || wanted(level, villager));
	}

	/** Making something, not trading, working at its shop, and somebody near enough to see it. */
	private static boolean wanted(ServerLevel level, Villager villager) {
		return Crafting.enabled() && ConfigManager.get().crafting.animations && making(villager) != null
			&& villager.getTradingPlayer() == null && level.hasNearbyAlivePlayer(villager.getX(), villager.getY(), villager.getZ(), WATCHED_WITHIN)
			&& Crafting.working(villager, level);
	}

	/**
	 * What the villager makes now: a sold-out offer (its index is the key), or else a special order, a round of its
	 * stations after another (each with a key of its own, -2 and down), showing each kind of thing the order may turn
	 * out to be in turn. Null if nothing.
	 *
	 * @param done how much of it (of the round, for an order) is done, 0 to 1
	 */
	private record Making(int key, ItemStack item, double done) {
	}

	private static @Nullable Making making(Villager villager) {
		List<CraftingState.Job> jobs = Crafting.jobs(villager);
		if (!jobs.isEmpty()) {
			CraftingState.Job job = jobs.getFirst();
			MerchantOffers offers = villager.getOffers();
			ItemStack item = job.offer() < offers.size() ? offers.get(job.offer()).getResult().copy() : ItemStack.EMPTY;
			return new Making(job.offer(), item, job.progress() / (double) job.duration());
		}

		// On a break from the order, it doesn't work at it.
		OrderState order = Orders.working(villager);
		if (order == null) {
			return idling(villager);
		}

		int round = Orders.roundTicks();
		int number = order.progress() / round;
		return new Making(-2 - number, new ItemStack(OrderGoods.roundItem(professionOf(villager), number)), order.progress() % round / (double) round);
	}

	/** A round the villager goes with nothing to make, getting goods ready: from start to end, game time. */
	private record Idle(long start, long end, ItemStack item) {
	}

	/** The idle round going on, as a thing being made, or null; an ended one is forgotten. */
	private static @Nullable Making idling(Villager villager) {
		Idle idle = IDLE.get(villager.getUUID());
		long now = villager.level().getGameTime();
		if (idle == null || now >= idle.end()) {
			IDLE.remove(villager.getUUID());
			return null;
		}

		return new Making(IDLE_KEY, idle.item(), (now - idle.start()) / (double) (idle.end() - idle.start()));
	}

	/**
	 * With nothing to make, a villager at work now and then starts a round of its stations anyway (crafting.idle_rounds):
	 * the round of the first thing it sells, about every crafting.idle_round_pause_seconds. Only looks.
	 */
	private static void maybeIdle(ServerLevel level, Villager villager, long now) {
		FairTradeConfig.Crafting config = ConfigManager.get().crafting;
		if (!config.idleRounds || !Crafting.jobs(villager).isEmpty() || Orders.working(villager) != null || IDLE.containsKey(villager.getUUID())
			|| now < NEXT_IDLE.getOrDefault(villager.getUUID(), 0L) || !Crafting.working(villager, level)) {
			return;
		}

		// Checked once a second: a chance of one in pause seconds starts it about that often.
		if (villager.getRandom().nextInt(config.idleRoundPauseSeconds) != 0) {
			return;
		}

		List<ItemStack> goods = Showcases.goods(villager, 1);
		long end = now + config.idleRoundSeconds * 20L;
		IDLE.put(villager.getUUID(), new Idle(now, end, goods.isEmpty() ? ItemStack.EMPTY : goods.getFirst()));
		NEXT_IDLE.put(villager.getUUID(), end + config.idleRoundPauseSeconds * 10L);
	}

	/** Forgets the idle rounds: a new world. */
	public static void clear() {
		IDLE.clear();
		NEXT_IDLE.clear();
	}

	// ---- Planning ------------------------------------------------------------------------------------------------

	/**
	 * Finds the stations of the villager's steps around its workstation and the places to work at them; false if
	 * none. The steps whose station is missing or out of its reach are left out.
	 */
	private boolean planFor(ServerLevel level, Villager villager, long now) {
		this.plan.clear();
		// The round for what it makes first: a diamond sword takes another than an iron one.
		Making making = making(villager);
		this.steps = WorkSteps.of(professionOf(villager), making == null ? Items.AIR : making.item().getItem());
		this.plan.addAll(plan(level, villager, this.steps, SPOTS));
		if (this.plan.isEmpty()) {
			this.retryAt = now + RETRY_TICKS;
			return false;
		}

		return true;
	}

	/** The steps the villager finds a station and a place for around its workstation, in order, with up to {@code spots} stations each. */
	private static List<Planned> plan(ServerLevel level, Villager villager, List<WorkSteps.Step> steps, int spots) {
		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (site.isEmpty() || !site.get().dimension().equals(level.dimension())) {
			return List.of();
		}

		BlockPos workstation = site.get().pos();
		List<List<BlockPos>> stations = stations(level, workstation, steps);
		List<Planned> planned = new ArrayList<>();
		for (int index = 0; index < steps.size(); index++) {
			WorkSteps.Step step = steps.get(index);
			Planned found = step.station() == null ? atWorkstation(level, villager, workstation, index, step)
				: atStation(level, villager, workstation, index, step, stations.get(index), spots);
			if (found != null) {
				planned.add(found);
			}
		}

		return planned;
	}

	/**
	 * What the villager's round for this item would leave out in its shop, as it stands: the stations it has none of
	 * within reach, or can't get to ("lava", "the workstation"). Empty if it would do every step.
	 */
	public static List<String> missing(ServerLevel level, Villager villager, Item made) {
		return missingSteps(level, villager, made).stream().map(step -> step.station() == null ? "the workstation" : step.station().name()).toList();
	}

	/** The steps of the round for this item the villager can't do in its shop as it stands. */
	public static List<WorkSteps.Step> missingSteps(ServerLevel level, Villager villager, Item made) {
		List<WorkSteps.Step> steps = WorkSteps.of(professionOf(villager), made);
		List<Planned> planned = plan(level, villager, steps, 1);
		List<WorkSteps.Step> missing = new ArrayList<>();
		for (int index = 0; index < steps.size(); index++) {
			int i = index;
			if (planned.stream().noneMatch(found -> found.index() == i)) {
				missing.add(steps.get(index));
			}
		}

		return missing;
	}

	/** The profession's id path ("weaponsmith"). */
	public static String professionOf(Villager villager) {
		return villager.getVillagerData().profession().unwrapKey().map(key -> key.identifier().getPath()).orElse("");
	}

	/** For each step, the blocks around the workstation it can be done at, nearest to the workstation first; one look round for all. */
	private static List<List<BlockPos>> stations(ServerLevel level, BlockPos workstation, List<WorkSteps.Step> steps) {
		List<List<BlockPos>> found = new ArrayList<>();
		for (int i = 0; i < steps.size(); i++) {
			found.add(new ArrayList<>());
		}

		// Other trades' workstations within reach of any station: a station nearer to one of them is that shop's. One of
		// the same trade may share it (two smiths at one forge).
		Optional<Holder<PoiType>> ownType = level.getPoiManager().getType(workstation);
		List<BlockPos> otherShops = level.getPoiManager()
			.getInRange(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE) && !ownType.map(type::equals).orElse(false), workstation, 2 * REACH,
				PoiManager.Occupancy.IS_OCCUPIED)
			.map(PoiRecord::getPos)
			.toList();
		for (BlockPos pos : BlockPos.betweenClosed(workstation.offset(-REACH, -HEIGHT, -REACH), workstation.offset(REACH, HEIGHT, REACH))) {
			int dx = pos.getX() - workstation.getX();
			int dz = pos.getZ() - workstation.getZ();
			if (dx * dx + dz * dz > REACH * REACH) {
				continue;
			}

			BlockState state = level.getBlockState(pos);
			if (state.isAir() || anotherShops(pos, workstation, otherShops)) {
				continue;
			}

			for (int i = 0; i < steps.size(); i++) {
				if (steps.get(i).station() != null && steps.get(i).station().test(state)) {
					found.get(i).add(pos.immutable());
				}
			}
		}

		for (List<BlockPos> list : found) {
			list.sort(Comparator.comparingDouble(pos -> pos.distSqr(workstation)));
		}

		return found;
	}

	/**
	 * Whether the block is nearer to another trade's workstation than to this one: part of that villager's shop, so a
	 * fletcher's logs are no neighbour's walls.
	 */
	private static boolean anotherShops(BlockPos pos, BlockPos workstation, List<BlockPos> otherShops) {
		double own = pos.distSqr(workstation);
		for (BlockPos other : otherShops) {
			if (pos.distSqr(other) < own) {
				return true;
			}
		}

		return false;
	}

	/** The workstation's step: behind the counter if the shop has one, beside the workstation if not. */
	private static @Nullable Planned atWorkstation(ServerLevel level, Villager villager, BlockPos workstation, int index, WorkSteps.Step step) {
		Optional<BlockPos> counter = Counter.find(level, workstation);
		if (counter.isPresent() && reachable(villager, counter.get())) {
			return new Planned(index, step, List.of(new Spot(workstation, counter.get())));
		}

		BlockPos place = placeBy(level, villager, workstation, workstation, 0, 1);
		return place == null ? null : new Planned(index, step, List.of(new Spot(workstation, place)));
	}

	/**
	 * The step's stations nearest to the workstation that the villager can get to, up to {@code spots} of them.
	 * Stations with no room to stand beside them (the top row of a bookshelf wall, a block inside a wall) are passed
	 * over without counting; of the others, the {@link #CANDIDATES} nearest are tried with the pathfinder.
	 */
	private static @Nullable Planned atStation(ServerLevel level, Villager villager, BlockPos workstation, int index, WorkSteps.Step step,
		List<BlockPos> stations, int spots) {
		List<Spot> found = new ArrayList<>();
		int tried = 0;
		for (BlockPos station : stations) {
			List<BlockPos> places = places(level, station, workstation, step.station().above(), step.station().below());
			if (places.isEmpty()) {
				continue;
			}

			BlockPos place = firstReachable(villager, places);
			if (place != null) {
				found.add(new Spot(station, place));
			}

			if (found.size() >= spots || ++tried >= CANDIDATES) {
				break;
			}
		}

		return found.isEmpty() ? null : new Planned(index, step, List.copyOf(found));
	}

	/**
	 * The first of the step's stations no other villager works at or is on its way to, nor stands where this one
	 * would stand; null if all are in use.
	 */
	private static @Nullable Spot freeSpot(ServerLevel level, Villager villager, Planned planned) {
		List<Villager> others = level.getEntitiesOfClass(Villager.class, new AABB(planned.spots().getFirst().station()).inflate(2 * REACH),
			other -> other != villager && AT_WORK.has(other));
		for (Spot spot : planned.spots()) {
			boolean taken = false;
			for (Villager other : others) {
				AtWork work = AT_WORK.get(other);
				if (work != null && (spot.station().equals(work.target()) || spot.place().equals(work.place()))) {
					taken = true;
					break;
				}
			}

			if (!taken) {
				return spot;
			}
		}

		return null;
	}

	/**
	 * A place beside the station to work at: room for a villager on a floor that is no work block, near enough to
	 * the workstation, and a way there. Level with the station, or as far below or above it as the station allows
	 * (an anvil on a counter, chains from the ceiling, lava sunk in the floor). The nearest to the workstation first.
	 */
	private static @Nullable BlockPos placeBy(ServerLevel level, Villager villager, BlockPos station, BlockPos workstation, int above, int below) {
		return firstReachable(villager, places(level, station, workstation, above, below));
	}

	private static @Nullable BlockPos firstReachable(Villager villager, List<BlockPos> places) {
		for (BlockPos place : places) {
			if (reachable(villager, place)) {
				return place;
			}
		}

		return null;
	}

	/** The cells beside the station a villager could stand in to work, nearest to the workstation first. */
	private static List<BlockPos> places(ServerLevel level, BlockPos station, BlockPos workstation, int above, int below) {
		List<BlockPos> places = new ArrayList<>();
		for (int dy = -below; dy <= above; dy++) {
			for (Direction side : Direction.Plane.HORIZONTAL) {
				BlockPos place = station.relative(side).above(dy);
				if (standable(level, place) && Vec3.atBottomCenterOf(place).distanceTo(Vec3.atCenterOf(workstation)) <= Crafting.WORKPLACE - 0.6) {
					places.add(place);
				}
			}
		}

		places.sort(Comparator.comparingDouble(place -> place.distSqr(workstation)));
		return places;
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
		this.job = NONE;
		this.made = ItemStack.EMPTY;
		this.current = -1;
		this.showUntil = 0;
		this.lost = false;
		this.spot = null;
		AT_WORK.set(villager, new AtWork(null, null, null, this.plan.size(), this.steps.size()));
	}

	@Override
	protected void tick(ServerLevel level, Villager villager, long timestamp) {
		Making making = making(villager);
		if (this.job != NONE && (making == null || making.key() != this.job)) {
			this.done(level, villager, timestamp);
		}

		if (timestamp < this.showUntil || making == null) {
			stay(villager);
			return;
		}

		if (making.key() != this.job) {
			this.job = making.key();
			this.made = making.item();
			this.current = -1;
			// The next thing may take another round (a diamond sword after an iron one): its stations are found anew.
			if (!WorkSteps.of(professionOf(villager), this.made.getItem()).equals(this.steps) && !this.planFor(level, villager, timestamp)) {
				this.lost = true;
				return;
			}
		}

		int step = this.stepAt(making.done());
		if (step != this.current) {
			this.leave(level, villager);
			this.current = step;
		}

		Planned planned = this.plan.get(this.current);
		if (this.spot == null) {
			// Another villager works at the station (smiths sharing a forge): it takes another of its kind, or waits
			// where it is until one is free, looking again once a second.
			this.spot = this.ticks++ % 20 == 0 ? freeSpot(level, villager, planned) : null;
			if (this.spot == null) {
				stay(villager);
				hold(villager, this.inHand(villager));
				return;
			}

			this.ticks = 0;
			// An idle round only looks: it keeps no station from another villager.
			AT_WORK.set(villager, new AtWork(null, this.job == IDLE_KEY ? null : this.spot.station(), this.spot.place(), this.plan.size(), this.steps.size()));
		}

		Spot spot = this.spot;
		if (this.ticks % 20 == 0 && !this.stillThere(level, planned, spot)) {
			this.lost = true;
			return;
		}

		if (!this.arrived) {
			if (isAt(villager, spot.place())) {
				this.arrive(level, villager, spot);
			} else if (++this.ticks > WALK_TICKS) {
				this.gaveUp = true;
				this.arrive(level, villager, spot);
			} else {
				walkTo(villager, spot.place());
			}
		}

		if (this.arrived) {
			if (this.gaveUp || isAt(villager, spot.place())) {
				stay(villager);
			} else {
				// Pushed off its place: back to it.
				walkTo(villager, spot.place());
			}

			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(spot.station()));
			if (villager.position().distanceToSqr(Vec3.atCenterOf(spot.station())) < 4.5 * 4.5) {
				planned.step().effect().play(level, villager, spot.station(), this.ticks);
			}

			this.ticks++;
		}

		hold(villager, this.inHand(villager));
	}

	/**
	 * At the step's station: it works there now, and lights it if it is an oven, a campfire or candles. An idle round
	 * only looks: the station stays free for players and other villagers, and nothing is lit.
	 */
	private void arrive(ServerLevel level, Villager villager, Spot spot) {
		this.arrived = true;
		this.ticks = 0;
		boolean idle = this.job == IDLE_KEY;
		AT_WORK.set(villager, new AtWork(idle ? null : spot.station(), idle ? null : spot.station(), spot.place(), this.plan.size(), this.steps.size()));
		if (!this.gaveUp && !idle) {
			this.light(level, villager, spot.station());
		}
	}

	/**
	 * An oven the villager lit for its work while the game stopped: out it goes (with no fuel of its own burning), it
	 * lit nothing now that it isn't at work. Called once a second.
	 */
	static void putOutLeftLit(Villager villager, ServerLevel level) {
		BlockPos pos = LIT.get(villager);
		if (pos != null && !AT_WORK.has(villager)) {
			LIT.remove(villager);
			putOut(level, pos);
		}
	}

	/** Off to another step (or done): the station is free again and what it lit goes out. */
	private void leave(ServerLevel level, Villager villager) {
		this.spot = null;
		this.arrived = false;
		this.gaveUp = false;
		this.ticks = 0;
		if (this.lit != null) {
			putOut(level, this.lit);
			this.lit = null;
			LIT.remove(villager);
		}

		villager.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
		if (AT_WORK.has(villager)) {
			AT_WORK.set(villager, new AtWork(null, null, null, this.plan.size(), this.steps.size()));
		}
	}

	/** Lights an unlit furnace, smoker, blast furnace, campfire or candles while it works at them. */
	private void light(ServerLevel level, Villager villager, BlockPos station) {
		BlockState state = level.getBlockState(station);
		boolean lightable = state.getBlock() instanceof AbstractFurnaceBlock ? !state.getValue(BlockStateProperties.LIT)
			: state.is(BlockTags.CAMPFIRES) ? CampfireBlock.canLight(state) : state.is(BlockTags.CANDLES) && CandleBlock.canLight(state);
		if (lightable) {
			level.setBlockAndUpdate(station, state.setValue(BlockStateProperties.LIT, true));
			this.lit = station.immutable();
			LIT.set(villager, this.lit);
		}
	}

	/** Puts out what it lit, unless a furnace has fuel of its own burning by now. */
	private static void putOut(ServerLevel level, BlockPos lit) {
		BlockState state = level.getBlockState(lit);
		boolean burning = level.getBlockEntity(lit) instanceof FurnaceAccessor furnace && furnace.fairtrade$litTimeRemaining() > 0;
		if (state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT) && !burning) {
			level.setBlockAndUpdate(lit, state.setValue(BlockStateProperties.LIT, false));
		}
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
	 * shop without lava it has the ingot at the anvil.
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
				held = this.made.copy();
			}
		}

		return held;
	}

	/** The job is done (or vanilla restocked the offer): it holds up what it made a moment, then goes on. */
	private void done(ServerLevel level, Villager villager, long timestamp) {
		this.leave(level, villager);
		// An idle round made nothing: nothing to show.
		if (!this.made.isEmpty() && this.job != IDLE_KEY) {
			hold(villager, this.made);
			this.showUntil = timestamp + SHOW_TICKS;
		}

		this.job = NONE;
		this.made = ItemStack.EMPTY;
		this.current = -1;
	}

	/** Whether the step's station and place are still there: somebody may have broken the anvil, or built over the place. */
	private boolean stillThere(ServerLevel level, Planned planned, Spot spot) {
		BlockState station = level.getBlockState(spot.station());
		boolean stationThere = planned.step().station() == null ? !station.isAir() : planned.step().station().test(station);
		return stationThere && (this.gaveUp || standable(level, spot.place()));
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

	@Override
	protected void stop(ServerLevel level, Villager villager, long timestamp) {
		this.leave(level, villager);
		AT_WORK.remove(villager);
		villager.setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, PathType.FIRE_IN_NEIGHBOR.getMalus());
		hold(villager, ItemStack.EMPTY);
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
	}
}
