package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.BellPhase;
import com.vvvlg.fairtrade.market.BoardSignal;
import com.vvvlg.fairtrade.market.MarketMap;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.MapDecorations;
import net.minecraft.world.level.block.Blocks;

/**
 * The market board's map and the comparator signals: an empty map used on the board flags the village's two shops;
 * the board counts the shops open in the working day and none at night; the bell gives work by day and sleep at night.
 */
public class MarketExtrasTest implements FabricClientGameTest {
	private static final BlockPos BELL = new BlockPos(0, 200, 0);
	private static final BlockPos BOARD = BELL.offset(3, 0, 0);
	private static final List<BlockPos> LECTERNS = List.of(BELL.offset(-6, 0, 5), BELL.offset(6, 0, 5));
	/** Day times: 09:00, in the working hours, and 20:00, asleep (vanilla's schedule, as at a bell without laws). */
	private static final long MORNING = 3000;
	private static final long NIGHT = 14000;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 201 -8");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, BELL, 14, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(BOARD, FairTradeContent.marketBoard().defaultBlockState());
				LECTERNS.forEach(lectern -> level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState()));
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lectern : LECTERNS) {
					Villager librarian = Arena.spawnVillager(level, lectern.getX() + 0.5, lectern.getY(), lectern.getZ() - 1.5, VillagerProfession.LIBRARIAN, lectern,
						PoiTypes.LIBRARIAN, true);
					librarian.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				}
			});
			context.waitTicks(5);

			// The map: a flag on each of the two stalls, the legend in its tooltip, the empty map used up.
			server.runOnServer(s -> {
				ServerPlayer player = Arena.player(s);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.MAP, 2));
				require(MarketMap.make(player, BOARD, InteractionHand.MAIN_HAND, ConfigManager.get()), "no market map made");
				require(player.getMainHandItem().is(Items.MAP) && player.getMainHandItem().getCount() == 1, "the empty map wasn't used up: " + player.getMainHandItem());
				ItemStack map = ItemStack.EMPTY;
				for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
					if (player.getInventory().getItem(slot).is(Items.FILLED_MAP)) {
						map = player.getInventory().getItem(slot);
					}
				}

				require(!map.isEmpty(), "no market map in the inventory");
				MapDecorations flags = map.getOrDefault(DataComponents.MAP_DECORATIONS, MapDecorations.EMPTY);
				require(flags.decorations().size() == LECTERNS.size(), "the market map has " + flags.decorations().size() + " flags, not " + LECTERNS.size());
				require(map.getOrDefault(DataComponents.LORE, net.minecraft.world.item.component.ItemLore.EMPTY).lines().size() == 2,
					"the market map's legend: " + map.get(DataComponents.LORE));
				player.setItemInHand(InteractionHand.MAIN_HAND, map.copy());
			});
			// The map in hand, looked at from above the board: an icon on each stall.
			server.runCommand("tp @a 0 210 0 0 90");
			context.waitTicks(60);
			context.takeScreenshot("fairtrade_market_map");

			// The signals: by day the board counts both stalls open and the bell says work; at night none and sleep.
			server.runCommand("time set " + MORNING);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BoardSignal.recount(level, BOARD);
				int board = level.getBlockState(BOARD).getAnalogOutputSignal(level, BOARD, Direction.WEST);
				require(board == LECTERNS.size(), "the board's signal by day is " + board + ", not " + LECTERNS.size());
				int bell = level.getBlockState(BELL).getAnalogOutputSignal(level, BELL, Direction.WEST);
				require(level.getBlockState(BELL).hasAnalogOutputSignal() && bell == BellPhase.WORK, "the bell's signal by day is " + bell);
			});
			server.runCommand("time set " + NIGHT);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BoardSignal.recount(level, BOARD);
				int board = level.getBlockState(BOARD).getAnalogOutputSignal(level, BOARD, Direction.WEST);
				require(board == 0, "the board's signal at night is " + board);
				int bell = level.getBlockState(BELL).getAnalogOutputSignal(level, BELL, Direction.WEST);
				require(bell == BellPhase.SLEEP, "the bell's signal at night is " + bell);
			});
		}
	}
}
