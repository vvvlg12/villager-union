package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.DemandMath;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.market.Demand;
import com.vvvlg.fairtrade.market.MarketTrade;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.trader.TradeSession;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;

/**
 * Village demand: a farmer's bread costs more in a village where a lot of it was bought; buying past the free ones
 * raises it at once in the open trade; another village's bread stays at its price.
 */
public class DemandTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(3, 0, 3);
	private static final BlockPos OTHER_BELL = CENTER.offset(-6, 0, -6);
	private static final BlockPos STATION = CENTER.offset(0, 0, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 -2 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, false);
				level.setBlockAndUpdate(STATION, Blocks.COMPOSTER.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(OTHER_BELL, Blocks.BELL.defaultBlockState());
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() - 0.5, VillagerProfession.FARMER,
					STATION, PoiTypes.FARMER, true);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				id[0] = villager.getUUID();
			});
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager villager = Arena.villager(s, id[0]);
				int bread = -1;
				for (int i = 0; i < villager.getOffers().size(); i++) {
					if (Demand.isSale(villager.getOffers().get(i))) {
						bread = i;
						break;
					}
				}

				require(bread >= 0, "the farmer sells nothing: " + villager.getOffers().size() + " offers");
				MerchantOffer offer = villager.getOffers().get(bread);
				Identifier item = Demand.item(offer);
				long today = LeisureMath.day(level.getOverworldClockTime());

				MarketTrade calm = Markets.open(villager, level);
				require(calm != null && calm.price(bread) == 1.0, "bread costs more with no demand");

				// Ten more purchases today than the free ones: a rise of twenty percent, the cap.
				DemandMath.Settings settings = ConfigManager.get().demand.settings();
				Demand.set(level, BELL, item, new DemandMath.Demand(today, settings.freePerDay() + 10, settings.maxPercent()));
				MarketTrade busy = Markets.open(villager, level);
				require(busy != null && Math.abs(busy.price(bread) - (1.0 + settings.maxPercent() / 100.0)) < 1e-9, "bread price " + (busy == null ? -1 : busy.price(bread)));
				require(Demand.multiplier(level, OTHER_BELL, item) == 1.0, "another village's bread got dearer");

				// Bought past the free ones in an open trade: the price goes up at once.
				Demand.set(level, BELL, item, new DemandMath.Demand(today, settings.freePerDay(), 0.0));
				MarketTrade trade = Markets.open(villager, level);
				TradeSession session = new TradeSession(new TraderAssessment(TraderState.AT_SHOP, Set.of(), 1.0, false, 1, 1), 1.0, 1.0,
					FatigueMath.Level.RESTED, LeisureMath.Mood.FINE, List.of(), trade);
				int before = offer.getSpecialPriceDiff();
				Demand.bought(villager, level, player(s), session, trade, offer);
				require(trade.price(bread) > 1.0, "the open trade's bread kept its price: " + trade.price(bread));
				require(offer.getSpecialPriceDiff() >= before, "the bread got cheaper");
			});
		}
	}
}
