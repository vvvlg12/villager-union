package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.client.union.ElderSlateScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.ElderMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.network.ElderSlatePayload;
import com.vvvlg.fairtrade.trust.ElderSlate;
import com.vvvlg.fairtrade.trust.Elders;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * The village elder: the most experienced working villager of a bell becomes elder; killed, the next one takes over;
 * hired away, the next again. Jade hears who the elder is. The elder's slate counts the player's friends and opens as a
 * chalk board with two pages (screenshots).
 */
public class ElderTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 3200);
	private static final BlockPos BELL = CENTER.offset(0, 0, 4);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			server.runCommand("tp @a 0 200 3197 0 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			UUID[] id = new UUID[3];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				id[0] = this.villager(level, CENTER.offset(-4, 0, 0), Blocks.COMPOSTER, VillagerProfession.FARMER, PoiTypes.FARMER, 1).getUUID();
				id[1] = this.villager(level, CENTER.offset(0, 0, 0), Blocks.LECTERN, VillagerProfession.LIBRARIAN, PoiTypes.LIBRARIAN, 3).getUUID();
				id[2] = this.villager(level, CENTER.offset(4, 0, 0), Blocks.SMITHING_TABLE, VillagerProfession.TOOLSMITH, PoiTypes.TOOLSMITH, 2).getUUID();
			});
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				// The most experienced: the librarian, of level 3.
				ElderMath.Elder elder = Elders.update(level, BELL);
				require(elder != null && elder.id().equals(id[1]), "the elder isn't the librarian: " + elder);
				require(Elders.isElder(Arena.villager(s, id[1]), level) && !Elders.isElder(Arena.villager(s, id[2]), level), "isElder is wrong");
				CompoundTag jade = new CompoundTag();
				Elders.describe(jade, Arena.villager(s, id[1]), level);
				require(jade.getBooleanOr(Elders.JADE_ELDER, false), "Jade doesn't hear who the elder is");

				// The slate counts the friends: two of the three the village asks for (trust.friends_min).
				Affinity.setPoints(Arena.villager(s, id[0]), player.getUUID(), ConfigManager.get().affinity.cap);
				Affinity.setPoints(Arena.villager(s, id[2]), player.getUUID(), ConfigManager.get().affinity.cap);
				ElderSlatePayload slate = ElderSlate.slate(level, BELL, Arena.villager(s, id[1]), player);
				require(slate.you().friends() == 2 && slate.you().of() == 3, "the slate's friends: " + slate.you());
				require(TrustMath.Step.byKey(slate.you().step()).ordinal() >= TrustMath.Step.ACQUAINTANCE.ordinal(), "two friends of three make " + slate.you());
				require(slate.keeper().getString().isEmpty(), "a keeper in single player: " + slate.keeper().getString());

				// The elder dies: the next one, the toolsmith, takes over.
				Arena.villager(s, id[1]).kill(level);
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ElderMath.Elder elder = Elders.update(level, BELL);
				require(elder != null && elder.id().equals(id[2]), "after the librarian's death the elder is " + elder);
				// Hired away: the farmer, the last fit one.
				Contracts.hire(Arena.villager(s, id[2]), player(s));
				elder = Elders.update(level, BELL);
				require(elder != null && elder.id().equals(id[0]), "with the toolsmith hired the elder is " + elder);
				ElderSlate.open(player(s), level, Arena.villager(s, id[0]));
			});

			for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof ElderSlateScreen); waited += 2) {
				require(waited < 100, "the elder's slate didn't open");
				context.waitTicks(2);
			}

			context.runOnClient(mc -> ((ElderSlateScreen) mc.gui.screen()).skipAnimation());
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_elder_slate_village");
			context.runOnClient(mc -> {
				ElderSlateScreen screen = (ElderSlateScreen) mc.gui.screen();
				screen.flip();
				require(screen.showsYou() && screen.animating(), "the page about the player isn't drawn anew");
				screen.skipAnimation();
			});
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_elder_slate_you");
			context.runOnClient(mc -> mc.gui.setScreen(null));
		}
	}

	/** A villager of the bell's village at its own workstation, of this villager level; standing still. */
	private Villager villager(ServerLevel level, BlockPos at, Block station, ResourceKey<VillagerProfession> profession, ResourceKey<PoiType> poi, int villagerLevel) {
		BlockPos site = at.offset(0, 0, -2);
		level.setBlockAndUpdate(site, station.defaultBlockState());
		Villager villager = Arena.spawnVillager(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, profession, site, poi, true);
		villager.setVillagerData(villager.getVillagerData().withLevel(villagerLevel));
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
		return villager;
	}
}
