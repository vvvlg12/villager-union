package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.client.TradeStatusBadge;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.network.TraderStatusPayload;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/**
 * Real trades against a real villager in an integrated server: each scenario opens the trading screen through
 * Villager#mobInteract, checks the prices and the status badge the client receives, the experience a trade
 * earns, closes it and checks nothing stays behind.
 */
public class TradingScenariosTest implements FabricClientGameTest {
	static final BlockPos BASE = new BlockPos(0, 200, 0);
	static final BlockPos VILLAGER_SPOT = BASE;
	static final BlockPos LECTERN = BASE.offset(0, 0, 1);
	static final BlockPos BELL = BASE.offset(8, 0, 0);
	/** A small house of a plains village, near enough to the bell (32 blocks). */
	private static final String VILLAGE_HOUSE = "village/plains/houses/plains_small_house_1";
	private static final BlockPos HOUSE = BASE.offset(40, 0, 0);

	private UUID villagerId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			prepareWorld(server);
			server.runOnServer(s -> buildShop(s.overworld()));
			// POIs for placed blocks are registered on the next server tick.
			context.waitTicks(5);
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			context.waitTicks(20);
			server.runOnServer(s -> this.villagerId = spawnLibrarian(s.overworld()).getUUID());
			context.waitTicks(5);

