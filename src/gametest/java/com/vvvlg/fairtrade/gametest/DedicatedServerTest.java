package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.client.config.ConfigScreen;
import com.vvvlg.fairtrade.client.laws.LawsScreen;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.jobsite.LedgerBinding;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.PersonalSchedule;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.TraderStatusPayload;

import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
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
	private static final int PORT = 25591;

	private UUID librarianId;

	@Override
	public void runTest(ClientGameTestContext context) {
		// The server refuses to start without eula=true; agreeing to the Minecraft EULA is the builder's call.
		if (!Boolean.getBoolean("fairtrade.dedicatedServer")) {
			System.out.println("[fairtrade] dedicated server: SKIPPED, run with -Pfairtrade.acceptEula to agree to the Minecraft EULA and include it");
			return;
		}

		// A port of its own: a Minecraft server running on this computer (25565) doesn't stop the test.
		Properties properties = new Properties();
		properties.setProperty("server-port", String.valueOf(PORT));
		try (TestDedicatedServerContext server = context.worldBuilder().createServer(properties)) {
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
				this.shopOwners(context, server);
				System.out.println("[fairtrade] dedicated server: badge, board, laws screen, save, /fairtrade config and shop owners all went over the network");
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
		// The packets are what this checks: who may take a village's bell is OwnershipTest's.
		server.runOnServer(s -> ConfigManager.get().ownership.enabled = false);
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
			ConfigManager.get().ownership.enabled = true;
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

	/**
	 * A shop belongs to whoever placed its workstation. The player owns the bell (since the laws step): by default
	 * they may send villagers to another player's lectern in their village too; with village_owner_overrides_shops
	 * off only to their own.
	 */
	private void shopOwners(ClientGameTestContext context, TestDedicatedServerContext server) {
		BlockPos theirs = CENTER.offset(6, 0, 6);
		BlockPos mine = CENTER.offset(6, 0, -6);
		UUID villagerId = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			level.setBlockAndUpdate(theirs, Blocks.LECTERN.defaultBlockState());
			level.setBlockAndUpdate(mine, Blocks.LECTERN.defaultBlockState());
			JobSites.placed(level, theirs, UUID.randomUUID(), "Someone");
			JobSites.placed(level, mine, player(s).getUUID(), player(s).getScoreboardName());
			Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(villager != null, "villager not created");
			villager.snapTo(5.5, 200, 0.5);
			villager.setNoAi(true);
			level.addFreshEntity(villager);
			return villager.getUUID();
		});
		context.waitTicks(5);

		FairTradeConfig.Shops shops = ConfigManager.get().shops;
		shops.villageOwnerOverridesShops = false;
		try {
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				LedgerBinding.select(player, level, theirs);
				require(LedgerBinding.selected(player) == null, "another player's shop could be used with the override off");
				LedgerBinding.select(player, level, mine);
				LedgerBinding.bind(player, Arena.villager(s, villagerId));
				require(Arena.villager(s, villagerId).getBrain().getMemory(MemoryModuleType.JOB_SITE).map(site -> site.pos().equals(mine)).orElse(false),
					"the villager was not sent to the player's own lectern");
			});
		} finally {
			shops.villageOwnerOverridesShops = true;
		}

		server.runOnServer(s -> {
			LedgerBinding.select(player(s), s.overworld(), theirs);
			require(theirs.equals(LedgerBinding.selected(player(s))), "the bell's owner could not use another player's shop in their village");
		});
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
		server.runOnServer(s -> Laws.PERSONAL_SCHEDULE.set(Arena.villager(s, this.librarianId),
			new PersonalSchedule(theirs, Optional.of(UUID.randomUUID()), "Someone")));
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
			PersonalSchedule personal = Laws.PERSONAL_SCHEDULE.get(Arena.villager(s, this.librarianId));
			require(personal != null && personal.schedule().equals(theirs), "a forged save changed another player's schedule: " + personal);
		});
	}
}
