package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.crafting.Restocks;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;

/**
 * Restocks twice a calendar day, half a working day apart: one at once, none right after it, and again on the next
 * day. Vanilla would let the second follow two minutes later, and take ten minutes for a new day.
 */
public class RestocksTest implements FabricClientGameTest {
	private static final BlockPos TABLE = new BlockPos(0, 200, 1200);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 201 1195");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(TABLE.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(TABLE, Blocks.GRINDSTONE.defaultBlockState());
			});
			context.waitTicks(5);
			UUID id = server.computeOnServer(s -> {
				Villager villager = Arena.spawnVillager(s.overworld(), 0.5, 200, 1201.5, VillagerProfession.WEAPONSMITH, TABLE, PoiTypes.WEAPONSMITH, true);
				villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.IRON_SWORD), 1, 1, 0.05F));
				return villager.getUUID();
			});

			server.runOnServer(s -> {
				Villager villager = Arena.villager(s, id);
				ServerLevel level = s.overworld();
				sellOut(villager);
				require(villager.shouldRestock(level), "the first restock of the day isn't allowed");
				villager.restock();
				require(Restocks.today(villager) == 1, "the restock wasn't counted");
				sellOut(villager);
				require(!villager.shouldRestock(level), "a second restock came right after the first");
			});

			// The next morning: the count starts again.
			server.runCommand("time add 24000");
			context.waitTicks(2);
			server.runOnServer(s -> {
				Villager villager = Arena.villager(s, id);
				require(villager.shouldRestock(s.overworld()), "no restock on the next day");
				require(Restocks.today(villager) == 0, "the count of the day before carried over: " + Restocks.today(villager));
			});
		}
	}

	private static void sellOut(Villager villager) {
		MerchantOffer sword = villager.getOffers().getLast();
		while (!sword.isOutOfStock()) {
			sword.increaseUses();
		}
	}
}