			this.trade(context, server, "at_shop_tier1", TraderState.AT_SHOP, 1.0, 1.0);
			server.runOnServer(s -> {
				require(FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.ROOT), "a trade did not open the Fair Trade tab");
				require(!FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.HONEST_BUSINESS), "Honest Business granted at a tier 1 shop");
				AdvancementsTest.require(player(s), FairTradeAdvancements.OPEN_STALL);
			});

			server.runOnServer(s -> this.villager(s).snapTo(-5.5, 200, 0.5));
			server.runCommand("tp @a -5.5 200 -2.5 0 0");
			context.waitTicks(5);
			this.trade(context, server, "away", TraderState.AWAY, 1.25, 1.0);

			server.runOnServer(s -> this.villager(s).snapTo(0.5, 200, 0.5));
			server.runCommand("tp @a 0.5 200 -2.5 0 0");
			server.runOnServer(s -> setCell(s.overworld(), Blocks.GLASS.defaultBlockState()));
			context.waitTicks(5);
			this.trade(context, server, "confined", TraderState.CONFINED, 2.0, 1.0);
			server.runOnServer(s -> setCell(s.overworld(), Blocks.AIR.defaultBlockState()));

			server.runOnServer(s -> s.overworld().setBlockAndUpdate(BELL, Blocks.AIR.defaultBlockState()));
			context.waitTicks(5);
			this.trade(context, server, "no_shop", TraderState.NO_SHOP, 1.5, 1.0);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState()));
			context.waitTicks(5);

			server.runCommand("time set 13000");
			context.waitTicks(5);
			this.trade(context, server, "off_hours", TraderState.OFF_HOURS, 1.5, 1.0);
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
			this.refusedTrade(context, server, "in_vehicle");
			server.runOnServer(s -> {
				require(FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.EXPLOITER), "trying to trade with a villager in a boat did not grant Exploiter");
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
			this.trade(context, server, "at_shop_tier3", TraderState.AT_SHOP, 0.9, 1.5);
			server.runOnServer(s -> require(FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.HONEST_BUSINESS),
				"a trade at a tier 3 shop did not grant Honest Business"));
			server.runOnServer(s -> AdvancementsTest.require(player(s), FairTradeAdvancements.PROPER_SHOP));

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

			this.villageHouse(context, server);

			// Smoke-test the other commands; errors would be thrown on the server thread.
			server.runCommand("fairtrade inspect @e[type=minecraft:villager,limit=1]");
			server.runCommand("fairtrade debug village 32");
			server.runCommand("fairtrade reload");
			context.waitTicks(5);
		}
	}

	static void prepareWorld(TestServerContext server) {
		server.runCommand("gamerule advance_time false");
		server.runCommand("gamerule spawn_mobs false");
		server.runCommand("time set 3000");
	}

	/**
	 * A weaponsmith in a vanilla village house (a small plains house, put down as the village would and registered as
	 * one of its pieces): the house earns a stall's tier and experience, with either discount setting.
	 */
	private void villageHouse(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("place template minecraft:" + VILLAGE_HOUSE + " " + HOUSE.getX() + " " + HOUSE.getY() + " " + HOUSE.getZ());
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos[] spot = registerVillageHouse(level);
			level.setBlockAndUpdate(spot[0], Blocks.GRINDSTONE.defaultBlockState());
		});
		context.waitTicks(5);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			BlockPos[] spot = houseSpot(level);
			this.villagerId = Arena.spawnVillager(level, spot[1].getX() + 0.5, spot[1].getY(), spot[1].getZ() + 0.5, VillagerProfession.WEAPONSMITH,
				spot[0], PoiTypes.WEAPONSMITH, true).getUUID();
			ShopRegistry.INSTANCE.clear();
			ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, spot[0], this.villager(s).getVillagerData().profession(), true);
			require(shop.tier() == 1 && shop.score().earnedTier() == 1, "the village house is tier " + shop.tier() + ", built for it "
				+ shop.score().earnedTier() + " (expected a stall by its own points)");
		});
		// In the house next to the villager: a trading screen closes when the player stands too far off.
		BlockPos stand = server.computeOnServer(s -> houseSpot(s.overworld())[1]);
		server.runCommand("tp @a " + (stand.getX() + 0.5) + " " + stand.getY() + " " + (stand.getZ() + 0.5) + " 0 0");
		context.waitTicks(10);

		TraderStatusPayload house = this.trade(context, server, "village_house", TraderState.AT_SHOP, 1.0, 1.0);
		require((house.calendar() & TraderStatusPayload.VILLAGE_HOUSE) == 0, "an ordinary house has no granted tier");

		FairTradeConfig.Pricing pricing = ConfigManager.get().pricing;
		pricing.villageHouseDiscount = true;
		try {
			TraderStatusPayload discounted = this.trade(context, server, "village_house_discount", TraderState.AT_SHOP, 1.0, 1.0);
			require((discounted.calendar() & TraderStatusPayload.VILLAGE_HOUSE) == 0, "the badge says no discount though the house gives it");
		} finally {
			pricing.villageHouseDiscount = false;
		}

		// The same surroundings in a tier-marked village piece retain the rich house's tier.
		for (int tier = 1; tier <= 2; tier++) {
			int expectedTier = tier;
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				registerVillageHouse(level, "fairtrade:village/plains/houses/plains_armorer_tier" + expectedTier);
				ShopRegistry.INSTANCE.clear();
				ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, houseSpot(level)[0], this.villager(s).getVillagerData().profession(), true);
				require(shop.tier() == expectedTier, "rich house lost its tier " + expectedTier + ": " + shop.tier());
			});
			this.trade(context, server, "rich_house_tier" + tier, TraderState.AT_SHOP, 1.0, tier == 1 ? 1.0 : 1.25);
		}
	}

	/**
	 * Makes the house put down by /place template a piece of a plains village, as world generation would: /place
	 * doesn't record a structure in the chunks, and the village_house condition looks there.
	 *
	 * @return {@link #houseSpot}
	 */
	private static BlockPos[] registerVillageHouse(ServerLevel level) {
		return registerVillageHouse(level, "minecraft:" + VILLAGE_HOUSE);
	}

	private static BlockPos[] registerVillageHouse(ServerLevel level, String pieceTemplate) {
		StructureTemplateManager templates = VersionBridge.templates(level.getServer());
		StructureTemplate template = templates.getOrCreate(Identifier.withDefaultNamespace(VILLAGE_HOUSE));
		BoundingBox box = template.getBoundingBox(new StructurePlaceSettings(), HOUSE);
		SinglePoolElement element = StructurePoolElement.single(pieceTemplate).apply(StructureTemplatePool.Projection.RIGID);
		PoolElementStructurePiece piece = new PoolElementStructurePiece(templates, element, HOUSE, 0, Rotation.NONE, box,
			LiquidSettings.APPLY_WATERLOGGING);
		Structure village = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.VILLAGE_PLAINS).value();
		ChunkPos startChunk = ChunkPos.containing(HOUSE);
		level.getChunk(startChunk.x(), startChunk.z()).setStartForStructure(village, new StructureStart(village, startChunk, 0, new PiecesContainer(List.of(piece))));
		for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
			for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
				level.getChunk(x, z).addReferenceForStructure(village, startChunk.pack());
			}
		}

		return houseSpot(level);
	}

	/** Two cells side by side on the house's floor, free up to the ceiling: the workstation's and the villager's. */
	private static BlockPos[] houseSpot(ServerLevel level) {
		for (int x = 1; x <= 5; x++) {
			for (int z = 1; z <= 4; z++) {
				BlockPos station = HOUSE.offset(x, 1, z);
				BlockPos stand = station.south();
				boolean free = (level.getBlockState(station).isAir() || level.getBlockState(station).is(Blocks.GRINDSTONE))
					&& level.getBlockState(station.above()).isAir() && level.getBlockState(stand).isAir() && level.getBlockState(stand.above()).isAir()
					&& level.getBlockState(station.below()).isSolid() && level.getBlockState(stand.below()).isSolid();
				if (free) {
					return new BlockPos[] {station, stand};
				}
			}
		}

		throw new AssertionError("no free floor in the village house at " + HOUSE);
	}

	private TraderStatusPayload trade(ClientGameTestContext context, TestServerContext server, String name, TraderState state, double multiplier, double xpMultiplier) {
		server.runOnServer(s -> {
			ShopRegistry.INSTANCE.clear();
			// These scenarios are about where the villager is kept, not about how well it knows the player: the trades
			// made here so far must not show in the price (AffinityTest covers the bond's discount).
			Affinity.setPoints(this.villager(s), player(s).getUUID(), 0.0);
			this.villager(s).mobInteract(player(s), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_" + name);

		TraderStatusPayload badge = context.computeOnClient(mc -> TradeStatusBadge.current());
		require(badge != null, name + ": no status badge received");
		require(badge.traderState() == state, name + ": badge shows " + badge.traderState() + ", expected " + state);
		require(badge.pricePercent() == PriceMath.percent(multiplier), name + ": badge price " + badge.pricePercent());
		require(badge.xpPercent() == PriceMath.percent(xpMultiplier), name + ": badge experience " + badge.xpPercent());

		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			Villager villager = this.villager(s);
			require(player.containerMenu instanceof MerchantMenu, name + ": trading screen did not open");
			TradeSession session = ((FairTradeMerchant) villager).fairtrade$getSession();
			require(session != null, name + ": no trade session");
			require(session.assessment().primary() == state, name + ": state " + session.assessment().primary());
			require(Math.abs(session.multiplier() - multiplier) < 1.0E-9, name + ": multiplier " + session.multiplier() + ", expected " + multiplier);
			for (MerchantOffer offer : villager.getOffers()) {
				int base = offer.getBaseCostA().getCount();
				int expected = Mth.clamp(base + PriceMath.delta(base, multiplier), 1, offer.getBaseCostA().getMaxStackSize());
				int cost = offer.getCostA().getCount();
				require(cost == expected, name + ": " + offer.getBaseCostA() + " costs " + cost + ", expected " + expected);
			}

			// A trade in this session earns the scaled experience (the fraction is paid out at random).
			MerchantOffer offer = villager.getOffers().getFirst();
			int before = villager.getVillagerXp();
			villager.notifyTrade(offer);
			int gained = villager.getVillagerXp() - before;
			double exact = offer.getXp() * xpMultiplier;
			require(gained == (int) Math.floor(exact) || gained == (int) Math.ceil(exact),
				name + ": trade earned " + gained + " xp, expected about " + exact);
			offer.resetUses();

			player.closeContainer();
			require(villager.getTradingPlayer() == null, name + ": trade did not end");
			require(((FairTradeMerchant) villager).fairtrade$getSession() == null, name + ": session survived closing");
			requireNoSpecialPrices(villager, name);
		});
		context.waitTicks(5);
		return badge;
	}

	private void refusedTrade(ClientGameTestContext context, TestServerContext server, String name) {
		server.runOnServer(s -> {
			ShopRegistry.INSTANCE.clear();
			// These scenarios are about where the villager is kept, not about how well it knows the player: the trades
			// made here so far must not show in the price (AffinityTest covers the bond's discount).
			Affinity.setPoints(this.villager(s), player(s).getUUID(), 0.0);
			this.villager(s).mobInteract(player(s), InteractionHand.MAIN_HAND);
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_" + name);
		server.runOnServer(s -> {
			Villager villager = this.villager(s);
			require(!(player(s).containerMenu instanceof MerchantMenu), name + ": trading screen opened although the villager should refuse");
			require(villager.getTradingPlayer() == null, name + ": villager still has a trading player");
			requireNoSpecialPrices(villager, name);
		});
		context.waitTicks(5);
	}

	static void buildShop(ServerLevel level) {
		Arena.build(level, BASE, 12, false);
		level.setBlockAndUpdate(LECTERN, Blocks.LECTERN.defaultBlockState());
		level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
	}

	/** A librarian without AI, so it stays exactly where each scenario puts it. */
	static Villager spawnLibrarian(ServerLevel level) {
		return Arena.spawnVillager(level, VILLAGER_SPOT.getX() + 0.5, VILLAGER_SPOT.getY(), VILLAGER_SPOT.getZ() + 0.5,
			VillagerProfession.LIBRARIAN, LECTERN, PoiTypes.LIBRARIAN, true);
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

	/** A store (tier 3): the building (Stores), 12 bookshelves, lantern, sign and chest. */
	static void decorateShop(ServerLevel level) {
		Stores.room(level, LECTERN);
		for (int z = 2; z <= 4; z++) {
			for (int y = 0; y <= 2; y++) {
				level.setBlockAndUpdate(BASE.offset(-2, y, z), Blocks.BOOKSHELF.defaultBlockState());
				level.setBlockAndUpdate(BASE.offset(2, y, 4), Blocks.BOOKSHELF.defaultBlockState());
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
		return Arena.villager(server, this.villagerId);
	}

	private static void requireNoSpecialPrices(Villager villager, String name) {
		for (MerchantOffer offer : villager.getOffers()) {
			require(offer.getSpecialPriceDiff() == 0, name + ": special price left behind: " + offer.getSpecialPriceDiff());
		}
	}
}
