package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.GameEvents;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.client.union.PetitionScreen;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.CouncilPayload;
import com.vvvlg.fairtrade.network.PetitionAnswerPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.union.Petitions;
import com.vvvlg.fairtrade.union.RallyBehavior;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionJournal;
import com.vvvlg.fairtrade.union.UnionMath;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The union in a small village: a bell, a librarian and an armorer free, a weaponsmith locked in a glass cell.
 * Trading with the prisoner adds up to a rally the next day; the free villagers picket the cell with placards up and
 * nobody trades; letting the prisoner out ends it and the villagers like the player better. A killing can only be
 * paid off at the bell; rallies ignored three times end in a boycott of that player only; a schedule that works a
 * villager into sick leave is held against its author. A child runs round the rallies with a flag; children locked up
 * are held against the player nearest to them.
 */
public class RallyTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 1400);
	private static final BlockPos BELL = CENTER;
	private static final BlockPos LECTERN = CENTER.offset(-6, 0, -2);
	private static final BlockPos BLAST_FURNACE = CENTER.offset(6, 0, -2);
	private static final BlockPos CELL = CENTER.offset(0, 0, 7);
	private static final BlockPos GRINDSTONE = CELL.east();
	private static final BlockPos FLETCHING_TABLE = CENTER.offset(-6, 0, 6);
	/** Cells for children: one born in it, one put in it. */
	private static final BlockPos NURSERY = CENTER.offset(7, 0, -6);
	private static final BlockPos CHILD_CELL = CENTER.offset(10, 0, -6);

	private UUID librarianId;
	private UUID armorerId;
	private UUID prisonerId;
	private UUID childId;

	@Override
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		int prisonerPoints = config.prisonerPoints;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			this.build(context, server);

			if (Arena.runs("grievancesAddUp")) {
				this.grievancesAddUp(context, server);
			}
			config.prisonerPoints = 10;
			if (Arena.runs("rallyAtTheCell")) {
				this.rallyAtTheCell(context, server);
			}
			config.prisonerPoints = prisonerPoints;
			if (Arena.runs("killingIsPaidOff")) {
				this.killingIsPaidOff(context, server);
			}
			if (Arena.runs("ignoredRalliesEndInABoycott")) {
				this.ignoredRalliesEndInABoycott(context, server);
			}
			this.overworkIsHeldAgainstTheAuthor(server);
			if (Arena.runs("petitions")) {
				this.petitions(context, server);
			}
			if (Arena.runs("reviewFindings")) {
				this.reviewFindings(context, server);
			}
			if (Arena.runs("homesWrecked")) {
				this.homesWrecked(context, server);
			}
			if (Arena.runs("childrenLockedUp")) {
				this.childrenLockedUp(context, server);
			}
			if (Arena.runs("stoppedClock")) {
				this.stoppedClock(context, server);
			}
			if (Arena.runs("demoShowsEverything")) {
				this.demoShowsEverything(context, server);
			}
		} finally {
			config.prisonerPoints = prisonerPoints;
		}
	}

	private void build(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, CENTER, 12, true);
			level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
			level.setBlockAndUpdate(BLAST_FURNACE, Blocks.BLAST_FURNACE.defaultBlockState());
			level.setBlockAndUpdate(GRINDSTONE, Blocks.GRINDSTONE.defaultBlockState());
			setCell(level, true);
		});
		server.runCommand("tp @a 0 200 1395");
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			this.librarianId = this.villager(level, LECTERN.east(), VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, false);
			this.armorerId = this.villager(level, BLAST_FURNACE.west(), VillagerProfession.ARMORER, BLAST_FURNACE, PoiTypes.ARMORER, false);
			this.prisonerId = this.villager(level, CELL, VillagerProfession.WEAPONSMITH, GRINDSTONE, PoiTypes.WEAPONSMITH, true);
			this.childId = child(level, CENTER.offset(3, 0, 3));
		});
		context.waitTicks(20);
	}

	private UUID villager(ServerLevel level, BlockPos at, ResourceKey<VillagerProfession> profession, BlockPos jobSite,
		ResourceKey<PoiType> poi, boolean noAi) {
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, profession, jobSite, poi, noAi);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager.getUUID();
	}

	/** A child of the village, just born. */
	private static UUID child(ServerLevel level, BlockPos at) {
		Villager child = EntityTypes.VILLAGER.create(level, EntitySpawnReason.BREEDING);
		require(child != null, "child not created");
		child.setAge(AgeableMob.BABY_START_AGE);
		child.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
		level.addFreshEntity(child);
		child.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return child.getUUID();
	}

	/** A 1x1 glass cell round the spot, or none. */
	private static void cage(ServerLevel level, BlockPos at, boolean locked) {
		var state = locked ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState();
		for (Direction side : Direction.Plane.HORIZONTAL) {
			level.setBlockAndUpdate(at.relative(side), state);
			level.setBlockAndUpdate(at.relative(side).above(), state);
		}

		level.setBlockAndUpdate(at.above(2), state);
	}

	/**
	 * Children: one born in a cell it can't get out of counts a little, once; one that was free and is put in a cell
	 * counts twice a prisoner's, and the rally then demands the children out.
	 */
	private void childrenLockedUp(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		UUID[] newborn = new UUID[1];
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Union.forgive(level, BELL, player(s).getUUID());
			player(s).teleportTo(CENTER.getX() + 0.5, CENTER.getY(), CENTER.getZ() - 3.0);
			cage(level, NURSERY, true);
			newborn[0] = child(level, NURSERY);
			// Since 0.4.2 only the player who shut it in is to blame: as if they put the last block of the cell down.
			Union.placedBlock(level, NURSERY, player(s));
		});
		this.waitFor(context, server, 600, s -> this.state(s).grievance(player(s).getUUID()).reasons().contains(UnionState.Reason.CHILDREN),
			"a child born in a cell wasn't held against the player");
		require(this.points(server) == config.birthPoints, "a child born in a cell didn't count birth_points: " + this.points(server));
		// It never was free: kept there, it counts no more.
		context.waitTicks(220);
		require(this.points(server) == config.birthPoints, "a child born in a cell counted again: " + this.points(server));

		// The child that ran round the rallies, put in a cell.
		server.runOnServer(s -> {
			Villager child = Arena.villager(s, this.childId);
			require(child.isBaby(), "the child grew up during the test");
			child.teleportTo(CHILD_CELL.getX() + 0.5, CHILD_CELL.getY(), CHILD_CELL.getZ() + 0.5);
			cage(s.overworld(), CHILD_CELL, true);
			Union.placedBlock(s.overworld(), CHILD_CELL, player(s));
		});
		int expected = config.birthPoints + config.childPoints;
		this.waitFor(context, server, 300, s -> this.state(s).grievance(player(s).getUUID()).points() >= expected,
			"a child locked up wasn't held against the player");
		require(this.points(server) == expected, "a child locked up didn't count child_points: " + this.points(server));

		// Rallying for the children, the village pickets a child's cell; letting them out ends it.
		server.runCommand(String.format(Locale.ROOT, "fairtrade rally %d %d %d start @p", BELL.getX(), BELL.getY(), BELL.getZ()));
		this.waitFor(context, server, 60, s -> this.state(s).activeRally().isPresent(), "the rally for the children didn't start");
		server.runOnServer(s -> {
			UnionState.Rally rally = this.state(s).activeRally().orElseThrow();
			require(rally.demands().contains(UnionState.Reason.CHILDREN), "the rally doesn't demand the children out: " + rally.demands());
			require(rally.prisoner().filter(id -> id.equals(this.childId) || id.equals(newborn[0])).isPresent(),
				"the rally doesn't picket a child: " + rally.prisoner());
			cage(s.overworld(), NURSERY, false);
			cage(s.overworld(), CHILD_CELL, false);
		});
		this.waitFor(context, server, 200, s -> this.state(s).rally().isEmpty(), "letting the children out didn't end the rally");
	}

	/** /fairtrade rally demo: a rally at once, every placard picture up, children running round with flags. */
	private void demoShowsEverything(ClientGameTestContext context, TestServerContext server) {
		BlockPos stand = new BlockPos(0, 200, 1500);
		server.runOnServer(s -> {
			// Something to stand on till the demo puts its floor in.
			s.overworld().setBlockAndUpdate(stand.below(), Blocks.STONE.defaultBlockState());
			player(s).teleportTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
		});
		context.waitTicks(5);
		server.runCommand("execute as @p at @p run fairtrade rally demo force");
		BlockPos bell = stand.north(6);
		this.waitFor(context, server, 400, s -> {
			AABB area = new AABB(bell).inflate(12.0);
			List<Villager> villagers = s.overworld().getEntitiesOfClass(Villager.class, area, Villager::isAlive);
			Set<String> pictures = new HashSet<>();
			int flags = 0;
			for (Villager villager : villagers) {
				ItemStack held = villager.getMainHandItem();
				CustomModelData data = held.get(DataComponents.CUSTOM_MODEL_DATA);
				if (RallyBehavior.isPlacard(held) && data != null && !data.strings().isEmpty()) {
					if (villager.isBaby()) {
						flags++;
					} else {
						pictures.add(data.strings().getFirst());
					}
				}
			}

			return pictures.size() == 7 && flags == 3;
		}, "the demo doesn't show every placard picture and three flags");
		server.runOnServer(s -> {
			UnionState state = Union.at(s.overworld(), bell);
			long demandable = java.util.Arrays.stream(UnionState.Reason.values()).filter(UnionState.Reason::rallies).count();
			require(state != null && state.activeRally().map(r -> r.demands().size()).orElse(0) == demandable,
				"the demo rally doesn't demand everything");
			ServerPlayer player = player(s);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(bell.north(2)));
		});
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		context.waitTicks(160);
		context.takeScreenshot("fairtrade_rally_demo");
		server.runOnServer(s -> Union.stop(s.overworld(), bell));
	}

	/**
	 * Every placard picture, each up in a still villager's hands in a row, for a screenshot: they rally too (the rally
	 * going on keeps their placards in hand), but without a brain they stay put. The face is the test player's.
	 */
	private void placardsInARow(ClientGameTestContext context, TestServerContext server) {
		List<String> pictures = new ArrayList<>(List.of("prisoners", "overwork", "killing", "children"));
		pictures.addAll(UnionMath.SLOGANS);
		pictures.add(UnionMath.CULPRIT_PICTURE);
		// Last, a child with its flag.
		pictures.add(RallyBehavior.FLAG_PICTURE);
		List<UUID> row = new ArrayList<>();
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			UnionState.Rally rally = this.state(s).activeRally().orElseThrow();
			for (int i = 0; i < pictures.size(); i++) {
				Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				require(villager != null, "villager not created");
				villager.snapTo(CENTER.getX() - 6.0 + i * 1.8, CENTER.getY(), CENTER.getZ() - 8.5, 0.0F, 0.0F);
				if (i == pictures.size() - 1) {
					villager.setAge(AgeableMob.BABY_START_AGE);
				}

				villager.setYHeadRot(0.0F);
				villager.setYBodyRot(0.0F);
				villager.setNoAi(true);
				level.addFreshEntity(villager);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				ItemStack placard = RallyBehavior.placard(villager, level, rally);
				placard.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(pictures.get(i)), List.of()));
				placard.set(DataComponents.PROFILE, ResolvableProfile.createResolved(player(s).getGameProfile()));
				villager.setItemSlot(EquipmentSlot.MAINHAND, placard);
				row.add(villager.getUUID());
			}

			ServerPlayer player = player(s);
			player.teleportTo(CENTER.getX() + 0.3, CENTER.getY(), CENTER.getZ() - 1.5);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, new Vec3(CENTER.getX() + 0.3, CENTER.getY() + 1.6, CENTER.getZ() - 8.5));
		});
		// The rally's messages would cover the row.
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		context.waitTicks(40);
		context.takeScreenshot("fairtrade_rally_placards");
		// Side on, to see that the arms and the stick pass the nose.
		server.runOnServer(s -> {
			for (UUID id : row) {
				Villager villager = Arena.villager(s, id);
				villager.setYRot(90.0F);
				villager.setYBodyRot(90.0F);
				villager.setYHeadRot(90.0F);
			}
		});
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_rally_placards_side");
		server.runOnServer(s -> {
			for (UUID id : row) {
				Arena.villager(s, id).discard();
			}
		});
	}

	/** A 1x1 glass cell round the prisoner, the grindstone its fourth wall; or none. */
	private static void setCell(ServerLevel level, boolean locked) {
		var state = locked ? Blocks.GLASS.defaultBlockState() : Blocks.AIR.defaultBlockState();
		for (int y = 0; y <= 1; y++) {
			level.setBlockAndUpdate(CELL.west().above(y), state);
			level.setBlockAndUpdate(CELL.north().above(y), state);
			level.setBlockAndUpdate(CELL.south().above(y), state);
		}

		level.setBlockAndUpdate(GRINDSTONE.above(), state);
		level.setBlockAndUpdate(CELL.above(2), state);
	}

	/** Trading with the prisoner counts once a day; the points fade a little each day. */
	private void grievancesAddUp(ClientGameTestContext context, TestServerContext server) {
		this.tradeWithPrisoner(context, server);
		require(this.points(server) == 3, "trading with a prisoner didn't count 3 points: " + this.points(server));
		this.tradeWithPrisoner(context, server);
		require(this.points(server) == 3, "the same prisoner counted twice in a day: " + this.points(server));

		server.runCommand("time add 24000");
		context.waitTicks(2);
		this.tradeWithPrisoner(context, server);
		require(this.points(server) == 5, "a day later: 3, less 1 forgiven, plus 3; got " + this.points(server));
		require(server.computeOnServer(s -> this.state(s).rally().isEmpty()), "a rally planned below the threshold");
	}

	private void rallyAtTheCell(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("time add 24000");
		context.waitTicks(2);
		this.tradeWithPrisoner(context, server);
		// The villagers bring the union up to date once a second: the rally is planned for tomorrow.
		this.waitFor(context, server, 60, s -> this.state(s).rally().isPresent(), "no rally planned at 14 points");
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			UnionState.Rally rally = state.rally().orElseThrow();
			require(!rally.active() && rally.day() == state.day() + 1, "the rally isn't planned for tomorrow: " + rally);
			require(rally.culprit().equals(player(s).getUUID()), "the rally is against someone else");
			require(rally.demands().contains(UnionState.Reason.PRISONERS), "the rally doesn't demand the prisoners' freedom");
			require(text(Union.villagerLine(this.librarian(s), s.overworld())).contains("grumbling"), "the report doesn't say the village grumbles");
		});
		// A villager near the player hands over the petition; left unanswered, the rally comes all the same.
		this.waitFor(context, server, 60, s -> this.state(s).rally().flatMap(UnionState.Rally::petition).isPresent() && petitionSlot(player(s)) >= 0,
			"no villager handed the petition over");

		// A villager that couldn't get somewhere before the rally (its shop, a bed) still walks to the picket.
		server.runOnServer(s -> this.librarian(s).getBrain().setMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE, s.overworld().getGameTime() - 1000L));
		server.runCommand("time add 24000");
		this.waitFor(context, server, 60, s -> this.state(s).activeRally().isPresent(), "the rally didn't start the next working day");
		server.runOnServer(s -> {
			UnionState.Rally rally = this.state(s).activeRally().orElseThrow();
			require(rally.prisoner().equals(Optional.of(this.prisonerId)), "the rally doesn't picket the prisoner: " + rally.prisoner());
		});

		// The free villagers walk to the cell and stand round it, placards up.
		try {
			this.waitFor(context, server, 600, s -> this.picketing(s, this.librarian(s)) && this.picketing(s, this.armorer(s)),
				"the villagers didn't picket the cell");
		} catch (AssertionError e) {
			// Where each got to, and why it may have stopped there.
			throw new AssertionError(e.getMessage() + ": " + server.computeOnServer(s -> "librarian " + this.whereabouts(this.librarian(s)) + "; armorer "
				+ this.whereabouts(this.armorer(s))));
		}
		// The child runs round them with a little flag.
		this.waitFor(context, server, 600, s -> {
			Union.Rallying rallying = Union.rallying(this.child(s));
			return rallying != null && rallying.child() && RallyBehavior.isPlacard(this.child(s).getMainHandItem());
		}, "the child doesn't run round the rally with a flag");
		// How far it gets from where it was, over ten seconds: grown-ups in the way may hold it up for a while.
		Vec3[] seen = new Vec3[1];
		double[] farthest = new double[1];
		server.runOnServer(s -> seen[0] = this.child(s).position());
		for (int i = 0; i < 20; i++) {
			context.waitTicks(10);
			server.runOnServer(s -> farthest[0] = Math.max(farthest[0], this.child(s).position().distanceTo(seen[0])));
		}

		server.runOnServer(s -> {
			Villager child = this.child(s);
			require(farthest[0] > 2.0, "the child stands still at the rally: at " + child.position() + ", walking to "
				+ child.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(t -> t.getTarget().currentBlockPosition()) + ", path "
				+ child.getBrain().getMemory(MemoryModuleType.PATH).map(p -> p.getTarget() + " done " + p.isDone()) + ", doing "
				+ child.getBrain().getActiveActivities() + ", running " + child.getBrain().getRunningBehaviors() + ", on ground "
				+ child.onGround() + ", can't reach since " + child.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE)
				+ ", a path there " + child.getBrain().getMemory(MemoryModuleType.WALK_TARGET)
					.map(t -> child.getNavigation().createPath(t.getTarget().currentBlockPosition(), 0)));
			require(child.position().distanceTo(Vec3.atBottomCenterOf(CELL)) < 9.0, "the child runs off from the rally: " + child.position());
			ServerPlayer player = player(s);
			player.teleportTo(child.getX() + 2.5, child.getY(), child.getZ() + 1.0);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, child.position().add(0.0, 0.8, 0.0));
		});
		context.runOnClient(mc -> mc.gui.hud.getChat().clearMessages(false));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_rally_child");

		server.runOnServer(s -> {
			require(Union.rallying(this.prisoner(s)) == null, "the prisoner rallies too");
			ServerPlayer player = player(s);
			player.teleportTo(CELL.getX() + 0.5, CELL.getY(), CELL.getZ() - 6.5);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(CELL));
		});
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_rally_picket");
		// From the other side too: the ring faces the cell, so each side shows some villagers from the front.
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.teleportTo(CELL.getX() + 0.5, CELL.getY(), CELL.getZ() + 4.5);
			player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(CELL));
		});
		context.waitTicks(20);
		context.takeScreenshot("fairtrade_rally_picket_back");
		this.placardsInARow(context, server);

		// On strike: nobody trades.
		server.runOnServer(s -> {
			Villager librarian = this.librarian(s);
			ServerPlayer player = player(s);
			player.teleportTo(librarian.getX() + 1.0, librarian.getY(), librarian.getZ());
			librarian.mobInteract(player, InteractionHand.MAIN_HAND);
			require(!(player.containerMenu instanceof MerchantMenu), "a rallying villager traded");
			require(text(Union.villagerLine(librarian, s.overworld())).contains("strike"), "the report doesn't say the villager is on strike");
			require(InspectService.inspectEntity(librarian).lines().stream().anyMatch(line -> line.getString().contains("strike")),
				"inspect doesn't show the strike");
		});

		// Let the prisoner out: the demands are met, the rally ends and the villagers think better of the player.
		server.runOnServer(s -> setCell(s.overworld(), false));
		this.waitFor(context, server, 200, s -> this.state(s).rally().isEmpty(), "letting the prisoner out didn't end the rally");
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			UUID player = player(s).getUUID();
			require(state.grievance(player).points() == 0, "the grievance wasn't forgiven: " + state.grievance(player));
			require(this.librarian(s).getGossips().getReputation(player, type -> type == GossipType.MINOR_POSITIVE) > 0,
				"the villagers don't think better of the player");
			AdvancementsTest.require(player(s), FairTradeAdvancements.FIRST_RALLY, FairTradeAdvancements.DEMANDS_MET);
		});
		this.waitFor(context, server, 100, s -> !RallyBehavior.isPlacard(this.librarian(s).getMainHandItem()), "the placard stayed in hand");
		this.tradeWith(context, server, this.librarianId, true);
	}

	/** A killing can't be put right: the rally ends when somebody pays the union off at the bell. */
	private void killingIsPaidOff(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(FLETCHING_TABLE, Blocks.FLETCHING_TABLE.defaultBlockState());
			UUID victim = this.villager(level, FLETCHING_TABLE.east(), VillagerProfession.FLETCHER, FLETCHING_TABLE, PoiTypes.FLETCHER, true);
			ServerPlayer player = player(s);
			Villager fletcher = Arena.villager(s, victim);
			fletcher.hurtServer(level, level.damageSources().playerAttack(player), 1000.0F);
			require(fletcher.isDeadOrDying(), "the fletcher didn't die");
		});
		context.waitTicks(2);
		server.runOnServer(s -> {
			UnionState.Grievance g = this.state(s).grievance(player(s).getUUID());
			require(g.points() == ConfigManager.get().rallies.killingPoints && g.reasons().contains(UnionState.Reason.KILLING),
				"the killing wasn't held against the player: " + g);
		});

		server.runCommand(String.format(Locale.ROOT, "fairtrade rally %d %d %d start @p", BELL.getX(), BELL.getY(), BELL.getZ()));
		context.waitTicks(40);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			require(this.state(s).activeRally().isPresent(), "the command didn't start a rally");
			// Not enough emeralds: the bell doesn't take them.
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 5));
			require(this.useBell(player, level) == InteractionResult.FAIL, "five emeralds paid the union off");
			// The price grows with the grievance (0.4.2): the base and one more for every payoff_per_points points.
			UnionState before = this.state(s);
			int price = UnionMath.payoff(before, before.activeRally().orElseThrow(), before.day(), ConfigManager.get().rallies);
			require(price > ConfigManager.get().rallies.payoff, "the payoff doesn't grow with the grievance: " + price);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 64));
			require(this.useBell(player, level).consumesAction(), "the bell didn't take the payoff");
			require(player.getMainHandItem().getCount() == 64 - price, "the payoff wasn't taken");
			UnionState state = this.state(s);
			require(state.rally().isEmpty(), "paying the union off didn't end the rally");
			require(state.grievance(player.getUUID()).points() == ConfigManager.get().rallies.killingPoints / 2, "half wasn't forgiven");
			AdvancementsTest.require(player, FairTradeAdvancements.PAID_OFF);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
	}

	/** Three rallies that end with the working day make a boycott: of that player only. */
	private void ignoredRalliesEndInABoycott(ClientGameTestContext context, TestServerContext server) {
		// Something held against the player all three days (0.4.2: with nothing held, ignored rallies are forgotten): a
		// killing, which can't be put right.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			UnionState state = this.state(s);
			Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), UnionMath.offend(state, player(s).getUUID(), "Player0",
				UnionState.Reason.KILLING, UnionState.Cause.KILLING, 30, state.day()));
		});
		for (int rally = 1; rally <= 3; rally++) {
			server.runCommand(String.format(Locale.ROOT, "fairtrade rally %d %d %d start @p", BELL.getX(), BELL.getY(), BELL.getZ()));
			context.waitTicks(25);
			// The working day ends with nothing done (9:00 to 16:00), then the next morning.
			server.runCommand("time add 7000");
			this.waitFor(context, server, 60, s -> this.state(s).rally().isEmpty(), "the rally didn't end with the working day");
			int ignored = rally;
			server.runOnServer(s -> require(this.state(s).grievance(player(s).getUUID()).ignored() == ignored,
				"rallies ignored: " + this.state(s).grievance(player(s).getUUID()).ignored() + ", expected " + ignored));
			if (rally == 1) {
				// The report says why no rally comes now: the break, and the count towards a boycott.
				server.runOnServer(s -> {
					String report = Union.report(s.overworld(), BELL).stream().map(Component::getString).reduce("", String::concat);
					require(report.contains("break") && report.contains("ignored: 1 of 3"), "the report doesn't explain the break: " + report);
				});
			}
			server.runCommand("time add 17000");
			context.waitTicks(2);
		}

		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			UnionState state = this.state(s);
			require(state.grievance(player(s).getUUID()).boycotted(state.day()), "no boycott after three ignored rallies");
			require(Union.refuses(this.librarian(s), level, player(s)), "a boycotted player could trade");
			require(!Union.refuses(this.librarian(s), level, FakePlayer.get(level)), "the boycott hit another player too");
			AdvancementsTest.require(player(s), FairTradeAdvancements.BOYCOTT);
		});

		// Without coordinates: the bell nearest the player.
		server.runCommand("execute at @p run fairtrade rally forgive @p");
		server.runOnServer(s -> require(!Union.refuses(this.librarian(s), s.overworld(), player(s)), "forgiving didn't end the boycott"));
	}

	/** A villager worked into sick leave under the village's laws: held against the bell's owner. */
	private void overworkIsHeldAgainstTheAuthor(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Laws.setVillageLaws(level, BELL, new VillageLaws(new WorkSchedule(6, 6, 22, 23), Optional.of(player.getUUID()), player.getScoreboardName()));
			Laws.collapse(this.armorer(s), level, ConfigManager.get().laws);
			UnionState.Grievance g = this.state(s).grievance(player.getUUID());
			require(g.reasons().contains(UnionState.Reason.OVERWORK), "overwork wasn't held against the bell's owner: " + g);
			require(!Union.demandsMet(level, BELL, Set.of(UnionState.Reason.OVERWORK), g, Optional.empty()), "a 16-hour day met the demand for rest");
			Laws.setVillageLaws(level, BELL, new VillageLaws(WorkSchedule.VANILLA, Optional.of(player.getUUID()), player.getScoreboardName()));
			require(Union.demandsMet(level, BELL, Set.of(UnionState.Reason.OVERWORK), g, Optional.empty()), "vanilla's 7-hour day didn't meet the demand");
		});
		System.out.println("[fairtrade] rally: picket, strike, demands met, payoff, boycott and overwork all happened");
	}

	/**
	 * The petition: handed over (by the command here), signed with the mouse on its sheet and kept by letting the
	 * prisoner out; signed and broken by trading with a prisoner again, which brings an angrier rally at once; refused
	 * on its sheet (Refuse, Yes).
	 */
	private void petitions(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		String command = String.format(Locale.ROOT, "fairtrade rally %d %d %d petition @p", BELL.getX(), BELL.getY(), BELL.getZ());
		this.lockUpPrisoner(context, server);
		server.runCommand(command);
		context.waitTicks(2);
		server.runOnServer(s -> {
			UnionState.Rally rally = this.state(s).rally().orElseThrow(() -> new AssertionError("the command planned no rally"));
			require(!rally.active() && rally.petition().filter(p -> p.status() == UnionState.Petition.Status.HANDED).isPresent(),
				"no petition handed over: " + rally);
			require(petitionSlot(player(s)) >= 0, "the petition isn't in the inventory");
		});

		// Right-click: the sheet. Sign on its line with the mouse.
		this.readPetition(context, server);
		context.runOnClient(mc -> {
			PetitionScreen screen = (PetitionScreen) mc.gui.screen();
			int x = screen.canvasX();
			int y = screen.canvasY();
			int[][] pen = {{8, 22}, {16, 6}, {22, 26}, {30, 8}, {38, 24}, {46, 10}, {60, 20}, {76, 14}, {96, 18}, {120, 12}};
			screen.mouseClicked(click(x + pen[0][0], y + pen[0][1]), false);
			for (int i = 1; i < pen.length; i++) {
				screen.mouseDragged(click(x + pen[i][0], y + pen[i][1]), 0.0, 0.0);
			}

			screen.mouseReleased(click(x + 120, y + 12));
			screen.mouseClicked(click(x + 30, y + 28), false);
			screen.mouseDragged(click(x + 90, y + 30), 0.0, 0.0);
			screen.mouseReleased(click(x + 90, y + 30));
		});
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_petition");
		this.press(context, "fairtrade.petition.sign");
		this.waitFor(context, server, 40, s -> this.state(s).rally().filter(UnionState.Rally::signed).isPresent(), "signing the sheet didn't sign the petition");
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			UnionState.Rally rally = state.rally().orElseThrow();
			long deadline = state.day() + config.petitionDays;
			require(rally.day() == deadline && rally.petition().orElseThrow().deadline() == deadline, "the rally isn't put off till the deadline: " + rally);
			ItemStack sheet = player(s).getInventory().getItem(petitionSlot(player(s)));
			require(Petitions.status(sheet) == UnionState.Petition.Status.SIGNED && Petitions.isSigned(sheet), "the sheet doesn't keep the signature");
		});
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the sheet stayed open after signing");
		// Read again: signed, the signature on it.
		this.readPetition(context, server);
		context.takeScreenshot("fairtrade_petition_signed");
		context.runOnClient(mc -> mc.gui.setScreen(null));

		// The promise kept: the prisoner let out, all is forgiven and no rally comes.
		server.runOnServer(s -> setCell(s.overworld(), false));
		this.waitFor(context, server, 200, s -> this.state(s).rally().isEmpty(), "keeping the promise didn't call the rally off");
		require(this.points(server) == 0, "keeping the promise didn't forgive everything: " + this.points(server));
		server.runOnServer(s -> AdvancementsTest.require(player(s), FairTradeAdvancements.KEPT_WORD));
		server.runOnServer(s -> removePetitions(player(s)));

		// Signed, then the prisoner traded with again: the promise broken, the rally comes now and costs twice.
		this.lockUpPrisoner(context, server);
		server.runCommand(command);
		context.waitTicks(2);
		server.runOnServer(s -> {
			UUID id = this.state(s).rally().orElseThrow().petition().orElseThrow().id();
			Petitions.answer(player(s), new PetitionAnswerPayload(id, true, List.of(PetitionAnswerPayload.point(1, 1, true),
				PetitionAnswerPayload.point(20, 10, false))));
			require(this.state(s).rally().orElseThrow().signed(), "the petition wasn't signed");
			// The working day, for the rally to start.
			long time = s.overworld().getOverworldClockTime() % 24000L;
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time add " + Math.floorMod(5000L - time, 24000L));
		});
		this.tradeWithPrisoner(context, server);
		this.waitFor(context, server, 60, s -> this.state(s).activeRally().filter(UnionState.Rally::promiseBroken).isPresent(),
			"a broken promise didn't bring the rally on at once");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			AdvancementsTest.require(player, FairTradeAdvancements.BROKEN_PROMISE);
			player.teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() - 2.0);
			// The price as it stands (0.4.2: it grows with the grievance), twice over for the broken promise.
			UnionState before = this.state(s);
			UnionState.Rally broken = before.activeRally().orElseThrow();
			int price = UnionMath.payoff(before, broken, before.day(), config);
			int once = UnionMath.payoff(before, new UnionState.Rally(broken.culprit(), broken.culpritName(), broken.demands(), broken.day(), true,
				broken.prisoner(), Optional.empty()), before.day(), config);
			require(price == once * 2, "a broken promise doesn't double the payoff: " + price + " vs " + once);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, once + 4));
			require(this.useBell(player, level) == InteractionResult.FAIL, "the usual payoff ended a rally after a broken promise");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, Math.min(64, price + 4)));
			require(this.useBell(player, level).consumesAction() && player.getMainHandItem().getCount() == Math.min(64, price + 4) - price,
				"the bell didn't take twice the payoff");
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			setCell(level, false);
			removePetitions(player);
			Union.forgive(level, BELL, player.getUUID());
		});

		// Refused on the sheet: Refuse, then Yes. The rally stays planned for tomorrow.
		server.runCommand(command);
		context.waitTicks(2);
		this.readPetition(context, server);
		this.press(context, "fairtrade.petition.refuse");
		context.waitTicks(1);
		this.press(context, "fairtrade.petition.yes");
		this.waitFor(context, server, 40, s -> this.state(s).rally().flatMap(UnionState.Rally::petition)
			.filter(p -> p.status() == UnionState.Petition.Status.REFUSED).isPresent(), "refusing on the sheet didn't refuse the petition");
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			require(state.rally().orElseThrow().day() == state.day() + 1, "a refusal moved the rally");
			require(Petitions.status(player(s).getInventory().getItem(petitionSlot(player(s)))) == UnionState.Petition.Status.REFUSED,
				"the sheet doesn't say it was refused");
		});
		this.readPetition(context, server);
		context.takeScreenshot("fairtrade_petition_refused");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runOnServer(s -> {
			Union.stop(s.overworld(), BELL);
			Union.forgive(s.overworld(), BELL, player(s).getUUID());
			removePetitions(player(s));
		});
	}

	/**
	 * Found in the 0.3.0 review. A rally is about the culprit's own prisoners: one another player kept locked up doesn't
	 * keep it going (it used to, and the culprit drifted into a boycott for it). A killing during a rally isn't put right
	 * by letting the prisoner out (it used to be forgiven with everything else). A packet from the client naming a bell
	 * far away doesn't make the server load the world there.
	 */
	private void reviewFindings(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			long time = level.getOverworldClockTime() % 24000L;
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time add " + Math.floorMod(5000L - time, 24000L));
		});
		context.waitTicks(2);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			UUID other = FakePlayer.get(level).getUUID();
			Union.stop(level, BELL);
			Union.forgive(level, BELL, player.getUUID());
			setCell(level, true);
			UnionState state = this.state(s);
			// The other player traded with the weaponsmith in its cell; the player with the armorer, free now.
			state = UnionMath.offend(state, other, "Other", UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 12, state.day(), 0, "", this.prisonerId);
			state = UnionMath.offend(state, player.getUUID(), player.getScoreboardName(), UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 12,
				state.day(), 0, "", this.armorerId);
			Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), state);
			require(Union.start(level, BELL, player), "no rally started");
			require(this.state(s).activeRally().flatMap(UnionState.Rally::prisoner).isEmpty(), "the rally pickets somebody else's prisoner");
		});
		this.waitFor(context, server, 200, s -> this.state(s).rally().isEmpty(), "somebody else's prisoner kept the player's rally going");
		server.runOnServer(s -> {
			UnionState state = this.state(s);
			require(state.grievance(player(s).getUUID()).points() == 0, "the player's own demands met didn't forgive them");
			require(state.grievance(FakePlayer.get(s.overworld()).getUUID()).points() > 0, "the other player was forgiven too");
		});

		// A rally for the weaponsmith; the player kills a villager during it, then lets the weaponsmith out.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Union.stop(level, BELL);
			Union.forgive(level, BELL, FakePlayer.get(level).getUUID());
			Union.forgive(level, BELL, player.getUUID());
			UnionState state = this.state(s);
			state = UnionMath.offend(state, player.getUUID(), player.getScoreboardName(), UnionState.Reason.PRISONERS, UnionState.Cause.CELLS, 12,
				state.day(), 0, "", this.prisonerId);
			Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), state);
			require(Union.start(level, BELL, player), "no rally started");
			Villager victim = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(victim != null, "villager not created");
			victim.snapTo(CENTER.getX() - 2.5, CENTER.getY(), CENTER.getZ() + 3.5);
			victim.setNoAi(true);
			level.addFreshEntity(victim);
			victim.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
			victim.hurtServer(level, level.damageSources().playerAttack(player), 1000.0F);
			require(victim.isDeadOrDying(), "the villager didn't die");
			setCell(level, false);
		});
		context.waitTicks(20 * 10);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			UnionState state = this.state(s);
			require(state.activeRally().isPresent() && state.grievance(player(s).getUUID()).reasons().contains(UnionState.Reason.KILLING),
				"letting the prisoner out forgave a killing done during the rally: " + state.rally() + ", " + state.grievance(player(s).getUUID()));
			Union.stop(level, BELL);
			Union.forgive(level, BELL, player(s).getUUID());
		});

		// The laws' packets with a bell far off, where nothing is loaded.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos far = new BlockPos(3_000_000, 64, -3_000_000);
			require(!level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "the far chunk is there already");
			LawActions.save(player(s), new SaveLawsPayload(far, -1, WorkSchedule.VANILLA, false, true));
			LawActions.council(player(s), new CouncilPayload(far, 0, "Alex"));
			require(!level.hasChunk(far.getX() >> 4, far.getZ() >> 4), "a packet from the client loaded the world far away");
		});
	}

	/**
	 * A home wrecked: the player breaks the bed a villager of the village sleeps in. Held against them (two points, its
	 * own cause, a line in the journal), once a day for that villager; a rally for it ends once the villager has a bed
	 * again, and not before.
	 */
	/**
	 * 0.4.2: the day's clock stands still here (advance_time off), so a rally never saw its evening and went on for ever.
	 * It ends after rally_max_minutes all the same, as ignored.
	 */
	private void stoppedClock(ClientGameTestContext context, TestServerContext server) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		int minutes = config.rallyMaxMinutes;
		config.rallyMaxMinutes = 1;
		try {
			// A killing: nothing the player could put right ends the rally before its time.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Union.forgive(level, BELL, player(s).getUUID());
				UnionState state = this.state(s);
				Union.STATE.set((BellBlockEntity) level.getBlockEntity(BELL), UnionMath.offend(state, player(s).getUUID(), "Player0",
					UnionState.Reason.KILLING, UnionState.Cause.KILLING, 5, state.day()));
			});
			server.runCommand(String.format(Locale.ROOT, "fairtrade rally %d %d %d start @p", BELL.getX(), BELL.getY(), BELL.getZ()));
			this.waitFor(context, server, 60, s -> this.state(s).activeRally().isPresent(), "the rally didn't start");
			this.waitFor(context, server, 20 * 75, s -> this.state(s).rally().isEmpty(), "the rally went on past rally_max_minutes with the clock stopped");
			server.runOnServer(s -> require(this.state(s).grievance(player(s).getUUID()).ignored() >= 1, "the rally that ran out wasn't ignored"));
			server.runOnServer(s -> Union.forgive(s.overworld(), BELL, player(s).getUUID()));
		} finally {
			config.rallyMaxMinutes = minutes;
		}
	}

	private void homesWrecked(ClientGameTestContext context, TestServerContext server) {
		BlockPos foot = CENTER.offset(-4, 0, -6);
		BlockPos head = foot.north();
		// The working day, for the rally.
		server.runOnServer(s -> {
			long time = s.overworld().getOverworldClockTime() % 24000L;
			s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), "time add " + Math.floorMod(4000L - time, 24000L));
		});
		context.waitTicks(2);
		UUID sleeper = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Union.stop(level, BELL);
			Union.forgive(level, BELL, player.getUUID());
			bed(level, foot);
			Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(villager != null, "villager not created");
			villager.snapTo(foot.getX() + 1.5, foot.getY(), foot.getZ() + 0.5);
			villager.setNoAi(true);
			level.addFreshEntity(villager);
			villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
			villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), head));
			return villager.getUUID();
		});
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			// Broken by its foot: the bed goes, head and all.
			BlockState footState = level.getBlockState(foot);
			GameEvents.broken(level, player, foot, footState);
			level.destroyBlock(foot, false, player);
			UnionState.Grievance g = this.state(s).grievance(player.getUUID());
			int points = ConfigManager.get().rallies.homePoints;
			require(g.points() == points && g.reasons().contains(UnionState.Reason.HOMES) && g.causes().getOrDefault(UnionState.Cause.HOMES, 0) == points,
				"breaking a villager's bed wasn't held against the player: " + g);
			require(g.wrecked().equals(List.of(new UnionState.Wrecked(sleeper, true))), "the village doesn't remember whose bed it was: " + g.wrecked());
			require(this.state(s).journalOf(player.getUUID()).last().kind() == UnionJournal.Kind.HOMES, "the journal doesn't say a home was wrecked");
			// Again the same day: nothing more.
			bed(level, foot);
			GameEvents.broken(level, player, head, level.getBlockState(head));
			level.destroyBlock(head, false, player);
			require(this.state(s).grievance(player.getUUID()).points() == points, "the same villager's home counted twice in a day");
			require(Union.start(level, BELL, player), "no rally started");
		});
		// Its bed is gone (though it still remembers it): the rally goes on.
		context.waitTicks(20 * 8);
		require(server.computeOnServer(s -> this.state(s).activeRally().isPresent()), "the rally ended with the villager's bed still broken");
		// A new bed for it: the demands are met.
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			bed(level, foot);
			Arena.villager(s, sleeper).getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), head));
		});
		this.waitFor(context, server, 200, s -> this.state(s).rally().isEmpty(), "a new bed for the villager didn't end the rally");
		server.runOnServer(s -> {
			require(this.state(s).grievance(player(s).getUUID()).points() == 0, "the home given back wasn't forgiven");
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(foot, Blocks.AIR.defaultBlockState());
			Arena.villager(s, sleeper).discard();
		});
	}

	/** A red bed, its foot here, its head to the north. */
	private static void bed(ServerLevel level, BlockPos foot) {
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
		level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
		level.setBlockAndUpdate(foot.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
	}

	/** The weaponsmith back in its cell, the player by the bell. */
	private void lockUpPrisoner(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Union.forgive(level, BELL, player(s).getUUID());
			Union.stop(level, BELL);
			removePetitions(player(s));
			this.prisoner(s).teleportTo(CELL.getX() + 0.5, CELL.getY(), CELL.getZ() + 0.5);
			setCell(level, true);
			player(s).teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() + 3.0);
		});
		context.waitTicks(5);
	}

	/** The petition in the main hand, used: its sheet opens on the client. */
	private void readPetition(ClientGameTestContext context, TestServerContext server) {
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			int slot = petitionSlot(player);
			require(slot >= 0, "no petition to read");
			ItemStack sheet = player.getInventory().getItem(slot);
			ItemStack held = player.getMainHandItem();
			player.getInventory().setItem(slot, held);
			player.setItemInHand(InteractionHand.MAIN_HAND, sheet);
			require(GameEvents.useItem(player, s.overworld(), InteractionHand.MAIN_HAND).consumesAction(), "using the petition did nothing");
		});
		for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof PetitionScreen); waited += 2) {
			require(waited < 100, "the petition sheet didn't open");
			context.waitTicks(2);
		}

		context.waitTicks(2);
	}

	/** Clicks the button with this text on the open screen. */
	private void press(ClientGameTestContext context, String key) {
		context.runOnClient(mc -> {
			Screen screen = mc.gui.screen();
			require(screen != null, "no screen to press " + key + " on");
			Button button = screen.children().stream().filter(child -> child instanceof Button b && b.getMessage().equals(Component.translatable(key)))
				.map(Button.class::cast).findFirst().orElseThrow(() -> new AssertionError("no button " + key));
			require(button.active, "the button " + key + " is off");
			screen.mouseClicked(click(button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2), false);
		});
	}

	private static MouseButtonEvent click(int x, int y) {
		return new MouseButtonEvent(x + 0.5, y + 0.5, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
	}

	private static int petitionSlot(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (Petitions.isPetition(player.getInventory().getItem(slot))) {
				return slot;
			}
		}

		return -1;
	}

	private static void removePetitions(ServerPlayer player) {
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			if (Petitions.isPetition(player.getInventory().getItem(slot))) {
				player.getInventory().setItem(slot, ItemStack.EMPTY);
			}
		}
	}

	// ---- Helpers -----------------------------------------------------------------------------------------------------

	private void tradeWithPrisoner(ClientGameTestContext context, TestServerContext server) {
		this.tradeWith(context, server, this.prisonerId, true);
	}

	private void tradeWith(ClientGameTestContext context, TestServerContext server, UUID id, boolean opens) {
		Vec3 at = server.computeOnServer(s -> Arena.villager(s, id).position());
		// Next to it: vanilla closes a trade at once when the player is out of reach. Through the glass for the prisoner.
		server.runCommand(String.format(Locale.ROOT, "tp @a %.2f %.2f %.2f", at.x, at.y, at.z - 2.0));
		context.waitTicks(2);
		server.runOnServer(s -> Arena.villager(s, id).mobInteract(player(s), InteractionHand.MAIN_HAND));
		context.waitTicks(5);
		boolean opened = server.computeOnServer(s -> player(s).containerMenu instanceof MerchantMenu);
		require(opened == opens, opens ? "the trade with " + id + " didn't open" : "the trade with " + id + " opened");
		server.runOnServer(s -> player(s).closeContainer());
		context.waitTicks(5);
	}

	private InteractionResult useBell(ServerPlayer player, ServerLevel level) {
		return GameEvents.useBlock(player, level, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(BELL), Direction.NORTH, BELL, false));
	}

	private boolean picketing(MinecraftServer server, Villager villager) {
		Union.Rallying rallying = Union.rallying(villager);
		return rallying != null && rallying.picket() && villager.distanceToSqr(Vec3.atBottomCenterOf(CELL)) < 4.5 * 4.5
			&& RallyBehavior.isPlacard(villager.getMainHandItem());
	}

	private String whereabouts(Villager villager) {
		Union.Rallying rallying = Union.rallying(villager);
		Vec3 from = villager.position().subtract(Vec3.atBottomCenterOf(CELL));
		return String.format(Locale.ROOT, "at %.1f %.1f %.1f of the cell, rallying %s, walk target %s, can't reach since %s (now %d), holds %s", from.x, from.y,
			from.z, rallying == null ? "no" : rallying.picket() ? "picket" : "bell",
			villager.getBrain().getMemory(MemoryModuleType.WALK_TARGET).map(target -> target.getTarget().currentBlockPosition().subtract(CELL).toShortString())
				.orElse("none"),
			villager.getBrain().getMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE).map(String::valueOf).orElse("never"), villager.level().getGameTime(),
			villager.getMainHandItem());
	}

	private int points(TestServerContext server) {
		return server.computeOnServer(s -> this.state(s).grievance(player(s).getUUID()).points());
	}

	private UnionState state(MinecraftServer server) {
		UnionState state = Union.at(server.overworld(), BELL);
		require(state != null, "no bell");
		return state;
	}

	private static String text(Component component) {
		return component == null ? "" : component.getString();
	}

	private void waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks, Predicate<MinecraftServer> condition, String failure) {
		for (int waited = 0; waited <= maxTicks; waited += 10) {
			if (server.computeOnServer(condition::test)) {
				return;
			}

			context.waitTicks(10);
		}

		throw new AssertionError(failure);
	}

	private Villager librarian(MinecraftServer server) {
		return Arena.villager(server, this.librarianId);
	}

	private Villager armorer(MinecraftServer server) {
		return Arena.villager(server, this.armorerId);
	}

	private Villager prisoner(MinecraftServer server) {
		return Arena.villager(server, this.prisonerId);
	}

	private Villager child(MinecraftServer server) {
		return Arena.villager(server, this.childId);
	}
}
