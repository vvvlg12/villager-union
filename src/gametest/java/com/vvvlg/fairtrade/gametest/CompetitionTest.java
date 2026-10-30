package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.trader.Competition;
import com.vvvlg.fairtrade.trader.TradeController;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;

/**
 * Shop competition: three librarians' stalls at one bell bring each other's prices down, 3% a rival; a librarian locked
 * in a glass cage is no rival, nor is a butcher; with the setting off nobody gets the discount.
 */
public class CompetitionTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER;
	private static final List<BlockPos> LECTERNS = List.of(CENTER.offset(-8, 0, 6), CENTER.offset(0, 0, 8), CENTER.offset(8, 0, 6));
	private static final BlockPos SMOKER = CENTER.offset(0, 0, -8);

	private final List<UUID> librarians = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 201 -14");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 16, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				for (BlockPos lectern : LECTERNS) {
					level.setBlockAndUpdate(lectern, Blocks.LECTERN.defaultBlockState());
				}

				level.setBlockAndUpdate(SMOKER, Blocks.SMOKER.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos lectern : LECTERNS) {
					Villager librarian = Arena.spawnVillager(level, lectern.getX() + 0.5, lectern.getY(), lectern.getZ() - 1.5,
						VillagerProfession.LIBRARIAN, lectern, PoiTypes.LIBRARIAN, true);
					librarian.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
					this.librarians.add(librarian.getUUID());
				}

				Villager butcher = Arena.spawnVillager(level, SMOKER.getX() + 0.5, SMOKER.getY(), SMOKER.getZ() + 1.5,
					VillagerProfession.BUTCHER, SMOKER, PoiTypes.BUTCHER, true);
				butcher.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
			});
			context.waitTicks(5);

			// All three at work at their stalls: two rivals each, 6% off; the butcher is of another trade.
			server.runOnServer(s -> {
				Competition.clear();
				for (UUID id : this.librarians) {
					Villager librarian = Arena.villager(s, id);
					require(this.atShop(librarian, s.overworld()), "librarian " + id + " is not at its stall");
					this.expect(librarian, s.overworld(), 2, 0.94);
				}
			});

			// One locked in a glass cage: no longer a rival, so the other two are each other's only one.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager caged = Arena.villager(s, this.librarians.getLast());
				BlockPos at = caged.blockPosition();
				for (int x = -1; x <= 1; x++) {
					for (int z = -1; z <= 1; z++) {
						for (int y = 0; y <= 2; y++) {
							if (x != 0 || z != 0 || y == 2) {
								level.setBlockAndUpdate(at.offset(x, y, z), Blocks.GLASS.defaultBlockState());
							}
						}
					}
				}
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				Competition.clear();
				this.expect(Arena.villager(s, this.librarians.getFirst()), s.overworld(), 1, 0.97);
			});

			// The setting off: no rivals, no discount.
			server.runOnServer(s -> {
				FairTradeConfig.Shops shops = ConfigManager.get().shops;
				shops.competition = false;
				try {
					Competition.clear();
					this.expect(Arena.villager(s, this.librarians.getFirst()), s.overworld(), 0, 1.0);
				} finally {
					shops.competition = true;
					Competition.clear();
				}
			});
		}
	}

	private boolean atShop(Villager villager, ServerLevel level) {
		FairTradeConfig config = ConfigManager.get();
		return StateResolver.resolve(TraderInspector.inspect(villager, level, config, true).facts(), config.pricingSettings()).atShop();
	}

	private void expect(Villager villager, ServerLevel level, int rivals, double multiplier) {
		FairTradeConfig config = ConfigManager.get();
		TraderAssessment assessment = StateResolver.resolve(TraderInspector.inspect(villager, level, config, false).facts(), config.pricingSettings());
		int counted = Competition.rivals(villager, level, config);
		require(counted == rivals, "expected " + rivals + " rivals, counted " + counted);
		double price = TradeController.competitionMultiplier(villager, level, assessment, config);
		require(Math.abs(price - multiplier) < 1e-9, "expected the rivals' price " + multiplier + ", got " + price);
	}
}
