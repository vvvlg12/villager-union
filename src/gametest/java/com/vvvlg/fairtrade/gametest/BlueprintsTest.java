package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.blueprint.Blueprint;
import com.vvvlg.fairtrade.blueprint.BlueprintBuilder;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.blueprint.BlueprintSelection;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;
import com.vvvlg.fairtrade.blueprint.InstantBuild;
import com.vvvlg.fairtrade.blueprint.LitematicMath;
import com.vvvlg.fairtrade.blueprint.SharedGhosts;
import com.vvvlg.fairtrade.client.blueprint.BlueprintGhost;
import com.vvvlg.fairtrade.client.blueprint.GhostDrawing;
import com.vvvlg.fairtrade.client.blueprint.GhostSharing;
import com.vvvlg.fairtrade.client.blueprint.GhostKeys;
import com.vvvlg.fairtrade.client.blueprint.MaterialsPanel;
import com.vvvlg.fairtrade.client.blueprint.SelectionFrame;
import com.vvvlg.fairtrade.client.blueprint.ShareGhostScreen;
import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.command.DemoBuilder;
import com.vvvlg.fairtrade.command.Workshops;
import com.vvvlg.fairtrade.network.SharedGhostPayload;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopEvaluator;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Blueprints: a building saved with /fairtrade blueprint save reads back block for block, a hand-made .litematic
 * with two regions (one dragged towards lower coordinates) reads right, every blueprint of the mod is a shop of
 * the tier it is made for when built on its own, and the book shows the list, the plan by layers and the materials.
 */
