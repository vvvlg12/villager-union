package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.network.ElderSlatePayload;
import com.vvvlg.fairtrade.tips.Tips;
import com.vvvlg.fairtrade.trust.ElderSlate;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.Outcasts;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * An outcast: much held against the player throws them to the bottom. The village won't trade with them nor take their
 * tips; the elder's slate asks a penance. Brought to the elder, the village takes them back with a scar: dear prices,
 * the step held down, nothing held against them any more.
 */
public class OutcastTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 5000);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 5001 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[3];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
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
			server.runCommand("tp @a 0 200 5001 0 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				Villager elder = Arena.villager(s, Elders.update(level, BELL).id());

				// Much held against the player: an outcast.
				require(Union.debugOffend(level, BELL, player, UnionState.Reason.KILLING, UnionState.Cause.KILLING, 20, null), "the village holds nothing");
				VillageTrust.View view = VillageTrust.refresh(level, BELL, player.getUUID(), player, null);
				require(view != null && view.step() == TrustMath.Step.OUTCAST, "20 points make " + view);
				Villager farmer = Arena.villager(s, id[0].equals(elder.getUUID()) ? id[1] : id[0]);
				require(Outcasts.refuses(farmer, level, player), "the village trades with its outcast");

				// No tips taken.
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.EMERALD, 4));
				player.setShiftKeyDown(true);
				Tips.onUseEntity(player, level, InteractionHand.MAIN_HAND, farmer, null);
				require(Tips.given(farmer, player.getUUID()).given() == 0 && player.getMainHandItem().getCount() == 4, "an outcast's tip was taken");

				// The slate asks a penance (emeralds: the village's market lacks nothing it knows of yet).
				ElderSlatePayload slate = ElderSlate.slate(level, BELL, elder, player);
				require(!slate.penance().isEmpty(), "the slate asks no penance");
				require(slate.gifts() == com.vvvlg.fairtrade.trust.ElderGifts.NOT_TAKEN, "an outcast may give gifts: " + slate.gifts());
				int asked = slate.penance().stream().mapToInt(ItemStack::getCount).sum();
				require(asked == config.outcast.penanceGoods, "the penance asks " + asked + " goods");

				// Brought in two goes: the village takes the player back.
				for (ItemStack good : slate.penance()) {
					int half = good.getCount() / 2;
					player.setItemInHand(InteractionHand.MAIN_HAND, good.copyWithCount(half));
					require(Outcasts.give(player, level, elder, player.getMainHandItem()), "the elder took nothing");
					player.setItemInHand(InteractionHand.MAIN_HAND, good.copyWithCount(good.getCount() - half + 5));
					require(Outcasts.give(player, level, elder, player.getMainHandItem()), "the elder took nothing the second time");
					require(player.getMainHandItem().getCount() == 5, "the elder took more than asked: " + player.getMainHandItem());
				}

				require(!Outcasts.outcast(level, BELL, player), "the penance done, still an outcast");
				require(Union.at(level, BELL).grievance(player.getUUID()).points() == 0, "the grievance wasn't forgiven");
				require(Outcasts.scarred(level, BELL, player.getUUID()) && Outcasts.priceMultiplier(farmer, level, player) == config.outcast.scarPrice,
					"no scar after the penance");
				require(!Outcasts.refuses(farmer, level, player), "the village still refuses the player taken back");

				// Three friends of three would make One of us; the scar holds the step at Regular.
				for (UUID villager : id) {
					Affinity.setPoints(Arena.villager(s, villager), player.getUUID(), config.affinity.cap);
				}

				view = VillageTrust.refresh(level, BELL, player.getUUID(), player, null);
				require(view.step() == config.outcast.scarStepCap, "during the scar the step is " + view.step());
				player.setShiftKeyDown(false);
			});
		}
	}
}
