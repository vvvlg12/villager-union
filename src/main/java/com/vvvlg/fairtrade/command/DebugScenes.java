package com.vvvlg.fairtrade.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.PersonalSchedule;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.ConfinementCheck;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * What the debug panel does to the villagers near the player, the way a player would, for the union to hold it against
 * them as it holds the real thing: a villager locked in a cell or put in a boat (counted as if the player had traded
 * with it, which is the offence), hit, killed, worked into sick leave by a schedule the player set, its bed broken. And
 * a small village to do it in.
 */
final class DebugScenes {
	/** How far from the player a villager is looked for. */
	private static final double REACH = 16.0;
	private static final String ENTITY_TAG = "fairtrade_debug_village";
	static final int RADIUS = 8;
	static final int HEIGHT = 4;

	/**
	 * A home of the test village: the villager's workstation and the foot of its bed, both from the bell.
	 */
	private record Home(ResourceKey<VillagerProfession> profession, Block station, ResourceKey<PoiType> poi, BlockPos at, BlockPos bed) {
	}

	private static final List<Home> HOMES = List.of(
		new Home(VillagerProfession.FARMER, Blocks.COMPOSTER, PoiTypes.FARMER, new BlockPos(-5, 0, -5), new BlockPos(-7, 0, -5)),
		new Home(VillagerProfession.LIBRARIAN, Blocks.LECTERN, PoiTypes.LIBRARIAN, new BlockPos(5, 0, -5), new BlockPos(7, 0, -5)),
		new Home(VillagerProfession.ARMORER, Blocks.BLAST_FURNACE, PoiTypes.ARMORER, new BlockPos(-5, 0, 1), new BlockPos(-7, 0, 1)),
		new Home(VillagerProfession.FLETCHER, Blocks.FLETCHING_TABLE, PoiTypes.FLETCHER, new BlockPos(5, 0, 1), new BlockPos(7, 0, 1)));

	private DebugScenes() {
	}

	// ---- The test village ----------------------------------------------------------------------------------------------

	/**
	 * A small village round a bell 5 blocks north of the player: four villagers each with its workstation and bed, a
	 * child and the village's iron golem, on a floor cleared for it. Refuses when something would be destroyed, unless
	 * forced; built again in the same place, it replaces its villagers.
	 */
	static int village(CommandSourceStack source, boolean force) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		BlockPos origin = player.blockPosition().north(5);
		int obstructions = obstructions(level, origin);
		if (obstructions > 0 && !force) {
			source.sendFailure(ServerText.tr("fairtrade.debug.scene.village_occupied", obstructions, RADIUS * 2 + 1));
			return 0;
		}

		AABB area = AABB.encapsulatingFullBlocks(origin.offset(-RADIUS, -1, -RADIUS), origin.offset(RADIUS, HEIGHT, RADIUS));
		for (Entity entity : level.getEntitiesOfClass(Entity.class, area, entity -> entity.entityTags().contains(ENTITY_TAG))) {
			entity.discard();
		}

