package com.vvvlg.fairtrade.gametest;

import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Real trades against a real villager in an integrated server: each scenario opens the trading screen through
 * Villager#mobInteract, checks the prices the client receives, closes it and checks nothing stays behind.
 */
public class TradingScenariosTest implements FabricClientGameTest {
	private static final BlockPos BASE = new BlockPos(0, 200, 0);
	private static final BlockPos VILLAGER_SPOT = BASE;
	private static final BlockPos LECTERN = BASE.offset(0, 0, 1);
	private static final BlockPos BELL = BASE.offset(8, 0, 0);

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("time set 3000");
			server.runOnServer(s -> buildArena(s.overworld()));
			// POIs for placed blocks are registered on the next server tick.
			context.waitTicks(5);
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			context.waitTicks(20);
			server.runOnServer(s -> this.spawnLibrarian(s.overworld()));
			context.waitTicks(5);

			this.trade(context, server, "at_shop_tier1", 1.0, false);

			server.runOnServer(s -> this.villager(s).snapTo(-5.5, 200, 0.5));
			server.runCommand("tp @a -5.5 200 -2.5 0 0");
			context.waitTicks(5);
			this.trade(context, server, "away", 1.25, false);

			server.runOnServer(s -> this.villager(s).snapTo(0.5, 200, 0.5));
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			server.runOnServer(s -> setCell(s.overworld(), Blocks.GLASS.defaultBlockState()));
			context.waitTicks(5);
			this.trade(context, server, "confined", 2.0, false);
			server.runOnServer(s -> setCell(s.overworld(), Blocks.AIR.defaultBlockState()));

