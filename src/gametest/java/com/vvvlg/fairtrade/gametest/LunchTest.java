package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.ShopSignBlock;
import com.vvvlg.fairtrade.content.ShopSignDay;
import com.vvvlg.fairtrade.content.ShopSigns;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.leisure.Lunch;
import com.vvvlg.fairtrade.market.Demand;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.order.OrderState;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.core.DemandMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.config.ConfigManager;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Lunch: under a day with a lunch hour, a librarian at noon goes to the campfire by its shop and eats bread there; the
 * break rests it; after the break the bread is gone. Village demand shows on the market's view.
 */
public class LunchTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(8, 0, 8);
	private static final BlockPos LECTERN = CENTER.offset(0, 0, 2);
	private static final BlockPos CAMPFIRE = CENTER.offset(5, 0, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 5.5 201 -2.5 0 35");
			// 12:00, the lunch hour.
			server.runCommand("time set 6000");
			context.waitTicks(5);
			UUID[] id = new UUID[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 12, false);
				level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
				level.setBlockAndUpdate(CAMPFIRE, Blocks.CAMPFIRE.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				Laws.setVillageLaws(level, BELL, new VillageLaws(WorkSchedule.LUNCH, Optional.of(player(s).getUUID()), player(s).getScoreboardName()));
				Villager librarian = Arena.spawnVillager(level, LECTERN.getX() + 0.5, LECTERN.getY(), LECTERN.getZ() - 0.5, VillagerProfession.LIBRARIAN,
					LECTERN, PoiTypes.LIBRARIAN, false);
				librarian.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				id[0] = librarian.getUUID();
			});

			int waited = 0;
			while (!server.computeOnServer(s -> Lunch.isBread(Arena.villager(s, id[0]).getItemBySlot(EquipmentSlot.MAINHAND))
				&& Arena.villager(s, id[0]).distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(CAMPFIRE)) < 16)) {
				require(waited < 20 * 30, "the librarian didn't go to eat at the campfire at noon");
				context.waitTicks(20);
				waited += 20;
			}

			server.runOnServer(s -> require(Laws.onBreak(Arena.villager(s, id[0]), s.overworld()), "noon under the lunch day is no break"));
			// The shop sign by the lectern shows the bread of a lunch break.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BlockPos sign = LECTERN.above(2);
				level.setBlockAndUpdate(sign, FairTradeContent.shopSign().defaultBlockState());
				ShopSignDay day = ShopSigns.refresh(level.getBlockState(sign), level, sign).getValue(ShopSignBlock.DAY);
				require(day == ShopSignDay.LUNCH, "the shop sign shows " + day + " in a lunch break");
			});
			singleplayer.getConnection().waitForChunksRender();
			context.takeScreenshot("fairtrade_lunch");

			// 13:00: back to work, the bread is gone.
			server.runCommand("time set 7000");
			context.waitTicks(40);
			server.runOnServer(s -> {
				Villager librarian = Arena.villager(s, id[0]);
				require(!Lunch.isBread(librarian.getItemBySlot(EquipmentSlot.MAINHAND)), "the librarian still holds its bread at work");
				require(!librarian.getItemBySlot(EquipmentSlot.MAINHAND).is(Items.BREAD), "a bread is left in its hand");
			});

			// An order taken but stuck (no shop to work at): the master trades at work hours instead of refusing everybody.
			server.runOnServer(s -> {
				s.overworld().setBlockAndUpdate(LECTERN, Blocks.AIR.defaultBlockState());
				Villager librarian = Arena.villager(s, id[0]);
				Orders.STATE.set(librarian, OrderState.taken(7, player(s).getUUID(), 10, 10, 1_000_000));
				require(Orders.inProgress(librarian) != null, "the order is not in progress");
				require(!Orders.busy(librarian, player(s)), "a master with a stuck order refuses to trade");
				Orders.STATE.remove(librarian);
			});

			// Demand: the board and the ledger see bread dearer here.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				DemandMath.Settings settings = ConfigManager.get().demand.settings();
				long today = LeisureMath.day(level.getOverworldClockTime());
				Demand.set(level, BELL, BuiltInRegistries.ITEM.getKey(Items.BREAD), new DemandMath.Demand(today, settings.freePerDay() + 3, 6.0));
				List<MarketView.Hot> hot = Demand.view(level, BELL);
				require(hot.size() == 1 && hot.getFirst().item().is(Items.BREAD) && hot.getFirst().percent() == 6 && hot.getFirst().days() >= 1,
					"the view of demand: " + hot);
			});
		}
	}
}
