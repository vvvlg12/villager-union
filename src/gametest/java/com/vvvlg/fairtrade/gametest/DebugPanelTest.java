package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.debug.DebugPanelScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.order.OrderState;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.trader.ConfinementCheck;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The operator's debug panel: its test village has a bell, villagers with work and beds and a golem; a grievance
 * brought to the threshold plans a rally, and skipping to it starts it; each scene is held against the player as the
 * real thing is; the clock moves on by the hour; an order is finished at once; the panel opens, runs a button's
 * command from the client and shows the answer, and doesn't open again once closed.
 */
public class DebugPanelTest implements FabricClientGameTest {
	private static final BlockPos BELL = new BlockPos(0, 200, 0);
	private static final String DEBUG = "execute as @p at @p run fairtrade debug ";

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			server.runCommand("setblock 0 199 5 minecraft:stone");
			server.runCommand("tp @a 0.5 200 5.5 180 20");
			context.waitTicks(20);

			server.runCommand(DEBUG + "scene village");
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(level.getBlockState(BELL).is(Blocks.BELL), "no bell where the test village should be");
				List<Villager> villagers = Union.villagersOf(level, BELL);
				require(villagers.size() == 5, "the test village has " + villagers.size() + " villagers of its bell, expected 5");
				long housed = villagers.stream().filter(v -> v.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE)
					&& v.getBrain().hasMemoryValue(MemoryModuleType.HOME)).count();
				require(housed == 4, housed + " of the test village's villagers have a workstation and a bed, expected 4");
				require(!level.getEntitiesOfClass(IronGolem.class, new AABB(BELL).inflate(16)).isEmpty(), "the test village has no golem");
			});
			context.takeScreenshot("fairtrade_debug_village");

			// To the threshold: the village plans a rally for tomorrow; skipping to it starts it.
			server.runCommand(DEBUG + "union threshold");
			waitFor(context, server, 60, s -> state(s).rally().isPresent(), "the threshold reached planned no rally");
			server.runOnServer(s -> require(!state(s).rally().orElseThrow().active(), "the rally started the day it was planned"));
			server.runCommand(DEBUG + "time rally");
			waitFor(context, server, 60, s -> state(s).activeRally().isPresent(), "skipping to the rally didn't start it");
			server.runOnServer(s -> {
				long today = LeisureMath.day(s.overworld().getOverworldClockTime());
				require(today == state(s).activeRally().orElseThrow().day(), "the rally started on day " + today + ", not the day it was planned");
			});
			server.runCommand(DEBUG + "union reset");
			server.runOnServer(s -> require(state(s).isEmpty(), "the union didn't forget everything: " + state(s)));

			// Each scene is held against the player as the real thing.
			int threshold = ConfigManager.get().rallies.threshold;
			ConfigManager.get().rallies.threshold = 1000;
			try {
				server.runCommand(DEBUG + "scene cage");
				server.runOnServer(s -> {
					UnionState.Grievance g = grievance(s);
					require(g.points() == ConfigManager.get().rallies.prisonerPoints && g.prisoners().size() == 1, "the cell wasn't held against the player: " + g);
					Villager prisoner = (Villager) s.overworld().getEntity(g.prisoners().getFirst());
					require(prisoner != null && ConfinementCheck.isConfined(prisoner, ConfigManager.get().detection.minFreeArea,
						ConfigManager.get().detection.floodFillLimit), "the villager locked up isn't confined");
				});
				server.runCommand(DEBUG + "scene boat");
				server.runOnServer(s -> {
					require(Union.villagersOf(s.overworld(), BELL).stream().anyMatch(Villager::isPassenger), "nobody sits in the boat");
					require(cause(s, UnionState.Cause.BOATS), "the boat wasn't held against the player");
				});
				server.runCommand(DEBUG + "scene hit");
				waitFor(context, server, 60, s -> cause(s, UnionState.Cause.HIT), "the blow wasn't held against the player");
				server.runCommand(DEBUG + "scene overwork");
				server.runOnServer(s -> require(cause(s, UnionState.Cause.OVERWORK), "the collapse wasn't held against the player"));
				server.runCommand(DEBUG + "scene bed");
				server.runOnServer(s -> require(cause(s, UnionState.Cause.HOMES) && !grievance(s).wrecked().isEmpty(),
					"the broken bed wasn't held against the player"));
				int before = server.computeOnServer(s -> Union.villagersOf(s.overworld(), BELL).size());
				server.runCommand(DEBUG + "scene kill");
				waitFor(context, server, 60, s -> cause(s, UnionState.Cause.KILLING), "the killing wasn't held against the player");
				int after = server.computeOnServer(s -> Union.villagersOf(s.overworld(), BELL).size());
				require(after == before - 1, "the killing left " + after + " villagers of " + before);
			} finally {
				ConfigManager.get().rallies.threshold = threshold;
			}

			// The clock by the hour, an order made at once.
			long clock = server.computeOnServer(s -> s.overworld().getOverworldClockTime());
			server.runCommand(DEBUG + "time hours 5");
			server.runOnServer(s -> require(s.overworld().getOverworldClockTime() == clock + 5000, "5 hours moved the clock by "
				+ (s.overworld().getOverworldClockTime() - clock)));
			UUID maker = server.computeOnServer(s -> {
				Villager villager = Union.villagersOf(s.overworld(), BELL).stream().filter(Laws::appliesTo).findFirst().orElseThrow();
				Orders.STATE.set(villager, OrderState.taken(7, player(s).getUUID(), 10, 10, 1_000_000));
				return villager.getUUID();
			});
			server.runCommand(DEBUG + "order finish");
			server.runOnServer(s -> {
				OrderState order = Orders.STATE.get((Villager) s.overworld().getEntity(maker));
				require(order != null && order.ready(), "the order wasn't finished: " + order);
			});

			// The panel: opens, runs a button's command from the client, shows the answer. The test world has no cheats:
			// the player is made an operator, as in a world with them.
			server.runOnServer(s -> s.getPlayerList().op(player(s).nameAndId()));
			context.waitTicks(5);
			server.runCommand("execute as @p run fairtrade debug");
			for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof DebugPanelScreen); waited += 2) {
				require(waited < 100, "the debug panel didn't open");
				context.waitTicks(2);
			}

			require(context.computeOnClient(mc -> ((DebugPanelScreen) mc.gui.screen()).data().status().size()) >= 2, "the panel shows no status");
			context.takeScreenshot("fairtrade_debug_panel_time");
			long now = server.computeOnServer(s -> s.overworld().getOverworldClockTime());
			context.runOnClient(mc -> mc.player.connection.sendCommand("fairtrade debug run fairtrade debug time hours 2"));
			waitFor(context, server, 60, s -> s.overworld().getOverworldClockTime() >= now + 2000, "the panel's button didn't move the clock");
			for (int waited = 0; context.computeOnClient(mc -> ((DebugPanelScreen) mc.gui.screen()).log().isEmpty()); waited += 2) {
				require(waited < 100, "the panel shows no answer");
				context.waitTicks(2);
			}

			context.takeScreenshot("fairtrade_debug_panel_answer");
			for (int tab = 1; tab < 4; tab++) {
				int index = tab;
				context.runOnClient(mc -> ((DebugPanelScreen) mc.gui.screen()).selectTab(index));
				context.waitTicks(2);
				context.takeScreenshot("fairtrade_debug_panel_tab" + tab);
			}

			// Closed, it stays closed: a refresh on its way only updates an open panel.
			context.runOnClient(mc -> mc.gui.setScreen(null));
			context.waitTicks(60);
			require(!context.computeOnClient(mc -> mc.gui.screen() instanceof DebugPanelScreen), "the debug panel opened again after it was closed");
			// The op list is shared by the run directory: later tests expect a player who isn't one.
			server.runOnServer(s -> s.getPlayerList().deop(player(s).nameAndId()));
		}
	}

	private static UnionState state(MinecraftServer server) {
		UnionState state = Union.at(server.overworld(), BELL);
		require(state != null, "no union at the test village's bell");
		return state;
	}

	private static UnionState.Grievance grievance(MinecraftServer server) {
		return state(server).grievance(player(server).getUUID());
	}

	private static boolean cause(MinecraftServer server, UnionState.Cause cause) {
		return grievance(server).causes().getOrDefault(cause, 0) > 0;
	}

	private static void waitFor(ClientGameTestContext context, TestServerContext server, int ticks, Predicate<MinecraftServer> done, String failure) {
		for (int waited = 0; !server.computeOnServer(done::test); waited += 5) {
			require(waited < ticks, failure);
			context.waitTicks(5);
		}
	}
}
