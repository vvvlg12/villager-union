package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;
import com.vvvlg.fairtrade.union.Witnesses;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Witnesses: a workstation wrecked with the only villager about behind a wall counts for nothing; with the wall gone the
 * villager sees it, and it counts. A villager killed unseen counts half.
 */
public class WitnessTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 4400);
	private static final BlockPos BELL = CENTER.offset(0, 0, 6);
	/** The player stands south of the wall, the villagers north of it. */
	private static final int WALL_Z = 0;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0.5 200 4404.5 180 0");
			context.waitTicks(5);
			UUID[] id = new UUID[2];
			BlockPos[] station = new BlockPos[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				this.wall(level, true);
				// The farmer's composter on the player's side; the farmer and the mason behind the wall.
				station[0] = CENTER.offset(2, 0, 3);
				level.setBlockAndUpdate(station[0], Blocks.COMPOSTER.defaultBlockState());
				Villager farmer = Arena.spawnVillager(level, CENTER.getX() + 2.5, CENTER.getY(), CENTER.getZ() - 4.5, VillagerProfession.FARMER, station[0],
					PoiTypes.FARMER, true);
				BlockPos stonecutter = CENTER.offset(-3, 0, -6);
				level.setBlockAndUpdate(stonecutter, Blocks.STONECUTTER.defaultBlockState());
				Villager mason = Arena.spawnVillager(level, CENTER.getX() - 2.5, CENTER.getY(), CENTER.getZ() - 4.5, VillagerProfession.MASON, stonecutter,
					PoiTypes.MASON, true);
				for (Villager villager : new Villager[] {farmer, mason}) {
					villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				}

				id[0] = farmer.getUUID();
				id[1] = mason.getUUID();
			});
			// Again, now the floor is there.
			server.runCommand("tp @a 0.5 200 4404.5 180 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				require(Witnesses.witness(level, BELL, player, station[0], null, null) == null, "a villager behind a wall saw the player");

				// The composter broken unseen: nothing held against the player.
				BlockState composter = level.getBlockState(station[0]);
				Union.onBlockBroken(player, level, station[0], composter);
				require(this.points(level, player) == 0, "a home wrecked unseen was held against the player: " + this.points(level, player));

				// The wall gone: the farmer sees the composter broken, and it counts.
				this.wall(level, false);
				require(Witnesses.witness(level, BELL, player, station[0], null, null) != null, "nobody saw with the wall gone: " + Union.villagersOf(level, BELL).stream()
					.map(v -> v.blockPosition() + " sees " + v.hasLineOfSight(player) + " at " + v.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(station[0]))).toList()
					+ " player at " + player.blockPosition());
				Union.onBlockBroken(player, level, station[0], composter);
				require(this.points(level, player) == config.rallies.homePoints, "a home wrecked in sight counts " + this.points(level, player));
				Union.forgive(level, BELL, player.getUUID());

				// The wall back: the mason killed unseen counts half.
				this.wall(level, true);
				Villager mason = Arena.villager(s, id[1]);
				mason.hurtServer(level, level.damageSources().playerAttack(player), 1000.0F);
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				int expected = Witnesses.killingPoints(config.rallies.killingPoints, false, config.witness.unseenKillShare);
				require(expected < config.rallies.killingPoints, "an unseen killing isn't less: " + expected);
				require(this.points(s.overworld(), player(s)) == expected, "an unseen killing counts " + this.points(s.overworld(), player(s)) + ", not " + expected);
			});
		}
	}

	private int points(ServerLevel level, ServerPlayer player) {
		UnionState state = Union.at(level, BELL);
		return state != null ? state.grievance(player.getUUID()).points() : 0;
	}

	/** A stone wall across the arena, three high, or air. */
	private void wall(ServerLevel level, boolean up) {
		for (int x = -8; x <= 8; x++) {
			for (int y = 0; y < 3; y++) {
				level.setBlockAndUpdate(CENTER.offset(x, y, WALL_Z), up ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState());
			}
		}
	}
}
