package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.ledger.LedgerBookScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.ShopHighlights;
import com.vvvlg.fairtrade.content.ShopSignBlock;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Phase 2 features in a real client: the ledger, the shop sign with redstone, and villagers staying at their shop. */
public class ShopFeaturesTest implements FabricClientGameTest {
	private static final BlockPos BASE = TradingScenariosTest.BASE;
	private static final BlockPos LECTERN = TradingScenariosTest.LECTERN;
	private static final BlockPos SIGN = BASE.offset(-1, 0, 1);
	/** The sign hangs under the lamp. */
	private static final BlockPos LAMP = SIGN.above();

	private static final BlockPos WORKSHOP = new BlockPos(60, 200, 0);
	private static final BlockPos SMITHING_TABLE = WORKSHOP.offset(0, 0, 1);
	private static final int SAMPLE_TICKS = 400;

	private UUID librarianId;
	private UUID toolsmithId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				TradingScenariosTest.buildShop(level);
				TradingScenariosTest.decorateShop(level);
			});
			context.waitTicks(5);
			server.runOnServer(s -> this.librarianId = TradingScenariosTest.spawnLibrarian(s.overworld()).getUUID());
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			server.runCommand("give @a fairtrade:ledger");
			context.waitTicks(20);

			this.ledger(context, server);
			this.shopSign(context, server);
			this.stayAtShop(context, server);
		}
	}

	/** Right-click with the ledger, through real client input, on the lectern and on the villager. */
	private void ledger(ClientGameTestContext context, TestServerContext server) {
		// From the west side, so the villager standing north of the lectern is not in the line of sight.
		server.runCommand("tp @a -1.5 200 1.5 -90 20");
		context.waitTicks(5);
		context.getInput().lookAt(LECTERN);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(15);
		context.takeScreenshot("fairtrade_ledger_lectern");
		server.runOnServer(s -> require(ShopHighlights.isActive(player(s)), "ledger on the lectern did not start a highlight"));

		// Wait for the highlight to run out, then use the ledger on the villager: report instead of trading.
		context.waitTicks(100);
		server.runCommand("tp @a 0.5 200 -2.5 0 0");
		context.waitTicks(5);
		context.getInput().lookAt(BASE.above());
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_ledger_villager");
		server.runOnServer(s -> {
			require(!(player(s).containerMenu instanceof MerchantMenu), "ledger on the villager opened the trading screen");
			require(ShopHighlights.isActive(player(s)), "ledger on the villager did not start a highlight");
		});
		// With the mod on the client the report is the villager's page in the book.
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof LedgerBookScreen), "ledger on the villager did not open the book");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(2);
	}

	/** OPEN with a redstone signal while the librarian is at the shop, CLOSED once it walks away. */
	private void shopSign(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(LAMP, Blocks.REDSTONE_LAMP.defaultBlockState()));
		server.runCommand("setblock -1 200 1 fairtrade:shop_sign[facing=north]");
		server.runCommand("tp @a -0.5 200 -2.5 0 10");
		context.waitTicks(ShopSignBlock.UPDATE_INTERVAL + 20);
		context.takeScreenshot("fairtrade_shop_sign_open");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockState sign = level.getBlockState(SIGN);
			require(sign.getBlock() instanceof ShopSignBlock, "shop sign was not placed: " + sign);
			require(sign.getValue(ShopSignBlock.OPEN), "shop sign should be OPEN while the librarian is at the shop");
			require(sign.getValue(ShopSignBlock.TIER) == 3, "shop sign tier " + sign.getValue(ShopSignBlock.TIER) + ", expected 3");
			require(sign.getAnalogOutputSignal(level, SIGN, Direction.NORTH) == 3, "comparator should read tier 3");
			require(level.getBlockState(LAMP).getValue(RedstoneLampBlock.LIT), "redstone lamp next to an OPEN sign is not lit");
			Arena.villager(s, this.librarianId).snapTo(-5.5, 200, 0.5);
			ShopRegistry.INSTANCE.clear();
		});

		context.waitTicks(ShopSignBlock.UPDATE_INTERVAL + 20);
		context.takeScreenshot("fairtrade_shop_sign_closed");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockState sign = level.getBlockState(SIGN);
			require(!sign.getValue(ShopSignBlock.OPEN), "shop sign should be CLOSED while the librarian is away");
			require(sign.getValue(ShopSignBlock.TIER) == 3, "the shop itself is still tier 3");
			require(!level.getBlockState(LAMP).getValue(RedstoneLampBlock.LIT), "redstone lamp is still lit next to a CLOSED sign");
			Arena.villager(s, this.librarianId).snapTo(0.5, 200, 0.5);

			// Nothing to hang from: the sign falls.
			level.setBlockAndUpdate(LAMP, Blocks.AIR.defaultBlockState());
			require(level.getBlockState(SIGN).isAir(), "the shop sign stays hanging in the air: " + level.getBlockState(SIGN));
		});
	}

	/**
	 * A toolsmith with AI starts 8 blocks from its smithing table during working hours. Measured with the
	 * behavior on and off; logged for the report, and with it on the toolsmith has to reach its shop.
	 */
	private void stayAtShop(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, WORKSHOP, 15, true);
			level.setBlockAndUpdate(SMITHING_TABLE, Blocks.SMITHING_TABLE.defaultBlockState());
			level.setBlockAndUpdate(WORKSHOP.offset(6, 0, 0), Blocks.BELL.defaultBlockState());
		});
		server.runCommand("tp @a 60.5 200 -6.5 0 30");
		context.waitTicks(10);
		server.runOnServer(s -> this.toolsmithId = Arena.spawnVillager(s.overworld(), WORKSHOP.getX() - 7.5, WORKSHOP.getY(), WORKSHOP.getZ() + 0.5,
			VillagerProfession.TOOLSMITH, SMITHING_TABLE, PoiTypes.TOOLSMITH, false).getUUID());

		double radius = ConfigManager.get().detection.atShopRadius;
		List<Double> withBehavior = this.sampleDistances(context, server);
		context.takeScreenshot("fairtrade_stay_at_shop");

		server.runOnServer(s -> {
			ConfigManager.get().features.stayAtShop = false;
			Arena.villager(s, this.toolsmithId).snapTo(WORKSHOP.getX() - 7.5, WORKSHOP.getY(), WORKSHOP.getZ() + 0.5);
		});
		List<Double> without = this.sampleDistances(context, server);
		server.runOnServer(s -> ConfigManager.get().features.stayAtShop = true);

		String report = String.format(Locale.ROOT,
			"stay_at_shop: with behavior back within %.0f blocks after %s ticks, min %.1f, within %d%% of the second half;"
				+ " without behavior back after %s ticks, min %.1f, within %d%%",
			radius, ticksToReturn(withBehavior, radius), min(withBehavior), withinPercent(withBehavior, radius),
			ticksToReturn(without, radius), min(without), withinPercent(without, radius));
		System.out.println("[fairtrade] " + report);
		require(min(withBehavior) <= radius, "toolsmith never came back to its shop: " + report);
	}

	private List<Double> sampleDistances(ClientGameTestContext context, TestServerContext server) {
		List<Double> distances = new ArrayList<>();
		for (int tick = 0; tick < SAMPLE_TICKS; tick += 10) {
			context.waitTicks(10);
			distances.add(server.computeOnServer(s -> {
				Villager villager = Arena.villager(s, this.toolsmithId);
				return villager.position().distanceTo(Vec3.atCenterOf(SMITHING_TABLE));
			}));
		}

		return distances;
	}

	/** Ticks until the first sample within the radius, "never" if the villager didn't come back. */
	private static String ticksToReturn(List<Double> values, double radius) {
		for (int i = 0; i < values.size(); i++) {
			if (values.get(i) <= radius) {
				return String.valueOf((i + 1) * 10);
			}
		}

		return "never";
	}

	private static double min(List<Double> values) {
		return values.stream().mapToDouble(Double::doubleValue).min().orElse(Double.NaN);
	}

	/** Share of samples within the radius over the second half of the run, once the villager had time to walk. */
	private static int withinPercent(List<Double> values, double radius) {
		List<Double> tail = values.subList(values.size() / 2, values.size());
		long within = tail.stream().filter(d -> d <= radius).count();
		return (int) Math.round(100.0 * within / tail.size());
	}
}
