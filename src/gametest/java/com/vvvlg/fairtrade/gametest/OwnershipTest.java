package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.OwnershipMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.BellProtection;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.trust.Elders;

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
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * Taking a village's bell, with the server's rule (ownership.solo FULL): a stranger may neither save the laws of a free
 * village bell nor break it; One of us with trust enough may, once the elder is by the bell, and then owns it. A bell
 * with no villagers is the founder's at once. Cheats in a world of one pass nothing; creative may still take a bell
 * down. A bell command pointed at the block above the bell finds the bell.
 */
public class OwnershipTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 3800);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);
	/** A bell nobody meets at, far enough not to be the village's. */
	private static final BlockPos LONE_BELL = CENTER.offset(-7, 0, -7);
	private static final WorkSchedule LAW = new WorkSchedule(6, 8, 14, 20);

	@Override
	public void runTest(ClientGameTestContext context) {
		FairTradeConfig.Ownership config = ConfigManager.get().ownership;
		OwnershipMath.Solo solo = config.solo;
		config.solo = OwnershipMath.Solo.FULL;
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 3801 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[3];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(LONE_BELL.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(LONE_BELL, Blocks.BELL.defaultBlockState());
				for (int i = 0; i < 3; i++) {
					BlockPos station = CENTER.offset(-3 + 3 * i, 0, -2);
					level.setBlockAndUpdate(station, Blocks.COMPOSTER.defaultBlockState());
					Villager villager = Arena.spawnVillager(level, station.getX() + 0.5, station.getY(), station.getZ() + 1.5, VillagerProfession.FARMER, station,
						PoiTypes.FARMER, true);
					villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
					id[i] = villager.getUUID();
				}
			});
			// Again, now the floor is there.
			server.runCommand("tp @a 0 200 3801 0 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				require(Elders.update(level, BELL) != null, "the village has no elder");

				// A stranger: neither the laws nor the bell.
				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				require(Laws.villageLaws(level, BELL) == null, "a stranger took the village's bell");
				require(!Ownership.lockedReason(player, level, BELL, null).getString().isEmpty(), "the laws screen gives the stranger no reason");
				require(!LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "a stranger may break the village's bell");
				require(BellProtection.isProtected(level, BELL, level.getBlockState(BELL)) == ConfigManager.get().laws.explosionProofOwnedBells,
					"the village's bell isn't guarded against explosions like an owned one");

				// Cheats on in a world of one: still a stranger to the village.
				s.getPlayerList().op(player.nameAndId());
				require(Ownership.isOperator(player), "the test player isn't an operator");
				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				require(Laws.villageLaws(level, BELL) == null, "cheats took the village's bell in single player");
				require(!LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)),
					"cheats broke the village's bell in single player");
				s.getPlayerList().deop(player.nameAndId());
				// A builder in creative may take it down, but not take it over.
				player.setGameMode(GameType.CREATIVE);
				require(LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "creative may not take the bell down");
				require(Ownership.mayClaim(player, level, BELL) != OwnershipMath.Verdict.ALLOWED, "creative was handed the village's bell");
				player.setGameMode(GameType.SURVIVAL);

				// A bell nobody meets at: the founder's at once.
				player.teleportTo(LONE_BELL.getX() + 0.5, LONE_BELL.getY(), LONE_BELL.getZ() + 1.5);
				LawActions.save(player, new SaveLawsPayload(LONE_BELL, -1, LAW, false, true));
				player.teleportTo(BELL.getX() + 0.5, BELL.getY(), BELL.getZ() - 1.5);
				VillageLaws lone = Laws.villageLaws(level, LONE_BELL);
				require(lone != null && lone.isOwner(player.getUUID()), "a bell with no villagers wasn't the founder's: " + lone);
				require(!FairTradeAdvancements.isDone(player, FairTradeAdvancements.BELL_GIVEN), "no elder handed that bell over, yet the advancement came");

				// Three friends of three: One of us, trust 60.
				for (UUID villager : id) {
					Affinity.setPoints(Arena.villager(s, villager), player.getUUID(), ConfigManager.get().affinity.cap);
				}

				// The elder away from the bell: it can't hand it over.
				Villager elder = Elders.loaded(level, BELL);
				require(elder != null, "the elder isn't loaded");
				elder.snapTo(CENTER.getX() + 30.5, CENTER.getY(), CENTER.getZ() + 0.5);
				require(Ownership.mayClaim(player, level, BELL) == OwnershipMath.Verdict.NEEDS_ELDER, "the bell was handed over without the elder: "
					+ Ownership.mayClaim(player, level, BELL));
				require(LawActions.canBreak(level, player, BELL, level.getBlockState(BELL), level.getBlockEntity(BELL)), "one of the village's own may not break its bell");
				elder.snapTo(BELL.getX() + 1.5, BELL.getY(), BELL.getZ() + 0.5);

				LawActions.save(player, new SaveLawsPayload(BELL, -1, LAW, false, true));
				VillageLaws laws = Laws.villageLaws(level, BELL);
				require(laws != null && laws.isOwner(player.getUUID()) && laws.schedule().equals(LAW), "One of us didn't get the bell: " + laws);
				require(FairTradeAdvancements.isDone(player, FairTradeAdvancements.BELL_GIVEN), "the elder handed the bell over without the advancement");
			});

			// "~ ~ ~" of somebody standing on the bell is the block above it.
			server.runCommand("fairtrade laws clear " + BELL.getX() + " " + (BELL.getY() + 1) + " " + BELL.getZ());
			context.waitTicks(5);
			server.runOnServer(s -> require(Laws.villageLaws(s.overworld(), BELL) == null, "the command didn't find the bell under the position it was given"));
		} finally {
			config.solo = solo;
		}
	}
}
