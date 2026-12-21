package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.Ornaments;
import com.vvvlg.fairtrade.content.ShowcaseBlock;
import com.vvvlg.fairtrade.content.ShowcaseBlockEntity;
import com.vvvlg.fairtrade.content.ShowcaseTrade;
import com.vvvlg.fairtrade.content.Showcases;
import com.vvvlg.fairtrade.content.TabletModule;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Showcases: one in front of a shop of each of the 13 trades takes that trade's look and shows the first goods its
 * shopkeeper sells; a sold out offer leaves; the shopkeeper gone, it keeps the look and stands empty; away from any
 * shop it is a plain counter. Screenshots of all thirteen. The mod's creative tab, and a showcase from it in a trade's look.
 */
public class ShowcaseTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 0);
	private static final BlockPos LONELY = CENTER.offset(0, 0, 14);
	private static final int SPACING = 4;

	private record Shop(ShowcaseTrade trade, Block station, ResourceKey<VillagerProfession> profession, ResourceKey<PoiType> poi) {
	}

	private static final List<Shop> SHOPS = List.of(
		new Shop(ShowcaseTrade.ARMORER, Blocks.BLAST_FURNACE, VillagerProfession.ARMORER, PoiTypes.ARMORER),
		new Shop(ShowcaseTrade.BUTCHER, Blocks.SMOKER, VillagerProfession.BUTCHER, PoiTypes.BUTCHER),
		new Shop(ShowcaseTrade.CARTOGRAPHER, Blocks.CARTOGRAPHY_TABLE, VillagerProfession.CARTOGRAPHER, PoiTypes.CARTOGRAPHER),
		new Shop(ShowcaseTrade.CLERIC, Blocks.BREWING_STAND, VillagerProfession.CLERIC, PoiTypes.CLERIC),
		new Shop(ShowcaseTrade.FARMER, Blocks.COMPOSTER, VillagerProfession.FARMER, PoiTypes.FARMER),
		new Shop(ShowcaseTrade.FISHERMAN, Blocks.BARREL, VillagerProfession.FISHERMAN, PoiTypes.FISHERMAN),
		new Shop(ShowcaseTrade.FLETCHER, Blocks.FLETCHING_TABLE, VillagerProfession.FLETCHER, PoiTypes.FLETCHER),
		new Shop(ShowcaseTrade.LEATHERWORKER, Blocks.CAULDRON, VillagerProfession.LEATHERWORKER, PoiTypes.LEATHERWORKER),
		new Shop(ShowcaseTrade.LIBRARIAN, Blocks.LECTERN, VillagerProfession.LIBRARIAN, PoiTypes.LIBRARIAN),
		new Shop(ShowcaseTrade.MASON, Blocks.STONECUTTER, VillagerProfession.MASON, PoiTypes.MASON),
		new Shop(ShowcaseTrade.SHEPHERD, Blocks.LOOM, VillagerProfession.SHEPHERD, PoiTypes.SHEPHERD),
		new Shop(ShowcaseTrade.TOOLSMITH, Blocks.SMITHING_TABLE, VillagerProfession.TOOLSMITH, PoiTypes.TOOLSMITH),
		new Shop(ShowcaseTrade.WEAPONSMITH, Blocks.GRINDSTONE, VillagerProfession.WEAPONSMITH, PoiTypes.WEAPONSMITH)
	);

	private final List<UUID> keepers = new ArrayList<>();

	private static BlockPos showcase(int i) {
		return CENTER.offset((i - SHOPS.size() / 2) * SPACING, 0, 0);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode spectator @a");
			server.runCommand("tp @a 0 203 10 180 15");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 30, false);
				for (int i = 0; i < SHOPS.size(); i++) {
					level.setBlockAndUpdate(showcase(i).north(2), SHOPS.get(i).station().defaultBlockState());
				}
			});
			context.waitTicks(5);
			// The shopkeepers first, at work: a showcase put up in their working hours shows their goods at once (one
			// put up before them waits for its shopkeeper to come and lay them out).
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < SHOPS.size(); i++) {
					Shop shop = SHOPS.get(i);
					BlockPos station = showcase(i).north(2);
					Villager keeper = Arena.spawnVillager(level, station.getX() + 0.5, station.getY(), station.getZ() - 0.5, shop.profession(), station, shop.poi(), true);
					this.keepers.add(keeper.getUUID());
				}

				BlockState counter = FairTradeContent.showcase().defaultBlockState().setValue(ShowcaseBlock.FACING, Direction.SOUTH);
				for (int i = 0; i < SHOPS.size(); i++) {
					level.setBlockAndUpdate(showcase(i), counter);
				}

				// One far from any shop.
				level.setBlockAndUpdate(LONELY, counter);
			});
			context.waitTicks(5);

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < SHOPS.size(); i++) {
					ShowcaseBlockEntity showcase = update(level, showcase(i));
					Shop shop = SHOPS.get(i);
					ShowcaseTrade look = level.getBlockState(showcase(i)).getValue(ShowcaseBlock.TRADE);
					require(look == shop.trade(), shop.trade() + " showcase looks like " + look);
					List<ItemStack> expected = expected(Arena.villager(s, this.keepers.get(i)));
					for (int slot = 0; slot < ShowcaseBlockEntity.SLOTS; slot++) {
						ItemStack shown = showcase.shown().get(slot);
						boolean match = slot < expected.size() ? ItemStack.isSameItem(shown, expected.get(slot)) : shown.isEmpty();
						require(match, shop.trade() + " shows " + showcase.shown() + ", sells " + expected);
					}
				}

				ShowcaseBlockEntity lonely = update(level, LONELY);
				require(level.getBlockState(LONELY).getValue(ShowcaseBlock.TRADE) == ShowcaseTrade.NONE, "a showcase without a shop has a trade look");
				require(lonely.shown().stream().allMatch(ItemStack::isEmpty), "a showcase without a shop shows goods");

				// A click introduces the shopkeeper: it glows. A showcase with no shop near it introduces nobody.
				ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
				Showcases.introduce(player, level, LONELY, level.getBlockState(LONELY));
				for (UUID id : this.keepers) {
					require(!Arena.villager(s, id).hasEffect(MobEffects.GLOWING), "a shopkeeper glows before anyone clicked");
				}

				Showcases.introduce(player, level, showcase(0), level.getBlockState(showcase(0)));
				Villager armorer = Arena.villager(s, this.keepers.get(0));
				require(armorer.hasEffect(MobEffects.GLOWING), "the clicked showcase's shopkeeper does not glow");
				int ticks = armorer.getEffect(MobEffects.GLOWING).getDuration();
				require(ticks > 0 && ticks <= ConfigManager.get().marketBoard.glowSeconds * 20, "glow lasts " + ticks + " ticks");
				require(!Arena.villager(s, this.keepers.get(1)).hasEffect(MobEffects.GLOWING), "another shop's shopkeeper glows too");
			});
			context.waitTicks(10);
			singleplayer.getConnection().waitForChunksRender();
			for (int shot = -1; shot <= 1; shot++) {
				server.runCommand(String.format(Locale.ROOT, "tp @a %d 202.5 7 180 20", shot * 17));
				context.waitTicks(10);
				context.takeScreenshot("fairtrade_showcases_" + (shot + 2));
			}

			// Evening: the butcher packs its goods once it stands at the front of its showcase; morning: lays them out again.
			int butcher = 1;
			require(SHOPS.get(butcher).trade() == ShowcaseTrade.BUTCHER, "the butcher is not the second shop");
			server.runCommand("time set 13000");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(!update(level, showcase(butcher)).shown().stream().allMatch(ItemStack::isEmpty), "the goods went before the butcher came to pack them");
				Villager keeper = Arena.villager(s, this.keepers.get(butcher));
				BlockPos front = showcase(butcher).south();
				keeper.teleportTo(front.getX() + 0.5, front.getY(), front.getZ() + 0.5);
			});
			context.waitTicks(2);
			server.runOnServer(s -> require(update(s.overworld(), showcase(butcher)).shown().stream().allMatch(ItemStack::isEmpty),
				"the butcher at its showcase in the evening, the goods are still out"));
			server.runCommand("time set 3000");
			server.runOnServer(s -> require(!update(s.overworld(), showcase(butcher)).shown().stream().allMatch(ItemStack::isEmpty),
				"the butcher at its showcase in the morning, no goods laid out"));

			// The fisherman's barrel broken: the showcase keeps the fisherman's look, without goods.
			int fisherman = 5;
			require(SHOPS.get(fisherman).trade() == ShowcaseTrade.FISHERMAN, "the fisherman is not the sixth shop");
			server.runOnServer(s -> s.overworld().destroyBlock(showcase(fisherman).north(2), false));
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ShowcaseBlockEntity showcase = update(level, showcase(fisherman));
				require(level.getBlockState(showcase(fisherman)).getValue(ShowcaseBlock.TRADE) == ShowcaseTrade.FISHERMAN, "the shop gone, the look went too");
				require(showcase.shown().stream().allMatch(ItemStack::isEmpty), "the shop gone, goods still on show");
			});

			// The librarian's first offer sold out leaves the showcase; the librarian gone, the look stays and the goods go.
			int librarian = 8;
			require(SHOPS.get(librarian).trade() == ShowcaseTrade.LIBRARIAN, "the librarian is not the ninth shop");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Villager keeper = Arena.villager(s, this.keepers.get(librarian));
				keeper.getOffers().getFirst().setToOutOfStock();
				ShowcaseBlockEntity showcase = update(level, showcase(librarian));
				List<ItemStack> expected = expected(keeper);
				for (int slot = 0; slot < expected.size(); slot++) {
					require(ItemStack.isSameItem(showcase.shown().get(slot), expected.get(slot)), "with its first offer sold out the librarian shows "
						+ showcase.shown() + ", sells " + expected);
				}

				keeper.teleportTo(keeper.getX(), keeper.getY(), keeper.getZ() - ConfigManager.get().shops.showcaseKeeperRadius - 20);
			});
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ShowcaseBlockEntity showcase = update(level, showcase(librarian));
				require(level.getBlockState(showcase(librarian)).getValue(ShowcaseBlock.TRADE) == ShowcaseTrade.LIBRARIAN, "the librarian gone, the look changed");
				require(showcase.shown().stream().allMatch(ItemStack::isEmpty), "the librarian gone, its goods are still on show: " + showcase.shown());
			});

			// The mod's creative tab: its things, then a showcase in each trade's look, which goes up in that look and
			// keeps it far from any shop of that trade.
			context.runOnClient(client -> {
				CreativeModeTab tab = BuiltInRegistries.CREATIVE_MODE_TAB.getValue(FairTradeContent.TAB);
				require(tab != null, "the mod has no creative tab");
				tab.buildContents(new CreativeModeTab.ItemDisplayParameters(client.level.enabledFeatures(), true, client.level.registryAccess()));
				require(tab.getDisplayItems().size() == 8 + TabletModule.values().length + FairTradeContent.firs().size() + 1 + Ornaments.Kind.values().length
					+ com.vvvlg.fairtrade.fish.FishKind.values().length * 2 - 1 + com.vvvlg.fairtrade.fish.BandKind.values().length + 1 + SHOPS.size(),
					"the creative tab holds " + tab.getDisplayItems());
			});
			BlockPos placed = LONELY.east(3);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ItemStack stack = FairTradeContent.showcase(ShowcaseTrade.LIBRARIAN);
				require(stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().size() == 1, "the showcase has no hint: " + stack.get(DataComponents.LORE));
				InteractionResult result = ((BlockItem) stack.getItem()).place(new BlockPlaceContext(level, null, InteractionHand.MAIN_HAND, stack,
					new BlockHitResult(Vec3.atCenterOf(placed.below()), Direction.UP, placed.below(), false)));
				require(result.consumesAction(), "the librarian's showcase from the creative tab can't be put up: " + result);
				update(level, placed);
				require(level.getBlockState(placed).getValue(ShowcaseBlock.TRADE) == ShowcaseTrade.LIBRARIAN,
					"the librarian's showcase went up as " + level.getBlockState(placed));
			});
		}
	}

	private static ShowcaseBlockEntity update(ServerLevel level, BlockPos pos) {
		require(level.getBlockEntity(pos) instanceof ShowcaseBlockEntity, "no showcase block entity at " + pos.toShortString());
		ShowcaseBlockEntity showcase = (ShowcaseBlockEntity) level.getBlockEntity(pos);
		Showcases.update(level, pos, level.getBlockState(pos), showcase, ConfigManager.get());
		return showcase;
	}

	/** What the shopkeeper's showcase should show: its first goods on sale. */
	private static List<ItemStack> expected(Villager keeper) {
		List<ItemStack> goods = new ArrayList<>();
		int slots = Math.min(ConfigManager.get().shops.showcaseItems, ShowcaseBlockEntity.SLOTS);
		for (MerchantOffer offer : keeper.getOffers()) {
			if (goods.size() < slots && Showcases.sells(offer)) {
				goods.add(offer.getResult());
			}
		}

		// A novice that only buys: what it buys.
		if (goods.isEmpty()) {
			for (MerchantOffer offer : keeper.getOffers()) {
				if (goods.size() < slots && !offer.isOutOfStock() && !offer.getBaseCostA().is(Items.EMERALD)) {
					goods.add(offer.getBaseCostA());
				}
			}
		}

		return goods;
	}
}
