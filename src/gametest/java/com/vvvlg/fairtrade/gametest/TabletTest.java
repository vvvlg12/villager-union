package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.client.union.UnionTabletScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.network.UnionJournalPayload;
import com.vvvlg.fairtrade.network.UnionTabletPayload;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.ChalkSchedule;
import com.vvvlg.fairtrade.union.GrievanceHistory;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionJournal;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;

/**
 * The union tablet's chalk board, for the eye: a village at a bell (a librarian a little tired, an armorer tired, a
 * weaponsmith locked in a glass cell, a fletcher on sick leave, a fisherman kept in a boat, a child) and a week of
 * grievances against the player, with its journal. The player hits the librarian: one point, once a day. The tablet
 * used: the board slides in and is drawn in chalk. Screenshots half drawn, then "My affairs", "Villagers" and "Villages"
 * (this one and another that knows the player) drawn in full; then "More": the board grows and the journal is drawn on
 * it, and a bubble by the hit's point; in survival
 * (words, sticks) and in creative (numbers, "_creative").
 */
public class TabletTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 2600);
	private static final BlockPos BELL = CENTER;
	/** The bell of another village, and the deeds the player did there: enough for an acquaintance. */
	private static final BlockPos OTHER_BELL = CENTER.offset(40, 0, 0);
	private static final double OTHER_DEEDS = 12.0;
	private static final BlockPos LECTERN = CENTER.offset(-6, 0, -2);
	private static final BlockPos BLAST_FURNACE = CENTER.offset(6, 0, -2);
	private static final BlockPos FLETCHING_TABLE = CENTER.offset(-6, 0, 4);
	private static final BlockPos GRINDSTONE = CENTER.offset(4, 0, 9);
	private static final BlockPos BARREL = CENTER.offset(9, 0, 3);
	/** The weaponsmith's 1x1 glass cell, two blocks high. */
	private static final BlockPos CELL = CENTER.offset(0, 0, 8);
	private static final BlockPos BOAT = CENTER.offset(8, 0, 6);
	/** The end of each of the six days before today, oldest first; today the grievance's points, the hit's one in. */
	private static final List<Integer> WEEK = List.of(0, 2, 4, 9, 8, 7);
	private static final int TODAY = 7;

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// Day 10, in the morning: the week on the board needs days before today.
			server.runCommand("time set 243000");
			this.build(context, server);
			this.grievance(server);
			this.hit(context, server);
			// A second village that knows the player, a way off: a bell with a deed done there.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(OTHER_BELL.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(OTHER_BELL, Blocks.BELL.defaultBlockState());
				require(VillageTrust.deed(level, OTHER_BELL, player(s), OTHER_DEEDS) != null, "no standing at the second bell");
			});

			server.runCommand("gamemode survival @a");
			this.board(context, server, "", false);
			server.runCommand("gamemode creative @a");
			this.board(context, server, "_creative", true);
		}
	}

	private void build(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, CENTER, 14, true);
			level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
			level.setBlockAndUpdate(BLAST_FURNACE, Blocks.BLAST_FURNACE.defaultBlockState());
			level.setBlockAndUpdate(FLETCHING_TABLE, Blocks.FLETCHING_TABLE.defaultBlockState());
			level.setBlockAndUpdate(GRINDSTONE, Blocks.GRINDSTONE.defaultBlockState());
			level.setBlockAndUpdate(BARREL, Blocks.BARREL.defaultBlockState());
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlockAndUpdate(CELL.relative(side), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(CELL.relative(side).above(), Blocks.GLASS.defaultBlockState());
			}

			level.setBlockAndUpdate(CELL.above(2), Blocks.GLASS.defaultBlockState());
		});
		server.runCommand("tp @a 0 200 2597");
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			// The librarian lives (the union looks at a villager in its own ticks): the player hits it below.
			Villager librarian = this.villager(level, LECTERN.east(), VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
			tired(librarian, 22.0, false);
			this.librarianId = librarian.getUUID();
			tired(this.villager(level, BLAST_FURNACE.west(), VillagerProfession.ARMORER, BLAST_FURNACE, PoiTypes.ARMORER, true), 50.0, false);
			tired(this.villager(level, CELL, VillagerProfession.WEAPONSMITH, GRINDSTONE, PoiTypes.WEAPONSMITH, true), 30.0, false);
			tired(this.villager(level, FLETCHING_TABLE.east(), VillagerProfession.FLETCHER, FLETCHING_TABLE, PoiTypes.FLETCHER, true), FatigueMath.MAX,
				true);

			Villager fisherman = this.villager(level, BOAT, VillagerProfession.FISHERMAN, BARREL, PoiTypes.FISHERMAN, true);
			Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
			require(boat != null, "boat not created");
			boat.snapTo(BOAT.getX() + 0.5, BOAT.getY(), BOAT.getZ() + 0.5);
			level.addFreshEntity(boat);
			fisherman.startRiding(boat, true, true);
			require(fisherman.isPassenger(), "the fisherman didn't get in the boat");

			Villager child = EntityTypes.VILLAGER.create(level, EntitySpawnReason.BREEDING);
			require(child != null, "child not created");
			child.setAge(AgeableMob.BABY_START_AGE);
			child.snapTo(CENTER.getX() + 3.5, CENTER.getY(), CENTER.getZ() + 3.5);
			child.setNoAi(true);
			level.addFreshEntity(child);
			child.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		});
		context.waitTicks(20);
	}

	/** A villager of the bell's village at its job site; standing still without its AI. */
	private Villager villager(ServerLevel level, BlockPos at, ResourceKey<VillagerProfession> profession, BlockPos jobSite, ResourceKey<PoiType> poi,
		boolean noAi) {
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, profession, jobSite, poi, noAi);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager;
	}

	private static void tired(Villager villager, double fatigue, boolean sick) {
		Laws.setFatigue(villager, new FatigueState(fatigue, sick, sick ? ConfigManager.get().laws.sickLeaveHours : 0.0));
	}

	/**
	 * What the village holds against the player now (by cause, before the hit), what it held at the end of each day of
	 * the week, and the journal of that week: a fisherman in a boat, the weaponsmith in its cell twice, the fletcher
	 * worked into sick leave, the grudge fading on the quiet days.
	 */
	private void grievance(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			UnionState state = Union.at(level, BELL);
			require(state != null && level.getBlockEntity(BELL) instanceof BellBlockEntity, "no bell");
			long today = state.day();
			require(today >= GrievanceHistory.DAYS, "the world is too young for a week on the board: day " + today);
			UnionState.Grievance grievance = new UnionState.Grievance(player.getScoreboardName(), TODAY - 1,
				Set.of(UnionState.Reason.PRISONERS, UnionState.Reason.OVERWORK), today, 0, 0L, -1L,
				Map.of(UnionState.Cause.CELLS, 6, UnionState.Cause.BOATS, 2, UnionState.Cause.OVERWORK, 3));
			GrievanceHistory history = GrievanceHistory.of(today - 1, List.of(0, WEEK.get(0), WEEK.get(1), WEEK.get(2), WEEK.get(3), WEEK.get(4),
				WEEK.get(5)));
			UnionJournal journal = UnionJournal.EMPTY
				.add(UnionJournal.Entry.of(today - 5, 5000, UnionJournal.Kind.BOATS, "minecraft:fisherman", 2, 2))
				.add(UnionJournal.Entry.of(today - 4, 0, UnionJournal.Kind.DECAY, "", -1, 1))
				.add(UnionJournal.Entry.of(today - 4, 7000, UnionJournal.Kind.CELLS, "minecraft:weaponsmith", 3, 4))
				.add(UnionJournal.Entry.of(today - 3, 0, UnionJournal.Kind.DECAY, "", -1, 3))
				.add(UnionJournal.Entry.of(today - 3, 4000, UnionJournal.Kind.CELLS, "minecraft:weaponsmith", 3, 6))
				.add(UnionJournal.Entry.of(today - 3, 9000, UnionJournal.Kind.OVERWORK, "minecraft:fletcher", 3, 9))
				.add(UnionJournal.Entry.of(today - 2, 0, UnionJournal.Kind.DECAY, "", -1, 8))
				.add(UnionJournal.Entry.of(today - 1, 0, UnionJournal.Kind.DECAY, "", -1, 7))
				.add(UnionJournal.Entry.of(today, 0, UnionJournal.Kind.DECAY, "", -1, 6));
			UnionState changed = state.withGrievance(player.getUUID(), grievance).withHistory(Map.of(player.getUUID(), history))
				.withJournal(Map.of(player.getUUID(), journal));
			Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), changed);
		});
	}

	/** The player hits the librarian: a point held against them, written in the journal; hit again the same day, nothing more. */
	private void hit(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> player(s).attack(Arena.villager(s, this.librarianId)));
		for (int waited = 0; server.computeOnServer(s -> this.state(s).grievance(player(s).getUUID()).points()) < TODAY; waited += 5) {
			require(waited < 100, "hitting a villager wasn't held against the player");
			context.waitTicks(5);
		}

		server.runOnServer(s -> player(s).attack(Arena.villager(s, this.librarianId)));
		context.waitTicks(60);
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			UUID player = player(s).getUUID();
			require(state.grievance(player).points() == TODAY, "a second hit the same day was held against the player: " + state.grievance(player));
			require(state.grievance(player).causes().getOrDefault(UnionState.Cause.HIT, 0) == 1, "the hit isn't its own cause");
			UnionJournal.Entry last = state.journalOf(player).last();
			require(last.kind() == UnionJournal.Kind.HIT && last.count() == 1 && last.who().equals("minecraft:librarian") && last.after() == TODAY,
				"the hit isn't in the journal as it was: " + last);
		});
	}

	private UnionState state(MinecraftServer server) {
		UnionState state = Union.at(server.overworld(), BELL);
		require(state != null, "no bell");
		return state;
	}

	/** The tablet used by the bell: the board half drawn, "My affairs" drawn, "Villagers" drawn. */
	private void board(ClientGameTestContext context, TestServerContext server, String suffix, boolean exact) {
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Item tablet = FairTradeContent.unionTablet();
			require(tablet != null, "the union tablet isn't registered");
			player.teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() - 3.0);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(tablet));
			require(GameEvents.useItem(player, s.overworld(), InteractionHand.MAIN_HAND).consumesAction(), "using the tablet did nothing");
		});
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof UnionTabletScreen); waited += 2) {
			require(waited < 100, "the union tablet didn't open");
			context.waitTicks(2);
		}

		UnionTabletPayload data = context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).data());
		require(data.exact() == exact, "the board's numbers don't follow the game mode: exact " + data.exact());
		List<Integer> week = new ArrayList<>(WEEK);
		week.add(TODAY);
		require(data.history().equals(week), "the board's week isn't the grievance's: " + data.history());
		require(data.causes().get(UnionState.Cause.CELLS.ordinal()) > 0 && data.causes().get(UnionState.Cause.BOATS.ordinal()) > 0,
			"the board doesn't have the causes: " + data.causes());
		long locked = data.villagers().stream().filter(v -> v.is(UnionTabletPayload.Resident.LOCKED_UP)).count();
		long boat = data.villagers().stream().filter(v -> v.is(UnionTabletPayload.Resident.IN_BOAT)).count();
		long sick = data.villagers().stream().filter(v -> v.is(UnionTabletPayload.Resident.SICK)).count();
		// Five professions, each with its sign by the head: librarian, armorer, weaponsmith, fletcher, fisherman.
		long professions = data.villagers().stream().map(UnionTabletPayload.Resident::profession).filter(id -> id.startsWith("minecraft:")).distinct().count();
		require(professions == 5, "the board doesn't know the villagers' professions: " + data.villagers());
		require(data.villagers().size() == 6 && locked == 1 && boat == 1 && sick == 1,
			"the board's villagers aren't the village's: " + data.villagers().size() + " villagers, " + locked + " locked up, " + boat + " in a boat, " + sick
				+ " sick");

		// Half way through the chalk.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).freezeAt(ChalkSchedule.SLIDE_MS + ChalkSchedule.DRAW_MS / 2.0));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).animating()), "the board isn't being drawn half way through");
		context.takeScreenshot("fairtrade_tablet_drawing" + suffix);

		// Drawn: a click shows it all at once.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).skipAnimation());
		context.waitTicks(2);
		require(context.computeOnClient(mc -> !((UnionTabletScreen) mc.gui.screen()).animating()), "skipping didn't finish the drawing");
		context.takeScreenshot("fairtrade_tablet_affairs" + suffix);

		// The other page is drawn anew, the board stays.
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.flip();
			require(screen.showsVillagers() && screen.animating(), "the villagers' page isn't drawn anew");
			screen.skipAnimation();
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_villagers" + suffix);

		// "Villages": this one first, then the other that knows the player, with how far it is.
		List<UnionTabletPayload.Known> villages = data.villages();
		require(villages.size() == 2 && villages.getFirst().here() && villages.getFirst().step().equals(TrustMath.Step.STRANGER.key()),
			"the board's villages: " + villages);
		UnionTabletPayload.Known other = villages.getLast();
		require(other.distance() >= 39 && other.distance() <= 42 && other.step().equals(TrustMath.Step.ACQUAINTANCE.key()),
			"the other village on the board: " + other);
		require(exact ? other.trust() == (int) OTHER_DEEDS && other.nextAt() == (int) ConfigManager.get().trust.math().regularAt()
			: other.trust() == 0 && other.nextAt() == 0, "the numbers don't follow the game mode: " + other);
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.flip();
			require(screen.showsVillages() && screen.animating(), "the villages' page isn't drawn anew");
			screen.skipAnimation();
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_villages" + suffix);

		// "More": the board grows, the journal comes from the server and is drawn on it.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).showDetail());
		for (int waited = 0; context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).journalSize()) < 0; waited += 2) {
			require(waited < 100, "the journal didn't come");
			context.waitTicks(2);
		}

		UnionJournalPayload journal = context.computeOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).journal());
		require(journal != null && journal.exact() == exact && journal.points() == TODAY, "the journal isn't the village's: " + journal);
		List<UnionJournal.Entry> entries = journal.journal();
		server.runOnServer(s -> AdvancementsTest.require(player(s), FairTradeAdvancements.UNION_TABLET, FairTradeAdvancements.FINE_PRINT));
		require(entries.size() == 10 && entries.getLast().kind() == UnionJournal.Kind.HIT, "the journal isn't the week's: " + entries);
		require(journal.entries().getLast().text().getString().contains(Component.translatable("fairtrade.journal.who.librarian.whom").getString()),
			"the hit's line doesn't name the librarian: " + journal.entries().getLast().text().getString());
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			require(screen.showsDetail() && screen.animating(), "the detail page isn't drawn anew");
			screen.skipAnimation();
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_detail" + suffix);

		// The mouse on the hit's point: a bubble says what it was and what it cost.
		context.runOnClient(mc -> ((UnionTabletScreen) mc.gui.screen()).hover(entries.size() - 1));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_tablet_bubble" + suffix);
		context.runOnClient(mc -> {
			UnionTabletScreen screen = (UnionTabletScreen) mc.gui.screen();
			screen.hover(-1);
			screen.back();
			require(!screen.showsDetail(), "back didn't bring the short page back");
			mc.gui.setScreen(null);
		});
	}
}
