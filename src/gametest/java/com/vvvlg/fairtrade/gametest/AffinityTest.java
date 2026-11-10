package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.AffinityMath;
import com.vvvlg.fairtrade.tips.Tips;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Affinity: a villager warms to the player it trades with, a little for each trade and tip and no more than daily_cap a
 * day; a special order is not held by that cap; the next day it grows again; a villager in a boat warms to nobody; each
 * player has their own bond; and the villager tells Jade only how it treats the player who looks.
 */
public class AffinityTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(3, 0, 3);
	private static final BlockPos STATION = CENTER.offset(0, 0, 2);
	private static final BlockPos BOAT_STATION = CENTER.offset(-4, 0, 2);
	private static final double EPSILON = 1e-9;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0 200 -2 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[2];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 8, false);
				level.setBlockAndUpdate(STATION, Blocks.COMPOSTER.defaultBlockState());
				level.setBlockAndUpdate(BOAT_STATION, Blocks.COMPOSTER.defaultBlockState());
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				Villager villager = Arena.spawnVillager(level, STATION.getX() + 0.5, STATION.getY(), STATION.getZ() - 0.5, VillagerProfession.FARMER,
					STATION, PoiTypes.FARMER, true);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				id[0] = villager.getUUID();

				// A second farmer, kept in a boat.
				Villager passenger = Arena.spawnVillager(level, BOAT_STATION.getX() + 0.5, BOAT_STATION.getY(), BOAT_STATION.getZ() - 1.5, VillagerProfession.FARMER,
					BOAT_STATION, PoiTypes.FARMER, true);
				passenger.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
				require(boat != null, "no boat");
				boat.snapTo(passenger.getX(), passenger.getY(), passenger.getZ());
				level.addFreshEntity(boat);
				require(passenger.startRiding(boat, true, false), "the villager is not in the boat");
				id[1] = passenger.getUUID();
			});
			context.waitTicks(5);

			FairTradeConfig.Affinity affinity = ConfigManager.get().affinity;
			double[] factor = new double[1];

			// A real trade: the villager knows the player a little better after it.
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				Villager villager = Arena.villager(s, id[0]);
				AffinityMath.Conditions conditions = Affinity.conditions(villager, s.overworld(), null);
				require(conditions != AffinityMath.Conditions.MISTREATED, "a free, rested villager counts as mistreated");
				factor[0] = conditions == AffinityMath.Conditions.DECENT ? 1.0 : affinity.offShopFactor;
				require(Affinity.points(villager, player.getUUID()) == 0.0, "a bond before anything happened");
				CompoundTag nothing = new CompoundTag();
				Affinity.describe(nothing, villager, player);
				require(nothing.isEmpty(), "Jade hears of a bond that is not there: " + nothing);

				player.setShiftKeyDown(false);
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				villager.mobInteract(player, InteractionHand.MAIN_HAND);
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				Villager villager = Arena.villager(s, id[0]);
				require(player.containerMenu instanceof MerchantMenu, "the trade did not open");
				villager.notifyTrade(villager.getOffers().getFirst());
				double points = Affinity.points(villager, player.getUUID());
				require(Math.abs(points - affinity.perTrade * factor[0]) < EPSILON, "one trade gave " + points);

				// Trading on and on the same day stops at the daily cap.
				for (int i = 0; i < 40; i++) {
					villager.notifyTrade(villager.getOffers().getFirst());
				}

				points = Affinity.points(villager, player.getUUID());
				require(Math.abs(points - affinity.dailyCap) < EPSILON, "a day of trading gave " + points + ", the cap is " + affinity.dailyCap);
				player.closeContainer();
			});
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				Villager villager = Arena.villager(s, id[0]);

				// A tip the same day is taken, but the day is full.
				player.setShiftKeyDown(true);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 8));
				require(Tips.onUseEntity(player, level, InteractionHand.MAIN_HAND, villager, null) == InteractionResult.SUCCESS, "the tip was not taken");
				require(Math.abs(Affinity.points(villager, player.getUUID()) - affinity.dailyCap) < EPSILON, "a tip went past the daily cap");

				// A special order collected is not held by the daily cap.
				Affinity.onOrder(villager, level, player);
				double withOrder = affinity.dailyCap + affinity.perOrder * factor[0];
				require(Math.abs(Affinity.points(villager, player.getUUID()) - withOrder) < EPSILON, "after an order: " + Affinity.points(villager, player.getUUID()));

				// Somebody else's bond is their own.
				UUID other = UUID.randomUUID();
				Affinity.setPoints(villager, other, 30.0);
				require(Affinity.points(villager, other) == 30.0, "the other player's bond is " + Affinity.points(villager, other));
				require(Math.abs(Affinity.points(villager, player.getUUID()) - withOrder) < EPSILON, "another player's bond changed this one");

				// Jade: a word for the player who looks, no number in survival.
				CompoundTag data = new CompoundTag();
				Affinity.describe(data, villager, player);
				String band = affinity.math().band(withOrder).key();
				require(data.getStringOr(Affinity.BAND, "").equals(band), "Jade hears " + data + ", the bond is " + band);
				require(!data.contains(Affinity.POINTS), "the points are told in survival: " + data);

				// A villager kept in a boat warms to nobody, whatever the player does.
				Villager passenger = Arena.villager(s, id[1]);
				require(passenger.isPassenger(), "the villager left the boat");
				require(Affinity.conditions(passenger, level, null) == AffinityMath.Conditions.MISTREATED, "a villager in a boat is kept decently");
				Affinity.onTrade(passenger, level, player, null);
				Affinity.onTip(passenger, level, player);
				Affinity.onOrder(passenger, level, player);
				require(Affinity.points(passenger, player.getUUID()) == 0.0, "a villager in a boat warmed to the player");
			});

			// The next day the bond grows again.
			server.runCommand("time add 24000");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				Villager villager = Arena.villager(s, id[0]);
				double before = Affinity.points(villager, player.getUUID());
				player.setShiftKeyDown(true);
				player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.EMERALD, 8));
				require(Tips.onUseEntity(player, level, InteractionHand.MAIN_HAND, villager, null) == InteractionResult.SUCCESS, "the tip was not taken the next day");
				double after = Affinity.points(villager, player.getUUID());
				require(Math.abs(after - before - affinity.perTip * factor[0]) < EPSILON, "a tip the next day gave " + (after - before));
				player.setShiftKeyDown(false);
			});

			// In creative mode Jade gets the number too.
			server.runCommand("gamemode creative @a");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer player = player(s);
				Villager villager = Arena.villager(s, id[0]);
				CompoundTag data = new CompoundTag();
				Affinity.describe(data, villager, player);
				int points = (int) Math.floor(Affinity.points(villager, player.getUUID()));
				require(data.getIntOr(Affinity.POINTS, -1) == points, "Jade hears " + data + ", the points are " + points);

				// With the setting off nothing grows and nothing is told.
				affinity.enabled = false;
				try {
					double before = Affinity.points(villager, player.getUUID());
					Affinity.onOrder(villager, s.overworld(), player);
					require(Affinity.points(villager, player.getUUID()) == before, "the bond grew with affinity off");
					CompoundTag off = new CompoundTag();
					Affinity.describe(off, villager, player);
					require(off.isEmpty(), "Jade hears of the bond with affinity off: " + off);
				} finally {
					affinity.enabled = true;
				}
			});
		}
	}
}
