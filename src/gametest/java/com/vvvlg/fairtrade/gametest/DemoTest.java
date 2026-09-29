package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.command.DemoBuilder;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.ShopSignBlock;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.phys.AABB;

/** /fairtrade demo builds what its signs promise, and its villagers work by day and sleep at night. */
public class DemoTest implements FabricClientGameTest {
	private static final BlockPos ORIGIN = new BlockPos(0, 200, 0);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// The overview shot is taken from high up: no fall damage, or the dead player stops simulating the villagers.
			server.runCommand("gamemode creative @a");
			// Something to stand on: the command builds around the player, who would fall in the empty test world.
			server.runCommand("setblock 0 199 3 minecraft:stone");
			server.runCommand("tp @a 0.5 200 3.5 180 10");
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
			context.waitTicks(60);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(villagers(s).size() == 5, "demo spawned " + villagers(s).size() + " villagers, expected 5");
				this.expect(level, VillagerProfession.LIBRARIAN, 3, null);
				this.expect(level, VillagerProfession.TOOLSMITH, 2, null);
				this.expect(level, VillagerProfession.BUTCHER, 1, null);
				this.expect(level, VillagerProfession.CLERIC, -1, TraderState.CONFINED);
				this.expect(level, VillagerProfession.FLETCHER, -1, TraderState.IN_VEHICLE);
				require(MarketBoard.survey(level, ORIGIN.offset(DemoBuilder.BOARD), ConfigManager.get()).listings().size() == 5,
					"the demo board does not list all five traders");
			});
			// The villagers have their AI: at any moment one may be a few steps away, but it comes back to the counter.
			boolean atShop = false;
			for (int waited = 0; waited < 400 && !atShop; waited += 20) {
				context.waitTicks(20);
				atShop = server.computeOnServer(s -> this.state(s.overworld(), VillagerProfession.LIBRARIAN) == TraderState.AT_SHOP);
			}

			require(atShop, "the demo librarian never stood at its shop");
			context.takeScreenshot("fairtrade_demo_plaza");

			server.runCommand("tp @a -3.5 200 -7.5 115 8");
			// The sign looks every 1.5 s, and the librarian may be a step away just then: give it a few looks.
			BlockPos sign = ORIGIN.offset(DemoBuilder.LIBRARY_SIGN);
			boolean open = false;
			for (int waited = 0; waited < 200 && !open; waited += 20) {
				context.waitTicks(20);
				open = server.computeOnServer(s -> s.overworld().getBlockState(sign).getValue(ShopSignBlock.OPEN)
					&& s.overworld().getBlockState(sign.above()).getValue(RedstoneLampBlock.LIT));
			}

			require(open, "the library's shop sign is not OPEN with its lamp lit by day");
			context.takeScreenshot("fairtrade_demo_library");

			// Close-ups of the models: the sign from inside the library, the board from the plaza.
			server.runCommand("tp @a -9.5 200 -10.5 153 -20");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_shop_sign");
			server.runCommand("tp @a 1.8 200 -1.4 148 20");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_board");

			server.runCommand("tp @a 0.5 222 36.5 180 38");
			context.waitTicks(20);
			context.takeScreenshot("fairtrade_demo_overview");

			// Night: the three villagers that can walk should find the beds.
			server.runCommand("time set 13000");
			int sleeping = 0;
			for (int waited = 0; waited < 2400 && sleeping < 3; waited += 20) {
				context.waitTicks(20);
				sleeping = server.computeOnServer(s -> (int) villagers(s).stream().filter(Villager::isSleeping).count());
			}

			System.out.println("[fairtrade] demo: " + sleeping + " villagers asleep at night");
			server.runCommand("tp @a 0.5 201 16.5 0 35");
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_demo_night");
			require(sleeping >= 3, "only " + sleeping + " villagers went to bed");

			// Building it again in the same place replaces the villagers instead of adding five more.
			server.runCommand("time set 3000");
			server.runCommand("tp @a 0.5 200 3.5 180 10");
			context.waitTicks(10);
			server.runCommand("execute as @p at @p run fairtrade demo force");
			context.waitTicks(20);
			int count = server.computeOnServer(s -> villagers(s).size());
			require(count == 5, "building the demo twice left " + count + " villagers");
		}
	}

	/**
	 * @param tier   expected shop tier, or -1 to skip
	 * @param state  expected trading state, or null to skip
	 */
	private void expect(ServerLevel level, ResourceKey<VillagerProfession> profession, int tier, TraderState state) {
		Villager villager = villagers(level.getServer()).stream()
			.filter(v -> v.getVillagerData().profession().is(profession))
			.findFirst()
			.orElseThrow(() -> new AssertionError("no " + profession + " in the demo"));
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), true);
		int actualTier = inspection.shop() != null ? inspection.shop().tier() : 0;
		TraderState actualState = StateResolver.resolve(inspection.facts(), ConfigManager.get().pricingSettings()).primary();
		System.out.println(String.format(Locale.ROOT, "[fairtrade] demo: %s tier %d, %s", profession.identifier(), actualTier, actualState));
		require(tier < 0 || actualTier == tier, profession + " shop is tier " + actualTier + ", expected " + tier);
		require(state == null || actualState == state, profession + " is " + actualState + ", expected " + state);
	}

	private TraderState state(ServerLevel level, ResourceKey<VillagerProfession> profession) {
		Villager villager = villagers(level.getServer()).stream()
			.filter(v -> v.getVillagerData().profession().is(profession))
			.findFirst()
			.orElseThrow(() -> new AssertionError("no " + profession + " in the demo"));
		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, ConfigManager.get(), false);
		return StateResolver.resolve(inspection.facts(), ConfigManager.get().pricingSettings()).primary();
	}

	private static List<Villager> villagers(MinecraftServer server) {
		return server.overworld().getEntitiesOfClass(Villager.class, new AABB(ORIGIN).inflate(DemoBuilder.HALF + 8));
	}
}
