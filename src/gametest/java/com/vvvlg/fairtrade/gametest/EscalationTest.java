package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.laws.BellProtection;
import com.vvvlg.fairtrade.trader.ConfinementCheck;
import com.vvvlg.fairtrade.union.Breakout;
import com.vvvlg.fairtrade.union.JailbreakMode;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The rally's escalations and the cells they are about, each a bug found in play:
 * <ul>
 *   <li>a cell walled only at face height (glass panes over open feet) is a cell: the villager can't get out under it;
 *       with the panes gone it is free again;</li>
 *   <li>a 1x1 glass cell two blocks high is broken open (both blocks of a side), and the prisoner set free;</li>
 *   <li>a villager kept in a boat: the boat is broken and drops as an item;</li>
 *   <li>the iron golem walks up to a boycotted player in survival and hits once: health down, never below four
 *       hearts, and noted for the day.</li>
 * </ul>
 * Server side only, run in the client game test like the others (they need the integrated server).
 */
public class EscalationTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 2000);
	private static final BlockPos BELL = CENTER;
	private static final BlockPos LECTERN = CENTER.offset(-6, 0, -2);
	private static final BlockPos BLAST_FURNACE = CENTER.offset(6, 0, -2);
	private static final BlockPos FLETCHING_TABLE = CENTER.offset(-6, 0, 4);
	private static final BlockPos GRINDSTONE = CENTER.offset(4, 0, 9);
	/** The cell walled only at face height. */
	private static final BlockPos FACE_CELL = CENTER.offset(-8, 0, -8);
	/** The 1x1 glass cell, two blocks high. */
	private static final BlockPos CELL = CENTER.offset(0, 0, 8);
	/** Where the villager sits in a boat. */
	private static final BlockPos BOAT = CENTER.offset(8, 0, 6);

	private UUID prisonerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("difficulty normal");
			server.runCommand("gamerule mob_griefing true");
			this.build(context, server);

			// ESCAPE, the default, first: nothing broken, no mob griefing needed. Then the breaking ones.
			this.prisonerEscapes(context, server);
			server.runOnServer(s -> ConfigManager.get().rallies.jailbreakMode = JailbreakMode.BREAK);
			this.cellAtFaceHeight(server);
			this.glassCellIsBrokenOpen(context, server);
			this.freedPrisonerDies(context, server);
			this.swappedBlockIsNotBroken(context, server);
			this.boatIsBroken(context, server);
			this.golemWarns(context, server);
			server.runOnServer(s -> ConfigManager.get().rallies.jailbreakMode = JailbreakMode.ESCAPE);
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
		});
		server.runCommand("tp @a 0 200 1995");
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			this.villager(level, LECTERN.east(), VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
			this.villager(level, BLAST_FURNACE.west(), VillagerProfession.ARMORER, BLAST_FURNACE, PoiTypes.ARMORER, false);
			this.villager(level, FLETCHING_TABLE.east(), VillagerProfession.FLETCHER, FLETCHING_TABLE, PoiTypes.FLETCHER, false);
		});
		context.waitTicks(20);
	}

	private UUID villager(ServerLevel level, BlockPos at, ResourceKey<VillagerProfession> profession, BlockPos jobSite, ResourceKey<PoiType> poi,
		boolean noAi) {
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, profession, jobSite, poi, noAi);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager.getUUID();
	}

	/** A villager of the village with no job, standing still. */
	private static Villager loose(ServerLevel level, BlockPos at) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		require(villager != null, "villager not created");
		villager.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		villager.setNoAi(true);
		level.addFreshEntity(villager);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager;
	}

	/**
	 * The bug: glass panes round the villager's head, nothing at its feet. Path types call a pane "open", so the cell
	 * didn't count; the villager can't pass under them. Panes gone, it is free.
	 */
	private void cellAtFaceHeight(TestServerContext server) {
		FairTradeConfig.Detection detection = ConfigManager.get().detection;
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager villager = loose(level, FACE_CELL);
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlockAndUpdate(FACE_CELL.relative(side).above(), Blocks.GLASS_PANE.defaultBlockState());
			}

			require(ConfinementCheck.isConfined(villager, detection.minFreeArea, detection.floodFillLimit),
				"a villager with panes round its head counts as free");
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlockAndUpdate(FACE_CELL.relative(side).above(), Blocks.AIR.defaultBlockState());
			}

			require(!ConfinementCheck.isConfined(villager, detection.minFreeArea, detection.floodFillLimit),
				"a villager on open ground counts as locked up");
			// Iron bars at face height on one side only: it walks out the other way.
			level.setBlockAndUpdate(FACE_CELL.north().above(), Blocks.IRON_BARS.defaultBlockState());
			require(!ConfinementCheck.isConfined(villager, detection.minFreeArea, detection.floodFillLimit),
				"bars on one side lock a villager up");
			level.setBlockAndUpdate(FACE_CELL.north().above(), Blocks.AIR.defaultBlockState());
			villager.discard();
		});
	}

	/**
	 * jailbreak_mode ESCAPE (0.4.2): with mob griefing off and a glass cell all round, the prisoner turns up at the bell,
	 * the cell whole, a note left in it, and the rally ends with the prisoner freed.
	 */
	private void prisonerEscapes(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("gamerule mob_griefing false");
		this.glassCell(context, server);
		this.rallyWithIgnored(server);
		// A rally holds its bell: explosions spare it and the block it stands on, not the blocks round it (0.4.2).
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(BellProtection.isProtected(level, BELL, level.getBlockState(BELL)), "an explosion would take the bell of a rally");
			require(BellProtection.isProtected(level, BELL.below(), level.getBlockState(BELL.below())), "an explosion would take the floor of a rally's bell");
			require(!BellProtection.isProtected(level, BELL.east(), level.getBlockState(BELL.east())), "a block beside the bell is spared too");
		});
		this.waitFor(context, server, 20 * 120, s -> this.state(s).rally().isEmpty(),
			() -> "the prisoner didn't escape: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (Direction side : Direction.Plane.HORIZONTAL) {
				require(level.getBlockState(CELL.relative(side)).is(Blocks.GLASS) && level.getBlockState(CELL.relative(side).above()).is(Blocks.GLASS),
					"the cell was broken on its " + side + " side in ESCAPE mode");
			}

			Villager prisoner = Arena.villager(s, this.prisonerId);
			require(prisoner.position().closerThan(Vec3.atCenterOf(BELL), 4.0), "the prisoner isn't at the bell: " + prisoner.position());
			boolean note = !level.getEntitiesOfClass(ItemEntity.class, new AABB(CELL).inflate(3), item -> item.getItem().is(Items.PAPER)).isEmpty();
			require(note, "no note left in the cell");
			AdvancementsTest.require(player(s), FairTradeAdvancements.JAILBREAK);
			prisoner.discard();
			level.getEntitiesOfClass(ItemEntity.class, new AABB(CELL).inflate(3)).forEach(ItemEntity::discard);
		});
		server.runCommand("gamerule mob_griefing true");
	}

	/** The bug: a 1x1 glass cell two blocks high was never broken, one block being no way out. */
	private void glassCellIsBrokenOpen(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlockAndUpdate(CELL.relative(side), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(CELL.relative(side).above(), Blocks.GLASS.defaultBlockState());
			}

			level.setBlockAndUpdate(CELL.above(2), Blocks.GLASS.defaultBlockState());
			this.prisonerId = this.villager(level, CELL, VillagerProfession.WEAPONSMITH, GRINDSTONE, PoiTypes.WEAPONSMITH, true);
		});
		context.waitTicks(20);
		this.rallyWithIgnored(server);
		this.waitFor(context, server, 20 * 120, s -> this.state(s).rally().isEmpty(),
			() -> "the picketers didn't break the glass cell open: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			int open = 0;
			for (Direction side : Direction.Plane.HORIZONTAL) {
				open += level.getBlockState(CELL.relative(side)).isAir() ? 1 : 0;
				open += level.getBlockState(CELL.relative(side).above()).isAir() ? 1 : 0;
			}

			require(open == 2, "the opening is " + open + " blocks, not one side's two");
			boolean dropped = !level.getEntitiesOfClass(ItemEntity.class, new AABB(CELL).inflate(4), item -> item.getItem().is(Items.GLASS)).isEmpty();
			require(dropped, "the glass didn't drop as an item");
			AdvancementsTest.require(player(s), FairTradeAdvancements.JAILBREAK);
			Arena.villager(s, this.prisonerId).discard();
		});
	}

	/** A villager of the village shut in the 1x1 glass cell, two blocks high, anew. */
	private void glassCell(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (Direction side : Direction.Plane.HORIZONTAL) {
				level.setBlockAndUpdate(CELL.relative(side), Blocks.GLASS.defaultBlockState());
				level.setBlockAndUpdate(CELL.relative(side).above(), Blocks.GLASS.defaultBlockState());
			}

			level.setBlockAndUpdate(CELL.above(2), Blocks.GLASS.defaultBlockState());
			this.prisonerId = loose(level, CELL).getUUID();
		});
		context.waitTicks(20);
	}

	/**
	 * Found in the 0.3.0 review: the prisoner the picketers let out dies on its way to the bell. The rally used to hang on
	 * till the evening (waiting for it to arrive) and end as ignored; it ends as the demands stand.
	 */
	private void freedPrisonerDies(ClientGameTestContext context, TestServerContext server) {
		this.glassCell(context, server);
		this.rallyWithIgnored(server);
		this.waitFor(context, server, 20 * 120, s -> Breakout.freeing(s.overworld(), BELL),
			() -> "the picketers didn't let the prisoner out: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
		server.runOnServer(s -> Arena.villager(s, this.prisonerId).kill(s.overworld()));
		this.waitFor(context, server, 20 * 15, s -> this.state(s).rally().isEmpty(),
			() -> "the rally hung on after the prisoner let out died: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
	}

	/**
	 * Found in the 0.3.0 review: a player puts obsidian where the picketers are breaking the glass, during their blows.
	 * They used to break whatever was there; only a soft block is broken.
	 */
	private void swappedBlockIsNotBroken(ClientGameTestContext context, TestServerContext server) {
		this.glassCell(context, server);
		this.rallyWithIgnored(server);
		this.waitFor(context, server, 20 * 120, s -> !Breakout.targets(s.overworld(), BELL).isEmpty(),
			() -> "the picketers picked nothing to break: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
		List<BlockPos> targets = server.computeOnServer(s -> Breakout.targets(s.overworld(), BELL));
		server.runOnServer(s -> targets.forEach(pos -> s.overworld().setBlockAndUpdate(pos, Blocks.OBSIDIAN.defaultBlockState())));
		context.waitTicks(20 * 15);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			for (BlockPos pos : targets) {
				require(level.getBlockState(pos).is(Blocks.OBSIDIAN), "the picketers broke the obsidian put at " + pos);
				level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			}

			Union.stop(level, BELL);
			Arena.villager(s, this.prisonerId).discard();
		});
	}

	/** The bug: a villager in a boat was never let out. The boat breaks and drops as an item. */
	private void boatIsBroken(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Villager villager = loose(level, BOAT);
			villager.setNoAi(false);
			Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
			require(boat != null, "boat not created");
			boat.snapTo(BOAT.getX() + 0.5, BOAT.getY(), BOAT.getZ() + 0.5);
			level.addFreshEntity(boat);
			villager.startRiding(boat, true, true);
			require(villager.isPassenger(), "the villager didn't get in the boat");
			this.prisonerId = villager.getUUID();
		});
		context.waitTicks(20);
		this.rallyWithIgnored(server);
		this.waitFor(context, server, 20 * 120, s -> !Arena.villager(s, this.prisonerId).isPassenger(),
			() -> "the picketers didn't break the boat: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			require(level.getEntitiesOfClass(Boat.class, new AABB(BOAT).inflate(4), Boat::isAlive).isEmpty(), "the boat is still there");
			boolean dropped = !level.getEntitiesOfClass(ItemEntity.class, new AABB(BOAT).inflate(6), item -> item.getItem().is(Items.OAK_BOAT)).isEmpty();
			require(dropped, "the boat didn't drop as an item");
		});
		this.waitFor(context, server, 20 * 60, s -> this.state(s).rally().isEmpty(), () -> "the rally didn't end once the boat was broken");
		server.runOnServer(s -> Arena.villager(s, this.prisonerId).discard());
	}

	/** A rally at the prisoner against the player, who ignored one before: the picketers break out. */
	private void rallyWithIgnored(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			this.grievance(level, player, 1, 0L);
			require(Union.start(level, BELL, player), "no rally started");
			UnionState state = this.state(s);
			require(state.activeRally().flatMap(UnionState.Rally::prisoner).filter(this.prisonerId::equals).isPresent(),
				"the rally doesn't picket the prisoner: " + state.rally());
			// Started anew, the grievance is the one set above: one rally ignored.
			this.grievance(level, player, 1, 0L);
		});
	}

	/**
	 * The golem: a boycotted player in survival, the village's golem a few blocks off. It comes and hits once, about
	 * three hearts; never below four; the day is noted, no second blow.
	 */
	private void golemWarns(ClientGameTestContext context, TestServerContext server) {
		// The previous test's rally has just ended: the village "puts things right" a second later and would wipe the
		// grievance set up below, so the golem's blow would have nothing to be noted on.
		context.waitTicks(60);
		server.runCommand("gamemode survival @a");
		UUID golemId = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Union.stop(level, BELL);
			player.teleportTo(CENTER.getX() + 0.5, CENTER.getY(), CENTER.getZ() - 4.5);
			player.setHealth(player.getMaxHealth());
			this.grievance(level, player, 3, this.state(s).day() + 3L, Set.of(UnionState.Reason.KILLING));
			IronGolem golem = EntityTypes.IRON_GOLEM.create(level, EntitySpawnReason.COMMAND);
			require(golem != null, "golem not created");
			golem.snapTo(CENTER.getX() + 8.5, CENTER.getY(), CENTER.getZ() + 0.5);
			level.addFreshEntity(golem);
			return golem.getUUID();
		});
		this.waitFor(context, server, 20 * 90, s -> player(s).getHealth() < player(s).getMaxHealth(),
			() -> "the golem never hit the boycotted player: " + server.computeOnServer(s -> Union.debug(s.overworld(), BELL).toString()));
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			require(player.getHealth() >= 8.0F, "the golem left the player with less than four hearts: " + player.getHealth());
			UnionState state = this.state(s);
			require(state.grievance(player.getUUID()).golemDay() == state.day(), "the golem's warning wasn't noted for the day");
			AdvancementsTest.require(player, FairTradeAdvancements.GOLEM_LESSON);
			player.setHealth(9.0F);
		});
		// Once a day: no second blow, and none would leave less than four hearts anyway.
		context.waitTicks(20 * 15);
		server.runOnServer(s -> {
			require(player(s).getHealth() >= 9.0F, "the golem hit twice in a day: " + player(s).getHealth());
			if (s.overworld().getEntity(golemId) instanceof IronGolem golem) {
				golem.discard();
			}
		});
		server.runCommand("gamemode creative @a");
		System.out.println("[fairtrade] escalation: cell at face height, glass cell broken, boat broken, golem's warning all happened");
	}

	/** What the village holds against the player, set outright: these rallies ignored, a boycott till that day (0: none). */
	private void grievance(ServerLevel level, ServerPlayer player, int ignored, long boycottUntil) {
		this.grievance(level, player, ignored, boycottUntil, Set.of(UnionState.Reason.PRISONERS));
	}

	/** The same, held against the player for these reasons (a killing can't be put right: the boycott lasts). */
	private void grievance(ServerLevel level, ServerPlayer player, int ignored, long boycottUntil, Set<UnionState.Reason> reasons) {
		UnionState state = Union.at(level, BELL);
		require(state != null && level.getBlockEntity(BELL) instanceof BellBlockEntity, "no bell");
		UnionState changed = state.withGrievance(player.getUUID(), new UnionState.Grievance(player.getScoreboardName(), 20,
			reasons, state.day(), ignored, boycottUntil));
		Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), changed);
	}

	private UnionState state(MinecraftServer server) {
		UnionState state = Union.at(server.overworld(), BELL);
		require(state != null, "no bell");
		return state;
	}

	private void waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks, Predicate<MinecraftServer> condition,
		Supplier<String> failure) {
		for (int waited = 0; waited <= maxTicks; waited += 10) {
			if (server.computeOnServer(condition::test)) {
				return;
			}

			context.waitTicks(10);
		}

		throw new AssertionError(failure.get());
	}
}