		for (int x = -RADIUS; x <= RADIUS; x++) {
			for (int z = -RADIUS; z <= RADIUS; z++) {
				level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				for (int y = 0; y <= HEIGHT; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}

		level.setBlockAndUpdate(origin, Blocks.BELL.defaultBlockState());
		for (int i = 0; i < HOMES.size(); i++) {
			Home home = HOMES.get(i);
			BlockPos station = origin.offset(home.at());
			BlockPos foot = origin.offset(home.bed());
			BlockPos head = foot.relative(Direction.SOUTH);
			level.setBlockAndUpdate(station, home.station().defaultBlockState());
			BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
			level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
			level.setBlockAndUpdate(head, bed.setValue(BedBlock.PART, BedPart.HEAD));
			Villager villager = villager(level, origin, origin.offset(2 * i - 3, 0, -2), home.profession());
			claim(level, villager, home.poi(), station, MemoryModuleType.JOB_SITE);
			claim(level, villager, PoiTypes.HOME, head, MemoryModuleType.HOME);
			villager.getOffers();
		}

		villager(level, origin, origin.offset(0, 0, 2), null);
		IronGolem golem = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND);
		if (golem != null) {
			golem.snapTo(origin.getX() + 0.5, origin.getY(), origin.getZ() - 6.5);
			golem.addTag(ENTITY_TAG);
			level.addFreshEntity(golem);
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.scene.village"), true);
		return 1;
	}

	/** Blocks in the way (the floor below is replaced as it is). */
	private static int obstructions(ServerLevel level, BlockPos origin) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-RADIUS, 0, -RADIUS), origin.offset(RADIUS, HEIGHT, RADIUS))) {
			BlockState state = level.getBlockState(pos);
			if (level.getBlockEntity(pos) != null || !state.canBeReplaced()) {
				count++;
			}
		}

		return count;
	}

	/** A villager of the bell's village: a grown-up of the profession, or a child just born. */
	private static Villager villager(ServerLevel level, BlockPos bell, BlockPos pos, @Nullable ResourceKey<VillagerProfession> profession) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (villager == null) {
			throw new IllegalStateException("could not create a villager");
		}

		villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180.0F, 0.0F);
		if (profession == null) {
			villager.setAge(AgeableMob.BABY_START_AGE);
		} else {
			// Some experience, so it keeps its profession whatever happens to its workstation.
			villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), profession).withLevel(1));
			villager.setVillagerXp(1);
		}

		villager.addTag(ENTITY_TAG);
		level.addFreshEntity(villager);
		villager.refreshBrain(level);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), bell));
		return villager;
	}

	/** The villager takes the point of interest as its own (its workstation, its bed), as it would find it itself. */
	private static void claim(ServerLevel level, Villager villager, ResourceKey<PoiType> poi, BlockPos pos, MemoryModuleType<GlobalPos> memory) {
		if (level.getPoiManager().take(type -> type.is(poi), (type, p) -> p.equals(pos), pos, 1).isPresent()) {
			villager.getBrain().setMemory(memory, GlobalPos.of(level.dimension(), pos));
		} else {
			FairTrade.LOGGER.warn("debug village: {} could not claim {}", villager, pos);
		}
	}

	// ---- Done to a villager ----------------------------------------------------------------------------------------------

	/** The grown-up villager of a village (with a bell) nearest the player that the test allows; says so if none. */
	private static Optional<Villager> nearest(CommandSourceStack source, ServerPlayer player, Predicate<Villager> test) {
		ServerLevel level = source.getLevel();
		Optional<Villager> found = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(REACH),
				v -> v.isAlive() && !v.isBaby() && Laws.bellOf(v, level) != null && test.test(v)).stream()
			.min(Comparator.comparingDouble(player::distanceToSqr));
		if (found.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.no_villager", (int) REACH));
		}

		return found;
	}

	/** Shut in a 1x1 glass cell where it stands, its head too, then traded with. Blocks already there stay. */
	static int cage(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = Union.enabled() ? nearest(source, player, v -> !v.isPassenger() && !isPrisoner(v)) : Optional.empty();
		if (!Union.enabled()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.no_union"));
		}

		if (found.isEmpty()) {
			return 0;
		}

		Villager villager = found.get();
		BlockPos at = villager.blockPosition();
		villager.getNavigation().stop();
		villager.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		for (Direction side : Direction.Plane.HORIZONTAL) {
			glass(level, at.relative(side));
			glass(level, at.relative(side).above());
		}

		glass(level, at.above(2));
		glass(level, at.below());
		Union.debugOffend(level, Laws.bellOf(villager, level), player, UnionState.Reason.PRISONERS, UnionState.Cause.CELLS,
			ConfigManager.get().rallies.prisonerPoints, villager);
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.scene.cage", villager.getDisplayName(), at.getX(), at.getY(), at.getZ()), false);
		return 1;
	}

	private static boolean isPrisoner(Villager villager) {
		return ConfinementCheck.isConfined(villager, ConfigManager.get().detection.minFreeArea,
			ConfigManager.get().detection.floodFillLimit);
	}

	private static void glass(ServerLevel level, BlockPos pos) {
		if (level.getBlockState(pos).canBeReplaced()) {
			level.setBlockAndUpdate(pos, Blocks.GLASS.defaultBlockState());
		}
	}

	/** Sat in a boat where it stands, then traded with. */
	static int boat(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		if (!Union.enabled()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.no_union"));
			return 0;
		}

		Optional<Villager> found = nearest(source, player, v -> !v.isPassenger() && !isPrisoner(v));
		Boat boat = found.isPresent() ? EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND) : null;
		if (boat == null) {
			return 0;
		}

		Villager villager = found.get();
		villager.getNavigation().stop();
		boat.snapTo(villager.getX(), villager.getY(), villager.getZ());
		level.addFreshEntity(boat);
		villager.startRiding(boat, true, true);
		Union.debugOffend(level, Laws.bellOf(villager, level), player, UnionState.Reason.PRISONERS, UnionState.Cause.BOATS,
			ConfigManager.get().rallies.prisonerPoints, villager);
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.scene.boat", villager.getDisplayName()), false);
		return 1;
	}

	/** Hit by the player (once, lightly), or killed: the union notices it within the second, as it notices a real blow. */
	static int hit(CommandSourceStack source, boolean kill) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = nearest(source, player, v -> true);
		if (found.isEmpty()) {
			return 0;
		}

		Villager villager = found.get();
		Component name = villager.getDisplayName();
		villager.hurtServer(level, level.damageSources().playerAttack(player), kill ? Float.MAX_VALUE : 1.0F);
		source.sendSuccess(() -> ServerText.tr(kill ? "fairtrade.debug.scene.kill" : "fairtrade.debug.scene.hit", name), false);
		return 1;
	}

	/** Worked into sick leave by a schedule of the player's: the one it works to, now set by them. */
	static int overwork(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		if (!ConfigManager.get().laws.enabled || !ConfigManager.get().laws.fatigueEnabled) {
			source.sendFailure(ServerText.tr("fairtrade.debug.scene.no_fatigue"));
			return 0;
		}

		Optional<Villager> found = nearest(source, player, v -> Laws.fatigueApplies(v) && !Laws.fatigue(v).collapsed());
		if (found.isEmpty()) {
			return 0;
		}

		Villager villager = found.get();
		Laws.PERSONAL_SCHEDULE.set(villager, new PersonalSchedule(Laws.governing(villager, level).schedule(), Optional.of(player.getUUID()),
			player.getScoreboardName()));
		Laws.collapse(villager, level, ConfigManager.get().laws);
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.scene.overwork", villager.getDisplayName()), false);
		return 1;
	}

	/** The bed of the nearest villager that has one broken by the player, as if they had broken it themselves. */
	static int bed(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = nearest(source, player, v -> v.getBrain().getMemory(MemoryModuleType.HOME)
			.filter(home -> home.dimension().equals(level.dimension()) && level.getBlockState(home.pos()).getBlock() instanceof BedBlock).isPresent());
		if (found.isEmpty()) {
			return 0;
		}

		Villager villager = found.get();
		BlockPos home = villager.getBrain().getMemory(MemoryModuleType.HOME).orElseThrow().pos();
		Union.onBlockBroken(player, level, home, level.getBlockState(home));
		level.destroyBlock(home, false, player);
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.scene.bed", villager.getDisplayName(), home.getX(), home.getY(), home.getZ()), false);
		return 1;
	}

	/** The special order of the nearest villager working at one made now. */
	static int finishOrder(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(REACH),
				v -> v.isAlive() && Orders.inProgress(v) != null).stream()
			.min(Comparator.comparingDouble(player::distanceToSqr));
		if (found.isEmpty() || !Orders.finishNow(found.get(), level)) {
			source.sendFailure(ServerText.tr("fairtrade.debug.order.none", (int) REACH));
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.order.finished", found.get().getDisplayName()), false);
		return 1;
	}

	/**
	 * The nearest grown-up villager's bond with the player: shown, or set to the given points first. Also says how the
	 * villager is kept now, which decides whether the bond grows.
	 *
	 * @param points  the points to set, or null only to show
	 */
	static int affinity(CommandSourceStack source, @Nullable Double points) throws CommandSyntaxException {
		return affinity(source, points, 0);
	}

	/** The same, after the bond is made so many days older: it cools as if the player had stayed away that long. */
	static int affinityIdle(CommandSourceStack source, int days) throws CommandSyntaxException {
		return affinity(source, null, days);
	}

	private static int affinity(CommandSourceStack source, @Nullable Double points, int idleDays) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(REACH), v -> v.isAlive() && !v.isBaby()).stream()
			.min(Comparator.comparingDouble(player::distanceToSqr));
		if (found.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.affinity.none", (int) REACH));
			return 0;
		}

		Villager villager = found.get();
		if (points != null) {
			Affinity.setPoints(villager, player.getUUID(), points);
		}

		if (idleDays > 0) {
			Affinity.age(villager, player.getUUID(), idleDays);
		}

		FairTradeConfig.Affinity config = ConfigManager.get().affinity;
		AffinityMath.Bond bond = Affinity.bond(villager, player.getUUID());
		long today = Days.today(level);
		Component band = ServerText.tr("fairtrade.affinity.band." + config.math().band(bond.points()).key());
		AffinityMath.Conditions kept = Affinity.conditions(villager, level, null);
		Component conditions = kept == AffinityMath.Conditions.MISTREATED
			? ServerText.tr("fairtrade.affinity.conditions.mistreated", Affinity.mistreatmentText(Affinity.mistreatment(villager, level, null)))
			: ServerText.tr("fairtrade.affinity.conditions." + kept.name().toLowerCase(Locale.ROOT));
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.affinity", villager.getDisplayName(), number(bond.points()), number(config.cap), band,
			number(bond.gainedOn(today)), number(config.dailyCap), conditions), false);
		int discount = Affinity.discountTenths(villager, level, player, null);
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.affinity.price", discount > 0 ? AffinityMath.discountText(discount) : "0%", number(bond.peak()),
			number(config.math().floor(bond.peak())), config.coolingAfterDays, number(config.coolingPerDay)), false);
		return 1;
	}

	/**
	 * The player's standing with the village of the nearest villager, counted afresh: trust, the step, and what it is
	 * made of.
	 *
	 * @param deeds  deeds to add first (or take, if negative), or null only to show
	 */
	static int trust(CommandSourceStack source, @Nullable Double deeds) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = nearest(source, player, v -> true);
		if (found.isEmpty()) {
			return 0;
		}

		BlockPos bell = Laws.bellOf(found.get(), level);
		VillageTrust.View view = deeds != null ? VillageTrust.deed(level, bell, player, deeds) : VillageTrust.refresh(level, bell, player.getUUID(), player, null);
		if (view == null) {
			source.sendFailure(ServerText.tr("fairtrade.debug.trust.off"));
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.trust", number(view.trust()), ServerText.tr("fairtrade.trust.step." + view.step().key()),
			number(view.standing().bonds()), number(view.standing().deeds()), view.grievance(), view.adults()), false);
		return 1;
	}

	/**
	 * {@code /fairtrade debug trust grant <step>}: the village at the nearest villager's bell thinks of the player as
	 * that step at once (a floor under their trust, as an old bell owner has), whatever friends and deeds they have.
	 */
	static int grant(CommandSourceStack source, TrustMath.Step step) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		ServerLevel level = source.getLevel();
		Optional<Villager> found = nearest(source, player, v -> true);
		if (found.isEmpty()) {
			return 0;
		}

		BlockPos bell = Laws.bellOf(found.get(), level);
		VillageTrust.View view = bell != null ? VillageTrust.grant(level, bell, player, Math.max(0.0, ConfigManager.get().trust.math().threshold(step))) : null;
		if (view == null) {
			source.sendFailure(ServerText.tr("fairtrade.debug.trust.off"));
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.trust", number(view.trust()), ServerText.tr("fairtrade.trust.step." + view.step().key()),
			number(view.standing().bonds()), number(view.standing().deeds()), view.grievance(), view.adults()), false);
		return 1;
	}

	private static String number(double value) {
		return String.format(Locale.ROOT, "%.1f", value);
	}
}
