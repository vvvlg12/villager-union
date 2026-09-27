package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.PersonalSchedule;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.TraderStatusPayload;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

/**
 * A real dedicated server (Fabric's in-test one; opt-in, it needs eula=true) with the client connected over the network:
 * every payload of the mod is encoded and decoded for real. Trade status badge (S2C), the market board (S2C with
 * offers), the laws screen (S2C) and saving it (C2S), with the player not an operator; /fairtrade config (S2C).
 */
public class DedicatedServerTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);
	private static final BlockPos LECTERN = CENTER.offset(-3, 0, 0);
	private static final BlockPos BOARD = CENTER.offset(3, 0, 0);
	private static final WorkSchedule LAW = new WorkSchedule(6, 7, 17, 21);

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		// The server refuses to start without eula=true; agreeing to the Minecraft EULA is the builder's call.
		if (!Boolean.getBoolean("fairtrade.dedicatedServer")) {
			System.out.println("[fairtrade] dedicated server: SKIPPED, run with -Pfairtrade.acceptEula to agree to the Minecraft EULA and include it");
			return;
		}

		try (TestDedicatedServerContext server = context.worldBuilder().createServer()) {
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set 3000");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 16, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(BOARD, Objects.requireNonNull(FairTradeContent.marketBoard()).defaultBlockState()
					.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
			});

			try (TestDedicatedServerConnection connection = server.connect()) {
				connection.waitForChunksRender();
				server.runCommand("gamemode survival @a");
				server.runCommand("tp @a 0.5 200 -2.5 0 20");
				context.waitTicks(20);
				server.runOnServer(s -> {
					require(!s.getPlayerList().isOp(player(s).nameAndId()), "the test player should not be an operator");
					Villager librarian = Arena.spawnVillager(s.overworld(), -2.5, 200, 0.5, VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, true);
					this.librarianId = librarian.getUUID();
				});

				this.badge(context, server);
				this.board(context, server);
				this.laws(context, server);
				this.foreignSchedule(context, server);
				this.configCommand(context);
				System.out.println("[fairtrade] dedicated server: badge, board, laws screen, save and /fairtrade config all went over the network");
			}
		}
	}

	private void badge(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runOnServer(s -> Arena.villager(s, this.librarianId).mobInteract(player(s), InteractionHand.MAIN_HAND));
		context.waitTicks(10);
		TraderStatusPayload badge = context.computeOnClient(mc -> TradeStatusBadge.current());
		require(badge != null && badge.traderState() == TraderState.AT_SHOP, "no status badge over the network: " + badge);
		context.takeScreenshot("fairtrade_dedicated_trade");
		server.runOnServer(s -> player(s).closeContainer());
		context.waitTicks(5);
	}

	private void board(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("tp @a 0.5 200 0.5 -90 20");
		context.waitTicks(10);
		context.getInput().lookAt(BOARD);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		int listed = context.computeOnClient(mc -> mc.gui.screen() instanceof MarketBoardScreen screen ? screen.visibleListings().size() : -1);
		require(listed == 1, "the market board did not list the librarian over the network: " + listed);
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(5);
	}

	private void laws(ClientGameTestContext context, TestDedicatedServerContext server) {
		server.runCommand("tp @a 0.5 200 1.5 0 30");
		context.waitTicks(10);
		context.getInput().lookAt(BELL);
		context.waitTicks(2);
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.getInput().releaseKey(options -> options.keyShift);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof LawsScreen), "the laws screen did not open over the network");
		context.runOnClient(mc -> {
			LawsScreen screen = (LawsScreen) mc.gui.screen();
			screen.setSchedule(LAW);
			screen.save();
		});
		context.waitTicks(10);
		server.runOnServer(s -> {
			VillageLaws laws = Laws.villageLaws(s.overworld(), BELL);
			require(laws != null && laws.schedule().equals(LAW) && laws.isOwner(player(s).getUUID()), "the laws were not saved over the network: " + laws);
		});
		context.takeScreenshot("fairtrade_dedicated_laws");

		// On a server the owner has a council page; reopening shows it.
		context.getInput().holdKey(options -> options.keyShift);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.getInput().releaseKey(options -> options.keyShift);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof LawsScreen screen && !screen.data().rights().solo()
			&& screen.data().rights().canManage()), "the owner on a server does not get to manage the council");
		context.runOnClient(mc -> ((LawsScreen) mc.gui.screen()).showCouncilPage());
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_dedicated_council");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(5);
	}

	/** Anyone may open the settings screen on a server; it says the server's own settings apply there. */
	private void configCommand(ClientGameTestContext context) {
		ConfigScreenTest.typeCommand(context, "/fairtrade config");
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof ConfigScreen screen && screen.onRemoteServer()),
			"/fairtrade config did not open the settings screen with the server note");
		context.takeScreenshot("fairtrade_dedicated_config");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(5);
	}

	/**
	 * Without an owned bell, a villager's schedule belongs to whoever set it first: another player (not an
	 * operator) may not change it.
	 */
	private void foreignSchedule(ClientGameTestContext context, TestDedicatedServerContext server) {
		WorkSchedule theirs = new WorkSchedule(6, 8, 14, 20);
		server.runCommand("give @a fairtrade:work_schedule");
		server.runOnServer(s -> Arena.villager(s, this.librarianId)
			.setAttached(Laws.PERSONAL_SCHEDULE, new PersonalSchedule(theirs, Optional.of(UUID.randomUUID()), "Someone")));
		context.waitTicks(5);
		server.runOnServer(s -> LawActions.openVillager(player(s), Arena.villager(s, this.librarianId)));
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof LawsScreen screen && !screen.data().rights().canEdit()),
			"another player's villager schedule was editable");
		context.runOnClient(mc -> {
			LawsScreen screen = (LawsScreen) mc.gui.screen();
			screen.setSchedule(LAW);
			screen.save();
		});
		context.waitTicks(10);
		server.runOnServer(s -> {
			PersonalSchedule personal = Arena.villager(s, this.librarianId).getAttached(Laws.PERSONAL_SCHEDULE);
			require(personal != null && personal.schedule().equals(theirs), "a forged save changed another player's schedule: " + personal);
		});
	}
}