public class BlueprintsTest implements FabricClientGameTest {
	private static final BlockPos ORIGIN = new BlockPos(0, 200, 0);
	private static final Identifier DEMO_LIBRARY = FairTrade.id("demo_library");
	private static final Identifier SAVED = FairTrade.id("own/test_library");
	private static final Identifier SCHEMATIC = FairTrade.id("own/test_rooms");
	private static final Identifier STICK_SAVED = FairTrade.id("own/test_stick");
	/** A small marked block of planks for the corner markers, high above the demo, in the player's chunk. */
	private static final BlockPos MARKERS = new BlockPos(2, 240, 2);
	private static final Identifier LIBRARIAN = Identifier.withDefaultNamespace("librarian");
	/** Where the blueprints are built for the tier check, one after another eastwards, far from the demo's bell. */
	private static final BlockPos TRIALS = new BlockPos(200, 200, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			server.runCommand("setblock 0 199 3 minecraft:stone");
			server.runCommand("tp @a 0.5 200 3.5 180 10");
			context.waitTicks(20);
			server.runCommand("execute as @p at @p run fairtrade demo force");
			context.waitTicks(40);

			// The demo's library workshop, floor to roof, saved by the player.
			BlockPos from = ORIGIN.offset(DemoBuilder.LIBRARY).offset(Workshops.MIN);
			BlockPos to = ORIGIN.offset(DemoBuilder.LIBRARY).offset(Workshops.MAX);
			server.runCommand("execute as @p run fairtrade blueprint save test_library " + xyz(from) + " " + xyz(to));
			context.waitTicks(5);
			server.runOnServer(s -> {
				Blueprint saved = BlueprintManager.INSTANCE.find(SAVED).orElseThrow(() -> new AssertionError("the saved blueprint is not loaded"));
				require(saved.profession().equals(Optional.of(LIBRARIAN)), "the saved library is for " + saved.profession());
				require(saved.workstation().equals(Optional.of(BlockPos.ZERO.subtract(Workshops.MIN))), "the lectern is at " + saved.workstation());
				require(!saved.author().isEmpty() && !saved.author().equals("Server"), "the blueprint is signed by '" + saved.author() + "'");
				sameAsWorld(s.overworld(), saved.shape(), from);
			});

			this.stickSelection(context, server, from, to);
			server.runOnServer(s -> schematic());

			// Every blueprint of the mod, and the saved one, built on its own next to a bell: a shop of its tier.
			server.runOnServer(s -> {
				List<Blueprint> checked = BlueprintManager.INSTANCE.all().stream().filter(b -> !b.own() || b.id().equals(SAVED)).toList();
				for (int i = 0; i < checked.size(); i++) {
					checkTier(s.overworld(), checked.get(i), TRIALS.offset(i * 80, 0, 0));
				}

				require(BlueprintManager.INSTANCE.find(DEMO_LIBRARY).isPresent(), "the mod's demo library blueprint is missing");
			});

			// The book: the list, the plan of the demo library by layers, its materials.
			server.runCommand("tp @a 0.5 200 3.5 180 -90");
			server.runCommand("clear @a");
			server.runCommand("give @a fairtrade:ledger");
			server.runCommand("give @a minecraft:bookshelf 20");
			context.waitTicks(10);
			context.getInput().pressKey(options -> options.keyUse);
			context.waitTicks(10);
			context.runOnClient(mc -> book(mc).openTab("blueprints"));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_blueprints");
			context.runOnClient(mc -> book(mc).openBlueprint(DEMO_LIBRARY));
			boolean arrived = false;
			for (int waited = 0; waited < 40 && !arrived; waited += 2) {
				context.waitTicks(2);
				arrived = context.computeOnClient(mc -> book(mc).plan(DEMO_LIBRARY) != null);
			}

			require(arrived, "the blueprint's blocks never came");
			context.takeScreenshot("fairtrade_blueprint_plan_floor");
			context.runOnClient(mc -> book(mc).changeLayer(1));
			context.waitTicks(2);
			require(context.computeOnClient(mc -> book(mc).layer()) == 1, "the plan did not go up a layer");
			context.takeScreenshot("fairtrade_blueprint_plan_counter");
			context.runOnClient(mc -> book(mc).turn(1));
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_blueprint_materials");
			context.runOnClient(mc -> book(mc).turn(-1));
			context.waitTicks(2);

			this.ghost(context, server);
		}
	}

	/**
	 * The same library picked with a stick: two corners (the second given first, as the player may), a frame on the
	 * client, green while it fits and red when too big, and /fairtrade blueprint save without coordinates saves it and
	 * drops the corners, so a second save can't take the same building. Marker blocks on the picked corners are left
	 * out. Without a stick, in the off hand, without the right or once cleared, nothing is picked.
	 */
	private void stickSelection(ClientGameTestContext context, TestServerContext server, BlockPos from, BlockPos to) {
		server.runOnServer(s -> {
			ServerPlayer player = Arena.player(s);
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			require(this.click(s, InteractionHand.MAIN_HAND, to) == InteractionResult.PASS, "a click with an empty hand picked a corner");
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
			// The test world has no cheats: its player may not save blueprints, so a stick stays a stick.
			((IntegratedServer) s).setWorldAllowCommands(false);
			require(this.click(s, InteractionHand.MAIN_HAND, to) == InteractionResult.PASS, "a player who may not save blueprints picked a corner");
			((IntegratedServer) s).setWorldAllowCommands(true);
			require(this.click(s, InteractionHand.OFF_HAND, to) == InteractionResult.PASS, "the off hand picked a corner");
			require(this.click(s, InteractionHand.MAIN_HAND, to) == InteractionResult.SUCCESS, "the stick did not pick the first corner");
			require(BlueprintSelection.area(player).isEmpty(), "one corner made an area");
			require(this.click(s, InteractionHand.MAIN_HAND, from) == InteractionResult.SUCCESS, "the stick did not pick the second corner");
			require(BlueprintSelection.area(player).isPresent(), "two corners made no area");
		});
		context.waitTicks(5);
		require(context.computeOnClient(mc -> SelectionFrame.drawn(mc.level)
			.filter(frame -> frame.min().equals(BlockPos.min(from, to)) && frame.max().equals(BlockPos.max(from, to)) && frame.color() == 0xFF55FF55)
			.isPresent()), "the client draws no green frame round the picked area");
		context.takeScreenshot("fairtrade_blueprint_stick_selection");

		server.runCommand("execute as @p run fairtrade blueprint save test_stick");
		context.waitTicks(5);
		server.runOnServer(s -> {
			Blueprint saved = BlueprintManager.INSTANCE.find(STICK_SAVED).orElseThrow(() -> new AssertionError("the stick's blueprint is not loaded"));
			require(saved.profession().equals(Optional.of(LIBRARIAN)), "the stick's library is for " + saved.profession());
			sameAsWorld(s.overworld(), saved.shape(), BlockPos.min(from, to));
			require(BlueprintSelection.area(Arena.player(s)).isEmpty(), "the corners stayed after saving: the next save would take the same building");
		});
		context.waitTicks(5);
		require(context.computeOnClient(mc -> SelectionFrame.drawn(mc.level).isEmpty()), "the frame stayed after saving");
		server.runCommand("execute as @p run fairtrade blueprint save test_again");
		context.waitTicks(5);
		require(server.computeOnServer(s -> BlueprintManager.INSTANCE.find(FairTrade.id("own/test_again")).isEmpty()),
			"a save without new corners saved the same building again");

		// Lime concrete marks the corners to click; there it is left out, inside the building it stays.
		BlockPos low = MARKERS;
		BlockPos high = MARKERS.offset(2, 2, 2);
		server.runCommand("fill " + xyz(low) + " " + xyz(high) + " minecraft:oak_planks");
		server.runCommand("setblock " + xyz(low) + " minecraft:lime_concrete");
		server.runCommand("setblock " + xyz(high) + " minecraft:lime_concrete");
		server.runCommand("setblock " + xyz(low.offset(1, 1, 1)) + " minecraft:lime_concrete");
		context.waitTicks(2);
		server.runOnServer(s -> {
			require(this.click(s, InteractionHand.MAIN_HAND, high) == InteractionResult.SUCCESS, "the stick did not pick the marked corner");
			require(this.click(s, InteractionHand.MAIN_HAND, low) == InteractionResult.SUCCESS, "the stick did not pick the other marked corner");
		});
		server.runCommand("execute as @p run fairtrade blueprint save test_markers");
		context.waitTicks(5);
		server.runOnServer(s -> {
			BlueprintShape shape = BlueprintManager.INSTANCE.find(FairTrade.id("own/test_markers"))
				.orElseThrow(() -> new AssertionError("the marked area is not saved")).shape();
			require(shape.get(0, 0, 0) == null && shape.get(2, 2, 2) == null, "the corner markers are in the blueprint");
			require(shape.get(1, 1, 1) != null && shape.get(1, 1, 1).is(Blocks.CONCRETE.pick(DyeColor.LIME)), "lime concrete inside the building was left out");
			require(shape.get(1, 0, 0) != null && shape.get(1, 0, 0).is(Blocks.OAK_PLANKS), "the planks next to a corner were left out");

			// Picked again from the start; a far corner makes it too big.
			require(this.click(s, InteractionHand.MAIN_HAND, to) == InteractionResult.SUCCESS, "the third click did nothing");
			require(BlueprintSelection.area(Arena.player(s)).isEmpty(), "the third click did not start again");
			require(this.click(s, InteractionHand.MAIN_HAND, to.offset(60, 0, 0)) == InteractionResult.SUCCESS, "the far corner was not picked");
		});
		context.waitTicks(5);
		require(context.computeOnClient(mc -> SelectionFrame.drawn(mc.level).map(frame -> frame.color() == 0xFFFF5555).orElse(false)),
			"the frame round a too big area is not red");

		server.runCommand("execute as @p run fairtrade blueprint clear");
		context.waitTicks(5);
		require(server.computeOnServer(s -> BlueprintSelection.area(Arena.player(s)).isEmpty()), "clear kept the corners");
		require(context.computeOnClient(mc -> SelectionFrame.drawn(mc.level).isEmpty()), "clear kept the frame");
		server.runOnServer(s -> Arena.player(s).setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY));
		// Taking the cheats away put the player back into the world's game mode.
		server.runCommand("gamemode creative @a");
	}

	private InteractionResult click(MinecraftServer server, InteractionHand hand, BlockPos pos) {
		return BlueprintSelection.onUseBlock(Arena.player(server), server.overworld(), hand, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
	}

	/**
	 * The ghost in the world: it follows the crosshair, a left-click turns it and a right-click puts it down; then it
	 * counts the blocks built into it and those in the way, and it turns the way structures do.
	 */
	/**
	 * Shown to everyone, the ghost reaches the server, and it forgets it once the ghost is the player's own again.
	 * Another player's ghost as the server passes it on shows next to the own one, and goes when its owner puts it away.
	 */
	private void sharing(ClientGameTestContext context, TestServerContext server, BlockPos origin) {
		UUID me = context.computeOnClient(mc -> mc.player.getUUID());
		context.runOnClient(mc -> mc.gui.setScreen(new ShareGhostScreen()));
		context.waitTicks(3);
		context.takeScreenshot("fairtrade_ghost_share_screen");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.runOnClient(mc -> GhostSharing.everyone());
		context.waitTicks(5);
		require(server.computeOnServer(s -> SharedGhosts.sharedAt(me)).equals(Optional.of(origin)),
			"the server didn't get the ghost shown to everyone: " + server.computeOnServer(s -> SharedGhosts.sharedAt(me)));
		context.runOnClient(mc -> GhostSharing.onlyMe());
		context.waitTicks(5);
		require(server.computeOnServer(s -> SharedGhosts.sharedAt(me)).isEmpty(), "the ghost is still shown to others");

		UUID friend = new UUID(1L, 2L);
		BlueprintShape shape = server.computeOnServer(s -> BlueprintManager.INSTANCE.find(DEMO_LIBRARY).orElseThrow().shape());
		BlockPos theirs = origin.offset(0, 0, 14);
		context.runOnClient(mc -> BlueprintGhost.receive(new SharedGhostPayload(friend, "Alex", true, DEMO_LIBRARY, "fairtrade.blueprint.demo_library",
			Optional.of(shape), Level.OVERWORLD.identifier(), theirs, Rotation.NONE, 0, 0)));
		context.waitTicks(10);
		require(context.computeOnClient(mc -> BlueprintGhost.shared().containsKey(friend) && BlueprintGhost.shared().get(friend).total() > 0),
			"another player's ghost isn't shown");
		// Moved by its owner: the blocks aren't sent again.
		context.runOnClient(mc -> BlueprintGhost.receive(new SharedGhostPayload(friend, "Alex", true, DEMO_LIBRARY, "fairtrade.blueprint.demo_library",
			Optional.empty(), Level.OVERWORLD.identifier(), theirs.east(), Rotation.NONE, 1, 0)));
		require(context.computeOnClient(mc -> BlueprintGhost.shared().get(friend).origin()).equals(theirs.east()), "another player's ghost didn't move");
		context.takeScreenshot("fairtrade_ghost_shared");
		context.runOnClient(mc -> BlueprintGhost.receive(SharedGhostPayload.gone(friend)));
		require(context.computeOnClient(mc -> BlueprintGhost.shared().isEmpty()), "another player's ghost stayed after it was put away");
	}

	private void ghost(ClientGameTestContext context, TestServerContext server) {
		BlockPos ground = new BlockPos(3, 200, 46);
		server.runOnServer(s -> Arena.build(s.overworld(), ground, 14, false));
		server.runCommand("tp @a 3.5 200 58.5 180 20");
		context.waitTicks(10);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.runOnClient(mc -> book(mc).openBlueprint(DEMO_LIBRARY));
		context.waitTicks(5);
		require(context.computeOnClient(mc -> book(mc).showInWorld()), "the book could not show the blueprint in the world");
		context.waitTicks(5);
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the book stayed open for placing the ghost");
		BlueprintGhost following = context.computeOnClient(mc -> BlueprintGhost.current());
		require(following != null && following.following(), "the ghost does not follow the crosshair");
		context.takeScreenshot("fairtrade_ghost_following");

		// A left-click turns it, a right-click puts it down; neither breaks nor uses anything.
		Rotation before = context.computeOnClient(mc -> BlueprintGhost.current().rotation());
		context.getInput().pressKey(options -> options.keyAttack);
		context.waitTicks(3);
		Rotation after = context.computeOnClient(mc -> BlueprintGhost.current().rotation());
		require(after == before.getRotated(Rotation.CLOCKWISE_90), "a left-click turned the ghost from " + before + " to " + after);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(3);
		require(!context.computeOnClient(mc -> BlueprintGhost.current().following()), "a right-click did not put the ghost down");
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the right-click opened the book instead of putting the ghost down");

		// Put down at a known spot, not turned: nothing built yet.
		BlockPos origin = ground.offset(-3, 0, -3);
		context.runOnClient(mc -> BlueprintGhost.current().placeAt(origin, Rotation.NONE));
		context.waitTicks(6);
		int total = context.computeOnClient(mc -> BlueprintGhost.current().total());
		int blocks = server.computeOnServer(s -> BlueprintManager.INSTANCE.find(DEMO_LIBRARY).orElseThrow().shape().blockCount());
		require(total == blocks && context.computeOnClient(mc -> BlueprintGhost.current().done()) == 0,
			"the empty ghost counts " + context.computeOnClient(mc -> BlueprintGhost.current().done()) + " of " + total + ", the blueprint has " + blocks);
		context.takeScreenshot("fairtrade_ghost_placed");

		// The floor built into it, and a stone where a plank should be.
		int floor = server.computeOnServer(s -> {
			BlueprintShape shape = BlueprintManager.INSTANCE.find(DEMO_LIBRARY).orElseThrow().shape();
			int count = 0;
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, 0, z);
					if (state != null && !state.isAir()) {
						s.overworld().setBlockAndUpdate(origin.offset(x, 0, z), state);
						count++;
					}
				}
			}

			s.overworld().setBlockAndUpdate(origin.offset(1, 1, 1), Blocks.STONE.defaultBlockState());
			return count;
		});
		context.waitTicks(10);
		int done = context.computeOnClient(mc -> BlueprintGhost.current().done());
		int wrong = context.computeOnClient(mc -> BlueprintGhost.current().wrong());
		require(done == floor, "the ghost counts " + done + " blocks built, the floor has " + floor);
		BlockState atStone = server.computeOnServer(s -> BlueprintManager.INSTANCE.find(DEMO_LIBRARY).orElseThrow().shape().get(1, 1, 1));
		require(wrong == (atStone != null && !atStone.isAir() ? 1 : 0), "the ghost counts " + wrong + " blocks in the way");
		context.takeScreenshot("fairtrade_ghost_floor_built");

		// The book tells how far along the building is.
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.runOnClient(mc -> book(mc).openBlueprint(DEMO_LIBRARY));
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_blueprint_progress");
		context.runOnClient(mc -> book(mc).onClose());
		context.waitTicks(3);

		// Layers as in Litematica: Home shows one layer, the lowest one not finished (the floor is); Page Up and Down move it.
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.LAYERS));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> BlueprintGhost.current().layers()) == BlueprintGhost.Layers.ONLY,
			"Home did not switch to one layer: " + context.computeOnClient(mc -> BlueprintGhost.current().layers()));
		require(context.computeOnClient(mc -> BlueprintGhost.current().layer()) == 1, "one layer starts at "
			+ context.computeOnClient(mc -> BlueprintGhost.current().layer()) + ", not at the first one not finished");
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.LAYER_UP));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> BlueprintGhost.current().layer()) == 2, "Page Up did not go a layer up");
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.LAYER_DOWN));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> BlueprintGhost.current().layer()) == 1, "Page Down did not go a layer down");
		context.takeScreenshot("fairtrade_ghost_one_layer");

		// The layer built (the stone in the way replaced too): the ghost turns to the next one by itself.
		server.runOnServer(s -> {
			BlueprintShape shape = BlueprintManager.INSTANCE.find(DEMO_LIBRARY).orElseThrow().shape();
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, 1, z);
					s.overworld().setBlockAndUpdate(origin.offset(x, 1, z), state != null ? state : Blocks.AIR.defaultBlockState());
				}
			}
		});
		context.waitTicks(10);
		require(context.computeOnClient(mc -> BlueprintGhost.current().layer()) == 2, "a finished layer did not give way to the next: layer "
			+ (context.computeOnClient(mc -> BlueprintGhost.current().layer()) + 1));
		context.takeScreenshot("fairtrade_ghost_next_layer");

		// K: straight to the next layer to build.
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.NEXT_LAYER));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> BlueprintGhost.current().layer()) == 3, "K did not go to the next layer to build: layer "
			+ (context.computeOnClient(mc -> BlueprintGhost.current().layer()) + 1));

		// The materials panel counts its rows in one by one; M hides it and shows it again.
		context.waitTicks(50);
		require(context.computeOnClient(mc -> MaterialsPanel.shown() && MaterialsPanel.revealed() > 0), "the materials panel shows no rows");
		context.takeScreenshot("fairtrade_ghost_materials_panel");
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MATERIALS));
		context.waitTicks(8);
		require(!context.computeOnClient(mc -> MaterialsPanel.shown()), "M did not slide the materials panel away");
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MATERIALS));
		context.waitTicks(8);
		require(context.computeOnClient(mc -> MaterialsPanel.shown()), "M did not slide the materials panel back");

		// N picks the axis, the arrows move the ghost along it.
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_AXIS));
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_PLUS));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> BlueprintGhost.current().origin()).equals(origin.east()), "the right arrow did not move the ghost east");
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_AXIS));
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_MINUS));
		context.waitTicks(2);
		require(context.computeOnClient(mc -> BlueprintGhost.current().origin()).equals(origin.east().below()), "the left arrow did not move the ghost down");
		// Up again along Y with the up arrow, then north along Z; with no axis the arrows do nothing.
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_PLUS_2));
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_AXIS));
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_MINUS));
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_AXIS));
		context.getInput().pressKey(options -> GhostKeys.mapping(GhostKeys.Key.MOVE_MINUS));
		context.waitTicks(2);
		BlockPos moved = origin.east().north();
		require(context.computeOnClient(mc -> BlueprintGhost.current().origin()).equals(moved) && context.computeOnClient(mc -> BlueprintGhost.current().moveAxis()) == null,
			"the ghost is at " + context.computeOnClient(mc -> BlueprintGhost.current().origin()) + ", not at " + moved);
		context.runOnClient(mc -> BlueprintGhost.current().placeAt(origin, Rotation.NONE));

		context.runOnClient(mc -> BlueprintGhost.current().setLayers(BlueprintGhost.Layers.UP_TO));
		context.waitTicks(2);
		context.takeScreenshot("fairtrade_ghost_up_to_layer");
		context.runOnClient(mc -> BlueprintGhost.current().setLayers(BlueprintGhost.Layers.ALL));

		// A chest has no model of its own (its renderer draws it): the ghost shows its shape; a plank has a model.
		require(context.computeOnClient(mc -> GhostDrawing.drawnAsShape(Blocks.CHEST.defaultBlockState())
			&& !GhostDrawing.drawnAsShape(Blocks.OAK_PLANKS.defaultBlockState())), "the ghost draws chests from their empty models");

		// Turned, cells land where a structure turned the same way puts them.
		for (Rotation rotation : Rotation.values()) {
			context.runOnClient(mc -> BlueprintGhost.current().placeAt(origin, rotation));
			BlockPos[] cells = context.computeOnClient(mc -> new BlockPos[] {BlueprintGhost.current().world(0, 0, 0), BlueprintGhost.current().world(4, 2, 1)});
			BlockPos expected = StructureTemplate.transform(new BlockPos(4, 2, 1), Mirror.NONE, rotation, BlockPos.ZERO)
				.subtract(StructureTemplate.transform(BlockPos.ZERO, Mirror.NONE, rotation, BlockPos.ZERO));
			require(cells[1].subtract(cells[0]).equals(expected), rotation + ": the cell lands at " + cells[1].subtract(cells[0]) + ", a structure puts it at "
				+ expected);
		}

		context.runOnClient(mc -> BlueprintGhost.current().placeAt(origin, Rotation.NONE));
		this.sharing(context, server, origin);

		// Built at once in creative mode, but not by a player who may not; finished, the ghost goes away.
		require(server.computeOnServer(s -> !BlueprintBuilder.allowed(Arena.player(s), InstantBuild.NEVER)), "building at once is allowed with NEVER");
		// It goes up block by block, layer by layer, in about blueprints.build_seconds.
		UUID me = context.computeOnClient(mc -> mc.player.getUUID());
		context.runOnClient(mc -> BlueprintGhost.current().buildNow());
		context.waitTicks(40);
		require(server.computeOnServer(s -> BlueprintBuilder.building(me)), "the building isn't going up block by block");
		context.takeScreenshot("fairtrade_ghost_building");
		for (int waited = 0; waited < 400 && server.computeOnServer(s -> BlueprintBuilder.building(me)); waited += 10) {
			context.waitTicks(10);
		}

		require(!server.computeOnServer(s -> BlueprintBuilder.building(me)), "the building is still going up after 20 seconds");
		context.waitTicks(10);
		require(context.computeOnClient(mc -> BlueprintGhost.current()) == null, "the ghost of the finished building is still there");
		int built = server.computeOnServer(s -> {
			BlueprintShape shape = BlueprintManager.INSTANCE.find(DEMO_LIBRARY).orElseThrow().shape();
			int count = 0;
			for (int y = 0; y < shape.height(); y++) {
				for (int z = 0; z < shape.depth(); z++) {
					for (int x = 0; x < shape.width(); x++) {
						BlockState state = shape.get(x, y, z);
						count += state != null && !state.isAir() && s.overworld().getBlockState(origin.offset(x, y, z)).is(state.getBlock()) ? 1 : 0;
					}
				}
			}

			return count;
		});
		require(built == total, "built at once, " + built + " of " + total + " blocks are in place");
		// The ghost saw its building stand and said so; the server looked for itself.
		server.runOnServer(s -> AdvancementsTest.require(Arena.player(s), FairTradeAdvancements.BY_THE_BLUEPRINT));
		context.takeScreenshot("fairtrade_ghost_built_now");
	}

	private static LedgerBookScreen book(Minecraft mc) {
		if (mc.gui.screen() instanceof LedgerBookScreen book) {
			return book;
		}

		throw new AssertionError("the ledger book is not open: " + mc.gui.screen());
	}

	private static String xyz(BlockPos pos) {
		return pos.getX() + " " + pos.getY() + " " + pos.getZ();
	}

	private static void sameAsWorld(ServerLevel level, BlueprintShape shape, BlockPos from) {
		for (int y = 0; y < shape.height(); y++) {
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					// Structures of 26.x leave air out: an empty cell of the blueprint is void.
					BlockState world = level.getBlockState(from.offset(x, y, z));
					BlockState saved = shape.get(x, y, z);
					require(world.isAir() ? saved == null || saved.isAir() : world == saved,
						"at " + x + "," + y + "," + z + " the blueprint has " + saved + ", the world " + world);
				}
			}
		}
	}

	/**
	 * A .litematic made here the plain way: two regions, one 3x2x4 from the origin with five kinds of blocks (3 bits
	 * each, some running over into the next long), one 2x2x4 given from its far corner with negative sizes.
	 */
	private static void schematic() {
		List<BlockState> paletteA = List.of(Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState(),
			Blocks.GLASS.defaultBlockState(), Blocks.LECTERN.defaultBlockState());
		List<BlockState> paletteB = List.of(Blocks.AIR.defaultBlockState(), Blocks.BRICKS.defaultBlockState());
		int[] valuesA = new int[3 * 2 * 4];
		for (int i = 0; i < valuesA.length; i++) {
			valuesA[i] = i == 5 ? 4 : (i * 7 + 3) % 4;
		}

		int[] valuesB = new int[2 * 2 * 4];
		for (int i = 0; i < valuesB.length; i++) {
			valuesB[i] = i % 3 == 0 ? 0 : 1;
		}

		CompoundTag regions = new CompoundTag();
		regions.put("shop", region(0, 0, 0, 3, 2, 4, paletteA, valuesA));
		regions.put("shed", region(5, 1, 3, -2, -2, -4, paletteB, valuesB));
		CompoundTag metadata = new CompoundTag();
		metadata.putString("Name", "Two rooms");
		metadata.putString("Author", "Tester");
		CompoundTag root = new CompoundTag();
		root.putInt("MinecraftDataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
		root.putInt("Version", 7);
		root.put("Metadata", metadata);
		root.put("Regions", regions);

		Path file = BlueprintManager.ownFolder().resolve("test_rooms.litematic");
		try {
			NbtIo.writeCompressed(root, file);
			BlueprintManager.INSTANCE.reloadOwn();
			Blueprint read = BlueprintManager.INSTANCE.find(SCHEMATIC).orElseThrow(() -> new AssertionError("the .litematic did not load"));
			BlueprintShape shape = read.shape();
			require(read.name().equals("Two rooms") && read.author().equals("Tester"), "name and author: " + read.name() + ", " + read.author());
			require(shape.width() == 6 && shape.height() == 2 && shape.depth() == 4, "size " + shape.size());
			require(read.profession().equals(Optional.of(LIBRARIAN)), "the schematic with a lectern is for " + read.profession());
			for (int y = 0; y < 2; y++) {
				for (int z = 0; z < 4; z++) {
					for (int x = 0; x < 3; x++) {
						BlockState expected = paletteA.get(valuesA[(int) LitematicMath.index(x, y, z, 3, 4)]);
						require(shape.get(x, y, z) == expected, "shop " + x + "," + y + "," + z + ": " + shape.get(x, y, z) + ", expected " + expected);
					}

					require(shape.get(3, y, z) == null, "the gap between the regions is not void at " + y + "," + z);
					for (int x = 0; x < 2; x++) {
						// The shed was given from (5, 1, 3) with size (-2, -2, -4): it covers x 4-5, y 0-1, z 0-3.
						BlockState expected = paletteB.get(valuesB[(int) LitematicMath.index(x, y, z, 2, 4)]);
						require(shape.get(4 + x, y, z) == expected, "shed " + x + "," + y + "," + z + ": " + shape.get(4 + x, y, z) + ", expected " + expected);
					}
				}
			}

			Files.delete(file);
			BlueprintManager.INSTANCE.reloadOwn();
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private static CompoundTag region(int x, int y, int z, int sizeX, int sizeY, int sizeZ, List<BlockState> palette, int[] values) {
		CompoundTag region = new CompoundTag();
		region.put("Position", vector(x, y, z));
		region.put("Size", vector(sizeX, sizeY, sizeZ));
		ListTag paletteTag = new ListTag();
		palette.forEach(state -> paletteTag.add(NbtUtils.writeBlockState(state)));
		region.put("BlockStatePalette", paletteTag);
		region.putLongArray("BlockStates", pack(values, LitematicMath.bits(palette.size())));
		return region;
	}

	private static CompoundTag vector(int x, int y, int z) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("x", x);
		tag.putInt("y", y);
		tag.putInt("z", z);
		return tag;
	}

	/** Bit n of the stream is bit n % 64 of long n / 64, one value after another. */
	private static long[] pack(int[] values, int bits) {
		long[] data = new long[LitematicMath.longs(values.length, bits)];
		for (int i = 0; i < values.length; i++) {
			for (int bit = 0; bit < bits; bit++) {
				if ((values[i] >> bit & 1) != 0) {
					long n = (long) i * bits + bit;
					data[(int) (n / 64)] |= 1L << (n % 64);
				}
			}
		}

		return data;
	}

	/** Builds the blueprint at a spot of its own with a bell nearby and checks the shop around its workstation. */
	private static void checkTier(ServerLevel level, Blueprint blueprint, BlockPos at) {
		require(blueprint.profession().isPresent() && blueprint.workstation().isPresent(), blueprint.id() + " has no workstation");
		BlueprintShape shape = blueprint.shape();
		for (int y = 0; y < shape.height(); y++) {
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, y, z);
					if (state != null) {
						level.setBlock(at.offset(x, y, z), state, Block.UPDATE_CLIENTS);
					}
				}
			}
		}

		level.setBlockAndUpdate(at.offset(-8, 0, 0), Blocks.BELL.defaultBlockState());
		Holder.Reference<VillagerProfession> profession = BuiltInRegistries.VILLAGER_PROFESSION.get(blueprint.profession().get())
			.orElseThrow(() -> new AssertionError(blueprint.id() + " is for an unknown profession"));

		// A villager of the profession has taken the workstation, standing in a free cell beside it.
		BlockPos workstation = at.offset(blueprint.workstation().get());
		ResourceKey<PoiType> poi = PoiTypes.forState(level.getBlockState(workstation)).flatMap(Holder::unwrapKey)
			.orElseThrow(() -> new AssertionError(blueprint.id() + ": no workstation at " + workstation));
		BlockPos stand = Direction.Plane.HORIZONTAL.stream().map(workstation::relative)
			.filter(pos -> level.getBlockState(pos).isAir() && level.getBlockState(pos.above()).isAir()).findFirst().orElse(workstation.above());
		Arena.spawnVillager(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, profession.key(), workstation, poi, true);

		ShopRegistry.INSTANCE.clear();
		ShopEvaluation evaluation = ShopEvaluator.evaluate(level, workstation, profession);
		if (evaluation.tier() < blueprint.tier()) {
			String missing = Stream.concat(evaluation.required().stream(), evaluation.scored().stream()).filter(report -> !report.passed())
				.map(report -> report.condition().describe().getString() + (report.detail() != null ? " (" + report.detail().getString() + ")" : ""))
				.collect(Collectors.joining("; "));
			throw new AssertionError(blueprint.id() + " built on its own is tier " + evaluation.tier() + ", made for " + blueprint.tier()
				+ ". Missing: " + missing);
		}

		FairTrade.LOGGER.info("Blueprint {} is tier {}", blueprint.id(), evaluation.tier());
	}
}
