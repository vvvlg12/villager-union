package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.crafting.Crafting;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;

/**
 * Villagers make what sells out: an offer bought out is made again at the shop and sells again, twice a day at most;
 * what the villager buys isn't made.
 */
public class CraftingTest implements FabricClientGameTest {
	/** In the middle of a chunk: a villager walking into a chunk the test world doesn't load is unloaded with it. */
	private static final BlockPos BASE = new BlockPos(8, 200, 8);
	private static final BlockPos TABLE = BASE.offset(0, 0, 2);
	private static final BlockPos BELL = BASE.offset(2, 0, -2);

	private int villagerId;
	private Villager ref;
	private int sword;
	private int purchase;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			// A weaponsmith at its grindstone near a bell: a stall, working in the morning.
			server.runOnServer(s -> {
				// A small pen: the villager has its AI (villagers without it don't tick their work) and stays by the grindstone.
				Arena.build(s.overworld(), BASE, 3, true);
				s.overworld().setBlockAndUpdate(TABLE, Blocks.GRINDSTONE.defaultBlockState());
				s.overworld().setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				Villager villager = Arena.spawnVillager(s.overworld(), BASE.getX() + 0.5, 200, BASE.getZ() + 1.5, VillagerProfession.WEAPONSMITH, TABLE, PoiTypes.WEAPONSMITH, false);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(s.overworld().dimension(), BELL));
				// One sword to sell and one lot of coal to buy, each good for a single trade.
				villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(Items.IRON_SWORD), 1, 1, 0.05F));
				villager.getOffers().add(new MerchantOffer(new ItemCost(Items.COAL, 15), new ItemStack(Items.EMERALD), 1, 1, 0.05F));
				this.villagerId = villager.getId();
				this.ref = villager;
				this.sword = villager.getOffers().size() - 2;
				this.purchase = villager.getOffers().size() - 1;
			});

			FairTradeConfig.Crafting crafting = ConfigManager.get().crafting;
			double stall = crafting.stallMinutes;
			crafting.stallMinutes = 0.05;
			try {
				for (int round = 1; round <= 2; round++) {
					this.buyOut(server, this.sword);
					require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).size() == 1), "round " + round + ": the sold-out sword is not being made");
					context.waitTicks(100);
					require(server.computeOnServer(s -> !this.villager(s).getOffers().get(this.sword).isOutOfStock()),
						"round " + round + ": the sword is not for sale again: " + server.computeOnServer(s -> Crafting.jobs(this.villager(s))));
					// Made by the villager, not brought back by a vanilla restock.
					int made = round;
					require(server.computeOnServer(s -> Crafting.STATE.get(this.villager(s)).madeToday(this.sword) == made),
						"round " + round + ": the sword came back without being made");
					require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "round " + round + ": the villager is still making the sword");
				}

				// Twice a day is all.
				this.buyOut(server, this.sword);
				require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "the sword is made a third time the same day");

				// What the villager buys is the market's business, not made.
				this.buyOut(server, this.purchase);
				require(server.computeOnServer(s -> Crafting.jobs(this.villager(s)).isEmpty()), "the villager makes coal it buys");

				this.forge(context, server, crafting);
			} finally {
				crafting.stallMinutes = stall;
			}
		}
	}

	/**
	 * A forge in the pen (lava and water in cauldrons, an anvil): while the villager makes a diamond sword, a player
	 * watching, it goes round them, an iron ingot in hand at the lava and the sword once it is hammered out.
	 */
	private void forge(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Crafting crafting) {
		server.runOnServer(s -> {
			s.overworld().setBlockAndUpdate(BASE.offset(-2, 0, 0), Blocks.LAVA_CAULDRON.defaultBlockState());
			s.overworld().setBlockAndUpdate(BASE.offset(-2, 0, 2), Blocks.WATER_CAULDRON.defaultBlockState()
				.setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3));
			s.overworld().setBlockAndUpdate(BASE.offset(2, 0, 1), Blocks.ANVIL.defaultBlockState());
			Villager villager = this.villager(s);
			villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 20), new ItemStack(Items.DIAMOND_SWORD), 1, 1, 0.05F));
		});
		// Watching from inside the pen, at its north edge.
		server.runCommand("gamemode creative @a");
		server.runCommand("tp @a " + (BASE.getX() + 0.5) + " 200 " + (BASE.getZ() - 2.2) + " 0 25");
		crafting.stallMinutes = 2.0;
		int diamond = server.computeOnServer(s -> this.villager(s).getOffers().size() - 1);
		this.buyOut(server, diamond);

		boolean ingot = false;
		boolean sword = false;
		for (int waited = 0; waited < 1200 && !(ingot && sword); waited += 5) {
			context.waitTicks(5);
			ItemStack held = server.computeOnServer(s -> this.villager(s).getMainHandItem().copy());
			if (!ingot && held.is(Items.IRON_INGOT)) {
				ingot = true;
				context.takeScreenshot("fairtrade_forge_ingot");
			} else if (!sword && held.is(Items.DIAMOND_SWORD)) {
				sword = true;
				context.takeScreenshot("fairtrade_forge_sword");
			} else if (ingot && !sword && waited % 15 == 0) {
				// Now and then on the way: at the water, at the anvil with the arms going.
				context.takeScreenshot("fairtrade_forge_" + waited);
			}
		}

		require(ingot, "the villager never took an ingot at the lava");
		require(sword, "the villager never had the sword in hand");
		context.waitTicks(40);
		context.takeScreenshot("fairtrade_forge_grinding");
	}

	/** The offer traded until it is sold out, as a trade does it. */
	private void buyOut(TestServerContext server, int offer) {
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			MerchantOffer merchantOffer = villager.getOffers().get(offer);
			while (!merchantOffer.isOutOfStock()) {
				villager.notifyTrade(merchantOffer);
			}
		});
	}

	private Villager villager(MinecraftServer server) {
		if (server.overworld().getEntity(this.villagerId) instanceof Villager villager) {
			return villager;
		}

		throw new AssertionError("the test villager is gone: removed " + this.ref.getRemovalReason() + ", alive " + this.ref.isAlive() + ", health "
			+ this.ref.getHealth() + ", at " + this.ref.position() + ", last damage " + this.ref.getLastDamageSource());
	}
}
