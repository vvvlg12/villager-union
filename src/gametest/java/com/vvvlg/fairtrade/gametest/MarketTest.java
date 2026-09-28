package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.market.VillageMarket;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TradeSession;

import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;

/**
 * The village market: the warehouse at the bell prices what a villager buys by how long its stock lasts, stops the
 * sale once full (also in the middle of a trade), empties day by day, picks the day's needs and shows on the board.
 */
public class MarketTest implements FabricClientGameTest {
	private static final BlockPos BASE = new BlockPos(0, 200, 0);
	private static final BlockPos LECTERN = BASE.offset(0, 0, 1);
	private static final BlockPos BELL = BASE.offset(6, 0, 0);
	private static final BlockPos BOARD = BASE.offset(-3, 0, -3);
	private static final Identifier STICK = BuiltInRegistries.ITEM.getKey(Items.STICK);
	private static final Identifier STRING = BuiltInRegistries.ITEM.getKey(Items.STRING);
	private static final Identifier FEATHER = BuiltInRegistries.ITEM.getKey(Items.FEATHER);
	private static final int STICKS = 0;
	private static final int STRINGS = 1;
	private static final int FEATHERS = 2;
	private static final int ARROWS = 3;

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig.Market config = ConfigManager.get().market;
		int needsPerDay = config.needsPerDay;
		// Needs make every price a little lower; they get their own check at the end.
		config.needsPerDay = 0;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, BASE, 10, false);
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			context.waitTicks(5);
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			context.waitTicks(20);
			server.runOnServer(s -> this.villagerId = spawnTrader(s.overworld()).getUUID());
			context.waitTicks(5);

			this.prices(context, server);
			this.full(context, server);
			this.fillsUpMidTrade(context, server);
			this.priceFollowsMidTrade(context, server);
			this.nextDay(context, server);
			config.needsPerDay = needsPerDay;
			this.needs(context, server);
			this.board(context, server);
			this.noBell(context, server);
		} finally {
			config.needsPerDay = needsPerDay;
		}
	}

	/** Short of sticks: fewer per emerald. Plenty of string: more. Feathers as usual, and arrows are no purchase. */
	private void prices(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Markets.setDays(s.overworld(), BELL, STICK, 0.5);
			Markets.setDays(s.overworld(), BELL, STRING, 4.0);
			Markets.setDays(s.overworld(), BELL, FEATHER, 2.0);
		});
		this.open(context, server);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(session(villager).market() != null, "no market in a village with a bell");
			requireCost(villager, STICKS, 0.8, "sticks in deficit");
			requireCost(villager, STRINGS, 1.5, "string in surplus");
			requireCost(villager, FEATHERS, 1.0, "feathers");
			requireCost(villager, ARROWS, 1.0, "arrows");
			this.close(s);
		});
	}

	/** A full warehouse: the villager buys no sticks, only for this trade, and says why. */
	private void full(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Markets.setDays(s.overworld(), BELL, STICK, 5.0));
		this.open(context, server);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(villager.getOffers().get(STICKS).isOutOfStock(), "sticks are bought with the warehouse full");
			require(!villager.getOffers().get(STRINGS).isOutOfStock(), "string is sold out with only sticks full");
			require(villager.hasAttached(Laws.CONFUSED_OFFERS), "the hidden offer is not saved for a crash");
			require(TradeController.hasMixedUpOffers(villager), "a restock could open the full offer mid-trade");
			this.close(s);
			require(!villager.getOffers().get(STICKS).isOutOfStock(), "the offer stayed sold out after the trade");
		});
	}

	/** The sale that fills the warehouse stops the next one at once, and the client sees it. */
	private void fillsUpMidTrade(ClientGameTestContext context, TestServerContext server) {
		long[] before = new long[2];
		server.runOnServer(s -> {
			Markets.setDays(s.overworld(), BELL, STICK, 4.9);
			VillageMarket market = Markets.at(s.overworld(), BELL);
			before[0] = market.goods().get(STICK).stock();
			before[1] = market.emeraldsPaid();
		});
		this.open(context, server);
		int[] paid = new int[1];
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			MerchantOffer sticks = villager.getOffers().get(STICKS);
			paid[0] = sticks.getCostA().getCount();
			villager.notifyTrade(sticks);
			VillageMarket market = Markets.at(s.overworld(), BELL);
			require(market.goods().get(STICK).stock() == before[0] + paid[0],
				"the warehouse got " + (market.goods().get(STICK).stock() - before[0]) + " sticks, expected " + paid[0]);
			require(market.emeraldsPaid() == before[1] + 1, "the emeralds paid were not counted");
			require(sticks.isOutOfStock(), "the villager keeps buying sticks after the warehouse filled up");
		});
		context.waitTicks(5);
		Boolean shown = context.computeOnClient(mc -> mc.player.containerMenu instanceof MerchantMenu menu
			? menu.getOffers().get(STICKS).isOutOfStock() : null);
		require(Boolean.TRUE.equals(shown), "the client still offers to sell sticks: " + shown);
		context.takeScreenshot("fairtrade_market_full");
		server.runOnServer(s -> {
			this.close(s);
			MerchantOffer sticks = this.villager(s).getOffers().get(STICKS);
			require(!sticks.isOutOfStock() && sticks.getUses() == 1, "the offer was not put back with its real uses: " + sticks.getUses());
			sticks.resetUses();
		});
	}

	/** A sale that turns normal stock into a surplus raises the price for the next one, on the client too. */
	private void priceFollowsMidTrade(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Markets.setDays(s.overworld(), BELL, STICK, 3.0));
		this.open(context, server);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			requireCost(villager, STICKS, 1.0, "sticks at three days");
			villager.notifyTrade(villager.getOffers().get(STICKS));
			// 96 + 32 sticks last four days: halfway from surplus to full.
			requireCost(villager, STICKS, 1.5, "sticks after the sale");
		});
		context.waitTicks(5);
		int expected = server.computeOnServer(s -> this.villager(s).getOffers().get(STICKS).getCostA().getCount());
		Integer shown = context.computeOnClient(mc -> mc.player.containerMenu instanceof MerchantMenu menu
			? menu.getOffers().get(STICKS).getCostA().getCount() : null);
		require(shown != null && shown == expected, "the client shows " + shown + " sticks, expected " + expected);
		server.runOnServer(s -> {
			this.close(s);
			this.villager(s).getOffers().get(STICKS).resetUses();
		});
	}

	/** The village uses a day's worth overnight: one trade of each good for a village of one. */
	private void nextDay(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> Markets.setDays(s.overworld(), BELL, STICK, 4.0));
		server.runCommand("time add 24000");
		context.waitTicks(2);
		server.runOnServer(s -> {
			VillageMarket market = Markets.at(s.overworld(), BELL);
			require(market.villagers() == 1, "counted " + market.villagers() + " villagers at the bell, expected 1");
			require(market.goods().get(STICK).stock() == 96, "a day used " + (128 - market.goods().get(STICK).stock()) + " sticks, expected 32");
		});
	}

	/** Tomorrow the village needs what runs out first, and pays better for it. */
	private void needs(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Markets.setDays(s.overworld(), BELL, STICK, 2.5);
			Markets.setDays(s.overworld(), BELL, STRING, 0.5);
			Markets.setDays(s.overworld(), BELL, FEATHER, 1.5);
		});
		server.runCommand("time add 24000");
		context.waitTicks(2);
		server.runOnServer(s -> {
			List<Identifier> needs = Markets.at(s.overworld(), BELL).needs();
			require(needs.equals(List.of(STRING, FEATHER)), "the village needs " + needs + ", expected string and feathers");
		});
		this.open(context, server);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			requireCost(villager, STRINGS, 0.8 * 0.9, "string: short and needed");
			requireCost(villager, FEATHERS, 0.8 * 0.9, "feathers: short and needed");
			requireCost(villager, STICKS, 1.0, "sticks");
			this.close(s);
		});
	}

	/** The market board shows the warehouse: today's needs first. */
	private void board(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("setblock " + BOARD.getX() + " " + BOARD.getY() + " " + BOARD.getZ() + " fairtrade:market_board[facing=north]");
		server.runCommand("tp @a -2.5 200 -6.5 0 20");
		context.waitTicks(10);
		context.getInput().lookAt(BOARD);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_market_board_warehouse");
		MarketView market = context.computeOnClient(mc -> mc.gui.screen() instanceof MarketBoardScreen screen ? screen.market().orElse(null) : null);
		require(market != null, "the board shows no warehouse");
		List<String> needs = market.needs().stream().map(good -> BuiltInRegistries.ITEM.getKey(good.item().getItem()).toString()).toList();
		require(needs.equals(List.of(STRING.toString(), FEATHER.toString())), "the board shows the needs " + needs);
		require(market.goods().size() == 3, "the board shows " + market.goods().size() + " goods, expected 3");
		context.runOnClient(mc -> mc.gui.setScreen(null));
		server.runCommand("tp @a 0.5 200 -2.5 0 0");
		context.waitTicks(5);
	}

	/** No bell, no market: prices are the usual ones. */
	private void noBell(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(BELL, Blocks.AIR.defaultBlockState()));
		context.waitTicks(5);
		this.open(context, server);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(session(villager).market() == null, "a market without a bell");
			requireCost(villager, STRINGS, 1.0, "string without a market");
			this.close(s);
		});
	}

	private void open(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> this.villager(s).mobInteract(player(s), InteractionHand.MAIN_HAND));
		context.waitTicks(5);
		server.runOnServer(s -> require(player(s).containerMenu instanceof MerchantMenu, "the trading screen did not open"));
	}

	private void close(MinecraftServer server) {
		Villager villager = this.villager(server);
		player(server).closeContainer();
		require(villager.getTradingPlayer() == null, "the trade did not end");
		for (MerchantOffer offer : villager.getOffers()) {
			require(offer.getSpecialPriceDiff() == 0, "a price change was left behind: " + offer.getSpecialPriceDiff());
		}
	}

	/** A librarian that knows the bell as its meeting point, buying sticks, string and feathers and selling arrows. */
	private static Villager spawnTrader(ServerLevel level) {
		Villager villager = Arena.spawnVillager(level, BASE.getX() + 0.5, BASE.getY(), BASE.getZ() + 0.5,
			VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, true);
		MerchantOffers offers = new MerchantOffers();
		// No experience: a level-up would add offers of its own.
		offers.add(new MerchantOffer(new ItemCost(Items.STICK, 32), new ItemStack(Items.EMERALD), 16, 0, 0.05F));
		offers.add(new MerchantOffer(new ItemCost(Items.STRING, 14), new ItemStack(Items.EMERALD), 16, 0, 0.05F));
		offers.add(new MerchantOffer(new ItemCost(Items.FEATHER, 24), new ItemStack(Items.EMERALD), 16, 0, 0.05F));
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 1), new ItemStack(Items.ARROW, 16), 12, 0, 0.05F));
		villager.setOffers(offers);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager;
	}

	private static TradeSession session(Villager villager) {
		TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
		require(session != null, "no trade session");
		return session;
	}

	/** The offer costs its base price changed by the trade's own multiplier and this market price. */
	private static void requireCost(Villager villager, int index, double marketPrice, String what) {
		MerchantOffer offer = villager.getOffers().get(index);
		FairTradeConfig.Pricing pricing = ConfigManager.get().pricing;
		double multiplier = TradeController.totalMultiplier(session(villager).multiplier(), marketPrice, pricing);
		int base = offer.getBaseCostA().getCount();
		int expected = Mth.clamp(base + PriceMath.delta(base, multiplier), 1, offer.getBaseCostA().getMaxStackSize());
		int cost = offer.getCostA().getCount();
		require(cost == expected, what + ": costs " + cost + ", expected " + expected);
	}

	private Villager villager(MinecraftServer server) {
		return Arena.villager(server, this.villagerId);
	}
}
