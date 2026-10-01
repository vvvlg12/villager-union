package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.command.DemoBuilder;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.ShopSignBlock;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.crafting.Crafting;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * /fairtrade demo builds what its signs promise: a store (tier 3) for every profession whose villager is always at
 * work and finds every station of its trade there, the butcher's smoker burning and closed to players while it
 * smokes, a confined cleric and a fletcher in a boat. Its villagers work by day and sleep at night.
 */
public class DemoTest implements FabricClientGameTest {
	private static final BlockPos ORIGIN = new BlockPos(0, 200, 0);
	/** The workshops' villagers, then the cell's cleric and the boat's fletcher. */
	private static final int VILLAGERS = 15;

	@Override
	public void runTest(ClientGameTestContext context) {
		double storeMinutes = ConfigManager.get().crafting.storeMinutes;
		// Short jobs, so a round gets to the butcher's smoker soon.
		ConfigManager.get().crafting.storeMinutes = 0.5;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// The overview shot is taken from high up: no fall damage, or the dead player stops simulating the villagers.
			server.runCommand("gamemode creative @a");
			// Something to stand on: the command builds around the player, who would fall in the empty test world.
			server.runCommand("setblock 0 199 3 minecraft:stone");
			server.runCommand("tp @a 0.5 200 3.5 0 10");
			context.waitTicks(20);
			// Something in the way: the demo refuses and destroys nothing.
			server.runCommand("setblock 5 200 -5 minecraft:chest");
			server.runCommand("execute as @p at @p run fairtrade demo");
			context.waitTicks(10);
			server.runOnServer(s -> {
				require(!s.overworld().getBlockState(ORIGIN).is(Blocks.BELL), "the demo was built over a chest without force");
				require(s.overworld().getBlockState(new BlockPos(5, 200, -5)).is(Blocks.CHEST), "the refused demo destroyed the chest");
			});
			server.runCommand("execute as @p at @p run fairtrade demo force");
			// The player stands in the street, out of the bell's way.
			server.runCommand("tp @a 1.5 200 2.5 0 10");
			context.waitTicks(60);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(villagers(s).size() == VILLAGERS, "demo spawned " + villagers(s).size() + " villagers, expected " + VILLAGERS);
				for (DemoBuilder.Placed placed : DemoBuilder.workshops(ORIGIN)) {
					Villager villager = this.at(s, placed.frame().origin());
					int tier = tier(level, villager);
					require(tier == 3, placed.workshop().id() + "'s workshop is tier " + tier + ", missing: " + missing(level, villager));
				}

				require(this.state(level, this.byJobSite(s, ORIGIN.offset(DemoBuilder.CELL))) == TraderState.CONFINED, "the cell's cleric is not confined");
				require(this.state(level, this.byJobSite(s, ORIGIN.offset(DemoBuilder.BOAT).offset(0, 0, 2))) == TraderState.IN_VEHICLE,
					"the boat's fletcher is not in a vehicle");
				int listings = MarketBoard.survey(level, ORIGIN.offset(DemoBuilder.BOARD), ConfigManager.get()).listings().size();
				require(listings == VILLAGERS, "the demo board lists " + listings + " traders, expected " + VILLAGERS);
			});

			// Every workshop's villager goes round its stations, and finds all of them.
			List<String> idle = List.of();
			for (int waited = 0; waited < 400; waited += 20) {
				context.waitTicks(20);
				idle = server.computeOnServer(this::notAtWorkYet);
				if (idle.isEmpty()) {
					break;
				}
			}

			require(idle.isEmpty(), "not every demo villager goes round all its stations: " + idle);
			context.takeScreenshot("fairtrade_demo_street");

			// The butcher at its smoker: the smoker burns, and a player can't open it meanwhile.
			BlockPos smoker = DemoBuilder.workshops(ORIGIN).stream().filter(placed -> placed.workshop().id().equals("butcher")).findFirst().orElseThrow()
				.frame().origin();
			boolean smoking = false;
			for (int waited = 0; waited < 900 && !smoking; waited += 5) {
				context.waitTicks(5);
				smoking = server.computeOnServer(s -> smoker.equals(WorkRoutine.station(this.at(s, smoker))));
			}

			require(smoking, "the butcher never got to its smoker");
			server.runOnServer(s -> {
				require(s.overworld().getBlockState(smoker).getValue(BlockStateProperties.LIT), "the butcher's smoker doesn't burn while it smokes the meat");
				InteractionResult used = WorkRoutine.onUseBlock(Arena.player(s), s.overworld(), InteractionHand.MAIN_HAND,
					new BlockHitResult(Vec3.atCenterOf(smoker), Direction.UP, smoker, false));
				require(used == InteractionResult.FAIL, "a player could open the smoker the butcher works at");
			});
			server.runCommand("tp @a " + (smoker.getX() + 0.5) + " 200 " + (smoker.getZ() + 4.5) + " 180 15");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_butcher");

			// The library's shop sign is OPEN, its lamp lit.
			BlockPos sign = ORIGIN.offset(DemoBuilder.LIBRARY_SIGN);
			boolean open = false;
			for (int waited = 0; waited < 200 && !open; waited += 20) {
				context.waitTicks(20);
				open = server.computeOnServer(s -> s.overworld().getBlockState(sign).getValue(ShopSignBlock.OPEN)
					&& s.overworld().getBlockState(sign.above()).getValue(RedstoneLampBlock.LIT));
			}

			require(open, "the library's shop sign is not OPEN with its lamp lit by day");
			server.runCommand("tp @a " + (DemoBuilder.LIBRARY.getX() + 0.5) + " 200 " + (DemoBuilder.LIBRARY.getZ() - 4.5) + " 0 10");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_library");
			server.runCommand("tp @a -33.5 200 -1.5 180 10");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_weaponsmith");
			server.runCommand("tp @a 1.8 200 3.4 0 20");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_plaza");

			server.runCommand("tp @a 0.5 228 30.5 180 40");
			context.waitTicks(20);
			context.takeScreenshot("fairtrade_demo_overview");

			// Night: the workshops' villagers find their beds.
			server.runCommand("time set 13000");
			int sleeping = 0;
			for (int waited = 0; waited < 2400 && sleeping < 6; waited += 20) {
				context.waitTicks(20);
				sleeping = server.computeOnServer(s -> (int) villagers(s).stream().filter(Villager::isSleeping).count());
			}

			System.out.println("[fairtrade] demo: " + sleeping + " villagers asleep at night");
			require(sleeping >= 6, "only " + sleeping + " villagers went to bed");

			// Building it again in the same place replaces the villagers instead of adding more.
			server.runCommand("time set 3000");
			server.runCommand("tp @a 0.5 200 3.5 0 10");
			context.waitTicks(10);
			server.runCommand("execute as @p at @p run fairtrade demo force");
			context.waitTicks(20);
			int count = server.computeOnServer(s -> villagers(s).size());
			require(count == VILLAGERS, "building the demo twice left " + count + " villagers");
		} finally {
			ConfigManager.get().crafting.storeMinutes = storeMinutes;
		}
	}

	/** The workshops whose villager isn't going round all the stations of its trade yet, and what it has. */
	private List<String> notAtWorkYet(MinecraftServer server) {
		List<String> idle = new ArrayList<>();
		for (DemoBuilder.Placed placed : DemoBuilder.workshops(ORIGIN)) {
			Villager villager = this.at(server, placed.frame().origin());
			WorkRoutine.AtWork atWork = WorkRoutine.atWorkOf(villager);
			if (atWork == null || atWork.planned() < atWork.steps()) {
				idle.add(placed.workshop().id() + (atWork == null ? " idle" : " " + atWork.planned() + "/" + atWork.steps()) + ", making "
					+ Crafting.jobs(villager) + " of " + villager.getOffers().stream().map(offer -> offer.getResult().getItem() + (offer.isOutOfStock() ? " (sold out)" : ""))
					.collect(Collectors.joining(", ")) + ", tier " + tier((ServerLevel) villager.level(), villager));
			}
		}

		return idle;
	}

	private static int tier(ServerLevel level, Villager villager) {
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), true);
		return inspection.shop() != null ? inspection.shop().tier() : 0;
	}

	/** What the villager's shop lacks: the conditions that failed. */
	private static String missing(ServerLevel level, Villager villager) {
		ShopEvaluation shop = TraderInspector.inspect(villager, level, ConfigManager.get(), true).shop();
		if (shop == null) {
			return "no shop";
		}

		List<ShopEvaluation.Report> reports = new ArrayList<>(shop.required());
		reports.addAll(shop.scored());
		return reports.stream().filter(report -> !report.passed())
			.map(report -> report.condition().describe().getString() + (report.requiredFor() > 0 ? " (must)" : "")
				+ Optional.ofNullable(report.detail()).map(detail -> " " + detail.getString()).orElse(""))
			.collect(Collectors.joining("; "));
	}

	private TraderState state(ServerLevel level, Villager villager) {
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), true);
		TraderState state = StateResolver.resolve(inspection.facts(), ConfigManager.get().pricingSettings()).primary();
		System.out.println(String.format(Locale.ROOT, "[fairtrade] demo: %s %s", villager.getVillagerData().profession().getRegisteredName(), state));
		return state;
	}

	/** The villager whose job site is the workshop's workstation. */
	private Villager at(MinecraftServer server, BlockPos workstation) {
		return this.byJobSite(server, workstation);
	}

	private Villager byJobSite(MinecraftServer server, BlockPos jobSite) {
		return villagers(server).stream()
			.filter(v -> v.getBrain().getMemory(MemoryModuleType.JOB_SITE)
				.map(site -> site.pos().equals(jobSite)).orElse(false))
			.findFirst()
			.orElseThrow(() -> new AssertionError("no demo villager works at " + jobSite + "; the villagers: " + villagers(server).stream()
				.map(v -> v.getVillagerData().profession().getRegisteredName() + " at " + v.blockPosition() + " site "
					+ v.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(site -> site.pos().toShortString()).orElse("none"))
				.collect(Collectors.joining(", "))));
	}

	private static List<Villager> villagers(MinecraftServer server) {
		return server.overworld().getEntitiesOfClass(Villager.class, DemoBuilder.area(ORIGIN).inflate(8));
	}
}
