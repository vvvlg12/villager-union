package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.market.MarketBoard;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;

/**
 * 200 working villagers in a trading hall under a bell's law, with shop signs and two market boards: measures the
 * mod's share of the server tick with {@link ModProfiler}. With -Dfairtrade.soakTicks=N it then keeps the world
 * running with the clock on for N more ticks (12000 = 10 minutes), for a check of the log.
 */
public class StressTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final int COLUMNS = 20;
	private static final int ROWS = 10;
	private static final int SPACING = 3;
	private static final BlockPos BELL = CENTER.offset(0, 0, -8);
	/** Budget for the mod with 200 villagers: 2.5 ms, 5% of a tick. */
	private static final double BUDGET_MS = 2.5;
	private static final int MEASURE_TICKS = 600;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode spectator @a");
			server.runCommand("tp @a 30.5 215 15.5 0 60");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER.offset(30, 0, 14), 40, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			context.waitTicks(40);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int column = 0; column < COLUMNS; column++) {
					for (int row = 0; row < ROWS; row++) {
						BlockPos lectern = CENTER.offset(column * SPACING, 0, row * SPACING);
						level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
						Villager villager = Arena.spawnVillager(level, lectern.getX() + 0.5, 200, lectern.getZ() + 1.5,
							VillagerProfession.LIBRARIAN, lectern, PoiTypes.LIBRARIAN, false);
						villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
					}
				}

				// Shop signs next to the first lecterns, market boards at both ends of the hall.
				for (int i = 0; i < 4; i++) {
					level.setBlockAndUpdate(CENTER.offset(i * SPACING + 1, 0, -1), Objects.requireNonNull(FairTradeContent.shopSign()).defaultBlockState());
				}

				for (BlockPos board : new BlockPos[] {CENTER.offset(-3, 0, 12), CENTER.offset(COLUMNS * SPACING + 1, 0, 12)}) {
					level.setBlockAndUpdate(board, Objects.requireNonNull(FairTradeContent.marketBoard()).defaultBlockState()
						.setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
				}

				// A long working day for everyone.
				Laws.setVillageLaws(level, BELL, new VillageLaws(new WorkSchedule(6, 6, 22, 0), Optional.empty(), ""));
			});
			server.runCommand("time set 4000");
			context.waitTicks(200);

			server.runOnServer(s -> ModProfiler.begin(MEASURE_TICKS, null));
			context.waitTicks(MEASURE_TICKS + 20);
			double[] result = server.computeOnServer(s -> {
				require(!ModProfiler.isRunning(), "the measurement did not finish");
				ModProfiler.report(s).forEach(line -> System.out.println("[fairtrade] perf: " + line.getString()));
				// A market board survey of all 200 traders, as when a player opens it.
				long started = System.nanoTime();
				int listed = MarketBoard.survey(s.overworld(), CENTER.offset(-3, 0, 12), ConfigManager.get()).listings().size();
				double surveyMs = (System.nanoTime() - started) / 1.0E6;
				System.out.println(String.format(Locale.ROOT, "[fairtrade] perf: board survey of %d traders took %.2f ms", listed, surveyMs));
				return new double[] {ModProfiler.totalMillisPerTick(), s.getAverageTickTimeNanos() / 1.0E6, surveyMs};
			});
			System.out.println(String.format(Locale.ROOT, "[fairtrade] perf: 200 villagers, mod %.3f ms/tick, server %.2f ms/tick", result[0], result[1]));
			require(result[0] < BUDGET_MS, String.format(Locale.ROOT, "the mod takes %.3f ms/tick with 200 villagers, budget %.1f", result[0], BUDGET_MS));

			int soak = Integer.getInteger("fairtrade.soakTicks", 0);
			if (soak > 0) {
				server.runCommand("gamerule advance_time true");
				server.runOnServer(s -> ModProfiler.begin(soak, null));
				context.waitTicks(soak + 20);
				server.runOnServer(s -> ModProfiler.report(s).forEach(line -> System.out.println("[fairtrade] soak: " + line.getString())));
				long collapsed = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(Villager.class, new AABB(CENTER).inflate(100))
					.stream().filter(v -> Laws.fatigue(v).collapsed()).count());
				System.out.println("[fairtrade] soak: " + soak + " ticks with the clock running, " + collapsed + " villagers collapsed");
			}
		}
	}
}
