package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.client.market.MarketBoardScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.market.MarketListing;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;


/**
 * The market board in a real client: five tier 3 shops of different professions around a bell, the board opened
 * with a real right-click, the search, a click on a trader (glow + advancements), the bell requirement, and a novice
 * whose offers the board generated still re-rolling when its lectern is replaced.
 */
public class MarketBoardTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);
	private static final BlockPos BOARD = CENTER.offset(0, 0, -3);
	/** Player stands north of the board, facing south at its front. */
	private static final String PLAYER_AT_BOARD = "tp @a 0.5 200 -6.5 0 20";

	private static final BlockPos NOVICE_LECTERN = CENTER.offset(-8, 0, 30);
	private static final BlockPos NO_BELL_BOARD = new BlockPos(400, 200, 400);

	private final List<UUID> shopkeepers = new ArrayList<>();
	private UUID librarianId;
	private UUID noviceId;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 40, false);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(NOVICE_LECTERN, Blocks.LECTERN.defaultBlockState());
				Shop.ALL.forEach(shop -> shop.build(level));
			});
			server.runCommand(PLAYER_AT_BOARD);
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (Shop shop : Shop.ALL) {
					Villager villager = shop.spawn(level);
					this.shopkeepers.add(villager.getUUID());
					if (shop.profession == VillagerProfession.LIBRARIAN) {
						this.librarianId = villager.getUUID();
						villager.setOffers(mendingOffers(level));
					}
				}

				// A novice nobody has talked to: its offers don't exist until something asks for them.
				Villager novice = Arena.spawnVillager(level, NOVICE_LECTERN.getX() + 0.5, 200, NOVICE_LECTERN.getZ() - 0.5,
					VillagerProfession.LIBRARIAN, NOVICE_LECTERN, PoiTypes.LIBRARIAN, false);
				novice.setVillagerXp(0);
				novice.overrideOffers(null);
				this.noviceId = novice.getUUID();
			});
			server.runCommand("setblock 0 200 -3 fairtrade:market_board[facing=north]");
			context.waitTicks(10);

			this.openBoard(context, server);
			this.searchAndLocate(context, server);
			this.noBell(context, server);
			this.reroll(context, server);
		}
	}

	/** Right-click on the board: the screen lists all six traders and the union advancement is granted. */
	private void openBoard(ClientGameTestContext context, TestServerContext server) {
		context.getInput().lookAt(BOARD);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_market_board");

		List<MarketListing> listings = context.computeOnClient(mc ->
			mc.gui.screen() instanceof MarketBoardScreen screen ? screen.visibleListings() : null);
		require(listings != null, "the market board screen did not open");
		require(listings.size() == Shop.ALL.size() + 1, "board lists " + listings.size() + " traders, expected " + (Shop.ALL.size() + 1));
		long topTier = listings.stream().filter(listing -> listing.tier() == 3).count();
		require(topTier == Shop.ALL.size(), "board shows " + topTier + " tier 3 shops, expected " + Shop.ALL.size());
		require(listings.stream().allMatch(listing -> !listing.offers().isEmpty()), "a trader is listed without offers");

		server.runOnServer(s -> {
			require(Arena.villager(s, this.noviceId).getVillagerXp() == 0, "opening the board changed the novice's experience");
			require(FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.UNION_APPROVES),
				"five tier 3 professions on the board did not grant The Union Approves");
			require(!FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.WHERE_IS_MY_LIBRARIAN),
				"Where's My Librarian? granted before anyone was located");
		});
	}

	/** Search for Mending, click the one librarian that sells it: it glows and the player gets the advancement. */
	private void searchAndLocate(ClientGameTestContext context, TestServerContext server) {
		context.getInput().typeChars("mending");
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_market_board_search");
		List<MarketListing> found = context.computeOnClient(mc -> ((MarketBoardScreen) mc.gui.screen()).visibleListings());
		int librarianEntity = server.computeOnServer(s -> Arena.villager(s, this.librarianId).getId());
		// The novice's random first book is Mending once in ~50 worlds, so it may show up too, but farther away.
		require(!found.isEmpty() && found.size() <= 2, "searching for mending found " + found.size() + " traders");
		require(found.getFirst().entityId() == librarianEntity, "the librarian selling Mending is not the first search result");

		double[] cursor = context.computeOnClient(mc -> {
			int[] row = ((MarketBoardScreen) mc.gui.screen()).rowCenter(0);
			double scale = (double) mc.getWindow().getScreenWidth() / mc.getWindow().getGuiScaledWidth();
			return new double[] {row[0] * scale, row[1] * scale};
		});
		context.getInput().setCursorPos(cursor[0], cursor[1]);
		context.getInput().pressMouse(InputConstants.MOUSE_BUTTON_LEFT);
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_market_board_glow");

		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the board screen stayed open after picking a trader");
		server.runOnServer(s -> {
			Villager librarian = Arena.villager(s, this.librarianId);
			require(librarian.hasEffect(MobEffects.GLOWING), "the picked librarian does not glow");
			int ticks = librarian.getEffect(MobEffects.GLOWING).getDuration();
			require(ticks > 0 && ticks <= ConfigManager.get().marketBoard.glowSeconds * 20, "glow lasts " + ticks + " ticks");
			for (UUID id : this.shopkeepers) {
				if (!id.equals(this.librarianId)) {
					require(!Arena.villager(s, id).hasEffect(MobEffects.GLOWING), "a trader nobody picked glows");
				}
			}

			require(FairTradeAdvancements.isDone(player(s), FairTradeAdvancements.WHERE_IS_MY_LIBRARIAN),
				"locating a trader did not grant Where's My Librarian?");
		});
	}

	/** Without a bell in range the board refuses and no screen opens. */
	private void noBell(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Arena.build(s.overworld(), NO_BELL_BOARD, 4, false);
			s.overworld().setBlockAndUpdate(NO_BELL_BOARD, Blocks.AIR.defaultBlockState());
		});
		server.runCommand("setblock 400 200 400 fairtrade:market_board[facing=north]");
		server.runCommand("tp @a 400.5 200 396.5 0 20");
		context.waitTicks(40);
		context.getInput().lookAt(NO_BELL_BOARD);
		context.waitTicks(2);
		context.getInput().pressKey(options -> options.keyUse);
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_market_board_no_bell");
		require(context.computeOnClient(mc -> mc.gui.screen() == null), "the board opened without a bell nearby");
		server.runCommand(PLAYER_AT_BOARD);
		context.waitTicks(20);
	}

	/**
	 * The board generated the novice's offers. Replacing its lectern must still re-roll them the vanilla way: without
	 * a job site and without experience it drops its profession (and the offers), then takes the lectern again.
	 */
	private void reroll(ClientGameTestContext context, TestServerContext server) {
		server.runOnServer(s -> {
			Villager novice = Arena.villager(s, this.noviceId);
			require(!novice.getOffers().isEmpty(), "the board did not generate the novice's offers");
			s.overworld().setBlockAndUpdate(NOVICE_LECTERN, Blocks.AIR.defaultBlockState());
		});

		this.waitFor(context, server, 600, s -> Arena.villager(s, this.noviceId).getVillagerData().profession().is(VillagerProfession.NONE),
			"the novice kept its profession after losing its lectern");
		server.runOnServer(s -> {
			require(Arena.villager(s, this.noviceId).getOffers().isEmpty(), "the novice kept its old offers without a profession");
			s.overworld().setBlockAndUpdate(NOVICE_LECTERN, Blocks.LECTERN.defaultBlockState());
		});

		this.waitFor(context, server, 1200, s -> Arena.villager(s, this.noviceId).getVillagerData().profession().is(VillagerProfession.LIBRARIAN),
			"the novice did not take the new lectern");
		server.runOnServer(s -> require(!Arena.villager(s, this.noviceId).getOffers().isEmpty(), "the re-rolled librarian has no offers"));
	}

	private void waitFor(ClientGameTestContext context, TestServerContext server, int maxTicks,
		Predicate<MinecraftServer> condition, String failure) {
		for (int waited = 0; waited < maxTicks; waited += 10) {
			if (server.computeOnServer(condition::test)) {
				return;
			}

			context.waitTicks(10);
		}

		throw new AssertionError(failure);
	}

	/** Paper for emeralds, plus a Mending book that the search should find. */
	private static MerchantOffers mendingOffers(ServerLevel level) {
		MerchantOffers offers = new MerchantOffers();
		offers.add(new MerchantOffer(new ItemCost(Items.PAPER, 24), new ItemStack(Items.EMERALD), 16, 2, 0.05F));
		var mending = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
		offers.add(new MerchantOffer(new ItemCost(Items.EMERALD, 30), Optional.of(new ItemCost(Items.BOOK)),
			EnchantmentHelper.createBook(new EnchantmentInstance(mending, 1)), 12, 5, 0.2F));
		return offers;
	}

	/**
	 * A store (tier 3): the building (Stores), lantern, sign and chest, the trade decor and the profession's
	 * signature items (a library, ice, a second cauldron, a log to cut sticks from, holy water).
	 *
	 * @param anchor  the workstation; the villager stands north of it
	 */
	private record Shop(BlockPos anchor, Block workstation, ResourceKey<VillagerProfession> profession, ResourceKey<PoiType> poi,
		List<BlockPos> decorOffsets, Block decor, Map<BlockPos, Block> signature) {
		static final List<Shop> ALL = List.of(
			new Shop(new BlockPos(-20, 200, -20), Blocks.LECTERN, VillagerProfession.LIBRARIAN, PoiTypes.LIBRARIAN,
				List.of(new BlockPos(-2, 0, 2), new BlockPos(-2, 1, 2), new BlockPos(-2, 0, 3), new BlockPos(-2, 1, 3), new BlockPos(-2, 0, 1), new BlockPos(-2, 1, 1)),
				Blocks.BOOKSHELF,
				Map.of(new BlockPos(-2, 2, 1), Blocks.BOOKSHELF, new BlockPos(-2, 2, 2), Blocks.BOOKSHELF, new BlockPos(-2, 2, 3), Blocks.BOOKSHELF,
					new BlockPos(2, 0, 3), Blocks.BOOKSHELF, new BlockPos(2, 1, 3), Blocks.BOOKSHELF, new BlockPos(2, 2, 3), Blocks.BOOKSHELF)),
			new Shop(new BlockPos(0, 200, -20), Blocks.SMOKER, VillagerProfession.BUTCHER, PoiTypes.BUTCHER,
				List.of(new BlockPos(-2, 2, 2), new BlockPos(-2, 1, 2)), Blocks.IRON_CHAIN,
				Map.of(new BlockPos(-2, 0, 1), Blocks.PACKED_ICE, new BlockPos(-1, 0, 3), Blocks.PACKED_ICE)),
			new Shop(new BlockPos(20, 200, -20), Blocks.CAULDRON, VillagerProfession.LEATHERWORKER, PoiTypes.LEATHERWORKER,
				List.of(new BlockPos(-2, 0, 2), new BlockPos(-2, 0, 3)), Blocks.CARPET.pick(DyeColor.WHITE),
				Map.of(new BlockPos(-1, 0, 3), Blocks.CAULDRON)),
			new Shop(new BlockPos(-20, 200, 20), Blocks.FLETCHING_TABLE, VillagerProfession.FLETCHER, PoiTypes.FLETCHER,
				List.of(new BlockPos(-2, 0, 2)), Blocks.TARGET,
				Map.of(new BlockPos(-1, 0, 3), Blocks.OAK_LOG)),
			new Shop(new BlockPos(20, 200, 20), Blocks.BREWING_STAND, VillagerProfession.CLERIC, PoiTypes.CLERIC,
				List.of(new BlockPos(-2, 0, 2), new BlockPos(-2, 0, 3)), Blocks.CANDLE,
				Map.of(new BlockPos(-1, 0, 3), Blocks.WATER_CAULDRON))
		);

		void build(ServerLevel level) {
			Stores.room(level, this.anchor);
			level.setBlockAndUpdate(this.anchor, this.workstation.defaultBlockState());
			for (BlockPos offset : this.decorOffsets) {
				level.setBlockAndUpdate(this.anchor.offset(offset), this.decor.defaultBlockState());
			}

			this.signature.forEach((offset, block) -> level.setBlockAndUpdate(this.anchor.offset(offset), block.defaultBlockState()));

			level.setBlockAndUpdate(this.anchor.offset(1, 0, 1), Blocks.LANTERN.defaultBlockState());
			level.setBlockAndUpdate(this.anchor.offset(2, 0, 0), Blocks.OAK_SIGN.defaultBlockState());
			level.setBlockAndUpdate(this.anchor.offset(2, 0, 2), Blocks.CHEST.defaultBlockState());
			for (int x = -3; x <= 3; x++) {
				for (int z = -3; z <= 4; z++) {
					level.setBlockAndUpdate(this.anchor.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
				}
			}
		}

		Villager spawn(ServerLevel level) {
			return Arena.spawnVillager(level, this.anchor.getX() + 0.5, this.anchor.getY(), this.anchor.getZ() - 0.5,
				this.profession, this.anchor, this.poi, true);
		}
	}
}