			server.runOnServer(s -> s.overworld().setBlockAndUpdate(BELL, Blocks.AIR.defaultBlockState()));
			context.waitTicks(5);
			this.trade(context, server, "no_shop", 1.5, false);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState()));
			context.waitTicks(5);

			server.runCommand("time set 13000");
			context.waitTicks(5);
			this.trade(context, server, "off_hours", 1.5, false);
			server.runCommand("time set 3000");
			context.waitTicks(5);

			server.runOnServer(s -> {
				Boat boat = EntityTypes.OAK_BOAT.create(s.overworld(), EntitySpawnReason.COMMAND);
				require(boat != null, "boat not created");
				boat.snapTo(0.5, 200, 0.5);
				s.overworld().addFreshEntity(boat);
				require(this.villager(s).startRiding(boat, true, true), "villager did not board the boat");
			});
			context.waitTicks(5);
			this.trade(context, server, "in_vehicle", 1.0, true);
			server.runOnServer(s -> {
				Villager villager = this.villager(s);
				var boat = villager.getVehicle();
				villager.stopRiding();
				if (boat != null) {
					boat.discard();
				}

				villager.snapTo(0.5, 200, 0.5);
			});

			server.runOnServer(s -> decorateShop(s.overworld()));
			context.waitTicks(5);
			this.trade(context, server, "at_shop_tier3", 0.9, false);

			// /fairtrade inspect as the player, looking at the villager and then at its lectern.
			context.runOnClient(mc -> mc.player.connection.sendCommand("fairtrade inspect"));
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_inspect_villager");
			server.runOnServer(s -> this.villager(s).snapTo(-5.5, 200, 0.5));
			// From the eye at y 201.62, a 20 degree pitch meets the lectern's north face.
			server.runCommand("tp @a 0.5 200 -2.5 0 20");
			context.waitTicks(10);
			context.runOnClient(mc -> mc.player.connection.sendCommand("fairtrade inspect"));
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_inspect_lectern");

			// Smoke-test the other commands; errors would be thrown on the server thread.
			server.runCommand("fairtrade inspect @e[type=minecraft:villager,limit=1]");
			server.runCommand("fairtrade debug village 32");
			server.runCommand("fairtrade reload");
			context.waitTicks(5);
		}
	}

	private void trade(ClientGameTestContext context, TestServerContext server, String name, double multiplier, boolean refused) {
		server.runOnServer(s -> {
			ShopRegistry.INSTANCE.clear();
			this.villager(s).mobInteract(player(s), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_" + name);

		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			if (refused) {
				require(!(player.containerMenu instanceof MerchantMenu), name + ": trading screen opened although the villager should refuse");
				require(villager.getTradingPlayer() == null, name + ": villager still has a trading player");
				requireNoSpecialPrices(villager, name);
				return;
			}

			require(player.containerMenu instanceof MerchantMenu, name + ": trading screen did not open");
			require(((FairTradeMerchant) villager).fairtrade$getSession() != null, name + ": no trade session");
			double actual = ((FairTradeMerchant) villager).fairtrade$getSession().multiplier();
			require(Math.abs(actual - multiplier) < 1.0E-9, name + ": multiplier " + actual + ", expected " + multiplier);
			for (MerchantOffer offer : villager.getOffers()) {
				int base = offer.getBaseCostA().getCount();
				int expected = Mth.clamp(base + PriceMath.delta(base, multiplier), 1, offer.getBaseCostA().getMaxStackSize());
				int cost = offer.getCostA().getCount();
				require(cost == expected, name + ": " + offer.getBaseCostA() + " costs " + cost + ", expected " + expected);
			}

			player.closeContainer();
			require(villager.getTradingPlayer() == null, name + ": trade did not end");
			require(((FairTradeMerchant) villager).fairtrade$getSession() == null, name + ": session survived closing");
			requireNoSpecialPrices(villager, name);
		});
		context.waitTicks(5);
	}

	private static void buildArena(ServerLevel level) {
		for (int x = -12; x <= 12; x++) {
			for (int z = -12; z <= 12; z++) {
				level.setBlockAndUpdate(BASE.offset(x, -1, z), Blocks.STONE.defaultBlockState());
				for (int y = 0; y <= 6; y++) {
					level.setBlockAndUpdate(BASE.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}

		level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
		level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
	}

	private void spawnLibrarian(ServerLevel level) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		require(villager != null, "villager not created");
		villager.snapTo(VILLAGER_SPOT.getX() + 0.5, VILLAGER_SPOT.getY(), VILLAGER_SPOT.getZ() + 0.5);
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN).withLevel(1));
		villager.setVillagerXp(1);
		// No AI: the villager stays exactly where each scenario puts it.
		villager.setNoAi(true);
		level.addFreshEntity(villager);
		villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), LECTERN));
		require(level.getPoiManager().take(type -> type.is(PoiTypes.LIBRARIAN), (type, pos) -> pos.equals(LECTERN), LECTERN, 1).isPresent(),
			"could not claim the lectern");
		require(!villager.getOffers().isEmpty(), "librarian has no offers");
		this.villagerId = villager.getUUID();
	}

	/** A 1x1 glass cell around the villager, open only towards the lectern (which blocks it anyway). */
	private static void setCell(ServerLevel level, BlockState state) {
		for (int y = 0; y <= 1; y++) {
			level.setBlockAndUpdate(VILLAGER_SPOT.offset(-1, y, 0), state);
			level.setBlockAndUpdate(VILLAGER_SPOT.offset(1, y, 0), state);
			level.setBlockAndUpdate(VILLAGER_SPOT.offset(0, y, -1), state);
		}

		level.setBlockAndUpdate(LECTERN.above(), state);
		level.setBlockAndUpdate(VILLAGER_SPOT.above(2), state);
	}

	/** Bookshelves, lantern, roof, sign and chest: 7 of the librarian's 8 points, tier 3. */
	private static void decorateShop(ServerLevel level) {
		for (int z = 2; z <= 4; z++) {
			for (int y = 0; y <= 1; y++) {
				level.setBlockAndUpdate(BASE.offset(-2, y, z), Blocks.BOOKSHELF.defaultBlockState());
			}
		}

		level.setBlockAndUpdate(BASE.offset(1, 0, 2), Blocks.LANTERN.defaultBlockState());
		level.setBlockAndUpdate(BASE.offset(2, 0, 1), Blocks.OAK_SIGN.defaultBlockState());
		level.setBlockAndUpdate(BASE.offset(2, 0, 2), Blocks.CHEST.defaultBlockState());
		for (int x = -3; x <= 3; x++) {
			for (int z = -1; z <= 5; z++) {
				level.setBlockAndUpdate(BASE.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
			}
		}
	}

	private Villager villager(MinecraftServer server) {
		if (server.overworld().getEntity(this.villagerId) instanceof Villager villager) {
			return villager;
		}

		throw new AssertionError("test villager is gone");
	}

	private static ServerPlayer player(MinecraftServer server) {
		return server.getPlayerList().getPlayers().getFirst();
	}

	private static void requireNoSpecialPrices(Villager villager, String name) {
		for (MerchantOffer offer : villager.getOffers()) {
			require(offer.getSpecialPriceDiff() == 0, name + ": special price left behind: " + offer.getSpecialPriceDiff());
		}
	}

	private static void require(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
