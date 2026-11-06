package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TipMath;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.tips.Tips;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionMath;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Tips: shift + right-click a villager with an emerald. The villager takes the emerald, no more than emeralds_per_day
 * a day from one player; without sneaking, or with another item, nothing happens; emeralds soften what the village
 * holds against the player; a lucky first tip of the day makes the villager sell a little cheaper the next day only.
 */
public class TipsTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(3, 0, 3);
	private static final BlockPos STATION = CENTER.offset(0, 0, 2);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0 200 -2 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, false);
				level.setBlockAndUpdate(STATION, Blocks.COMPOSTER.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() - 0.5, VillagerProfession.FARMER,
					STATION, PoiTypes.FARMER, true);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				id[0] = villager.getUUID();
				// The village holds 3 points against the player.
				UUID who = player(s).getUUID();
				Union.STATE.set(level.getBlockEntity(BELL), UnionMath.offend(UnionState.EMPTY, who, "tester", UnionState.Reason.PRISONERS, 3, 0L));
			});
			context.waitTicks(5);

			FairTradeConfig.Tips tips = ConfigManager.get().tips;
			tips.discountChance = 0.0;
			try {
				server.runOnServer(s -> {
					ServerPlayer player = player(s);
					Villager villager = Arena.villager(s, id[0]);
					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 10));

					// Not sneaking: no tip.
					player.setShiftKeyDown(false);
					require(Tips.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null) == InteractionResult.PASS, "a tip without sneaking");
					require(player.getMainHandItem().getCount() == 10, "an emerald went without sneaking");

					// Another item: no tip.
					player.setShiftKeyDown(true);
					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND, 3));
					require(Tips.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null) == InteractionResult.PASS, "a diamond is a tip");
					player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 10));

					// The first two emeralds soften one point of the village's grudge; at most emeralds_per_day a day.
					for (int i = 0; i < tips.emeraldsPerDay; i++) {
						require(Tips.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null) == InteractionResult.SUCCESS, "tip " + i + " not taken");
					}

					require(player.getMainHandItem().getCount() == 10 - tips.emeraldsPerDay, "emeralds left " + player.getMainHandItem().getCount());
					Tips.onUseEntity(player, s.overworld(), InteractionHand.MAIN_HAND, villager, null);
					require(player.getMainHandItem().getCount() == 10 - tips.emeraldsPerDay, "the villager took more than it takes a day");
					int points = Union.at(s.overworld(), BELL).grievance(player.getUUID()).points();
					int softened = tips.emeraldsPerDay / tips.emeraldsPerPoint;
					require(points == Math.max(0, 3 - softened), "grievance " + points + " after " + tips.emeraldsPerDay + " emeralds");
					require(Tips.given(villager, player.getUUID()).given() == tips.emeraldsPerDay, "the villager forgot the tips");
				});
			} finally {
				tips.discountChance = 0.35;
			}

			// A discount won yesterday holds today, for that player only.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				Villager villager = Arena.villager(s, id[0]);
				FairTradeConfig config = ConfigManager.get();
				long today = LeisureMath.day(level.getOverworldClockTime());
				require(Tips.priceMultiplier(villager, player, level, config) == 1.0, "a discount without luck");
				Tips.setGiven(villager, player.getUUID(), new TipMath.Tip(today - 1, 1, 0, today));
				double multiplier = Tips.priceMultiplier(villager, player, level, config);
				require(Math.abs(multiplier - (1.0 - config.tips.discountPercent / 100.0)) < 1e-9, "the discount is " + multiplier);
				require(Tips.priceMultiplier(villager, player, level, config) < 1.0, "no discount today");
				Tips.setGiven(villager, player.getUUID(), new TipMath.Tip(today - 2, 1, 0, today - 1));
				require(Tips.priceMultiplier(villager, player, level, config) == 1.0, "yesterday's discount holds today");

				// Immersive speech: a busy villager tells the player in a neutral line, with its name; a chant is only heard.
				Component busy = Speech.neutral(Speech.line(villager, Speech.pick(SpeechLines.BUSY, villager.getRandom(), "2 min")));
				require(busy != null && busy.getString().contains("2 min") && busy.getString().contains(villager.getDisplayName().getString()),
					"the neutral line of a busy villager: " + busy);
				require(Speech.neutral(Speech.line(villager, Component.translatable("fairtrade.union.chant.release"))) == null, "a chant has a neutral line");
			});
		}
	}
}
