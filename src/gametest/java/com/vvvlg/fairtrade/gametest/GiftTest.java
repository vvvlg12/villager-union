package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.client.union.ElderSlateScreen;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.market.Markets;
import com.vvvlg.fairtrade.network.ElderSlatePayload;
import com.vvvlg.fairtrade.trust.ElderGifts;
import com.vvvlg.fairtrade.trust.ElderSlate;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.VillageTrust;

import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.Blocks;

/**
 * Gifts to the elder: sneak and use it with a good the village needs today. A whole parcel is taken into the warehouse
 * and counts as a deed; less than a parcel, a good not asked for, a fourth parcel of the day and a parcel past the most
 * deeds the village counts stay with the player. The next day the elder takes parcels again.
 */
public class GiftTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(0, 200, 5600);
	private static final BlockPos BELL = CENTER.offset(0, 0, 3);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("tp @a 0 200 5601 0 0");
			context.waitTicks(5);
			UUID[] id = new UUID[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				Arena.build(level, CENTER, 9, true);
				level.setBlockAndUpdate(BELL, Blocks.BELL.defaultBlockState());
				BlockPos station = CENTER.offset(0, 0, -2);
				level.setBlockAndUpdate(station, Blocks.LECTERN.defaultBlockState());
				Villager villager = Arena.spawnVillager(level, station.getX() + 0.5, station.getY(), station.getZ() + 1.5, VillagerProfession.LIBRARIAN, station,
					PoiTypes.LIBRARIAN, true);
				// Two goods bought: both are what the village needs.
				MerchantOffers offers = new MerchantOffers();
				offers.add(new MerchantOffer(new ItemCost(Items.STICK, 32), new ItemStack(Items.EMERALD), 16, 0, 0.05F));
				offers.add(new MerchantOffer(new ItemCost(Items.STRING, 14), new ItemStack(Items.EMERALD), 16, 0, 0.05F));
				villager.setOffers(offers);
				villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), BELL));
				id[0] = villager.getUUID();
			});
			// Again, now the floor is there.
			server.runCommand("tp @a 0 200 5601 0 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(5);

			FairTradeConfig config = ConfigManager.get();
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				require(Elders.update(level, BELL) != null, "the village has no elder");
				Villager elder = Arena.villager(s, id[0]);
				require(Markets.at(level, BELL).needs().size() == 2, "the village needs " + Markets.at(level, BELL).needs());

				// The slate says how much makes a parcel and how many more are taken.
				ElderSlatePayload slate = ElderSlate.slate(level, BELL, elder, player);
				require(slate.gifts() == config.gifts.parcelsPerDay, "the slate says " + slate.gifts() + " parcels");
				require(slate.needs().stream().anyMatch(need -> need.is(Items.STICK) && need.getCount() == 32), "no parcel of 32 sticks: " + slate.needs());

				// Less than a parcel stays.
				require(use(player, level, elder, Items.STICK, 10) == InteractionResult.SUCCESS && held(player) == 10, "10 sticks of 32 were taken");
				// A good not asked for goes the game's own way.
				require(use(player, level, elder, Items.DIRT, 64) == InteractionResult.PASS && held(player) == 64, "dirt was a gift");
				require(deeds(level, player) == 0.0, "deeds for nothing: " + deeds(level, player));

				// A whole parcel: into the warehouse, one deed.
				long before = stock(level, Items.STICK);
				require(use(player, level, elder, Items.STICK, 40) == InteractionResult.SUCCESS && held(player) == 8, "a parcel of sticks left " + held(player));
				require(stock(level, Items.STICK) == before + 32, "the warehouse got " + (stock(level, Items.STICK) - before) + " sticks");
				require(deeds(level, player) == config.gifts.deedsPerParcel, "one parcel made " + deeds(level, player) + " deeds");

				// No more than parcels_per_day a day.
				for (int i = 1; i < config.gifts.parcelsPerDay; i++) {
					use(player, level, elder, Items.STRING, 14);
					require(held(player) == 0, "parcel " + (i + 1) + " was not taken");
				}

				require(ElderGifts.left(level, BELL, player) == 0, "parcels left after the day's: " + ElderGifts.left(level, BELL, player));
				require(use(player, level, elder, Items.STICK, 32) == InteractionResult.SUCCESS && held(player) == 32, "a parcel past the day's was taken");
				require(deeds(level, player) == config.gifts.parcelsPerDay * config.gifts.deedsPerParcel, "deeds after a day: " + deeds(level, player));
			});

			// The next day parcels are taken again.
			server.runCommand("time add 24000");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				Villager elder = Arena.villager(s, id[0]);
				require(ElderGifts.left(level, BELL, player) == config.gifts.parcelsPerDay, "the next day takes " + ElderGifts.left(level, BELL, player));
				use(player, level, elder, Items.STICK, 32);
				require(held(player) == 0, "the next day's parcel was not taken");
				player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				ElderSlate.open(player, level, elder);
			});

			for (int waited = 0; !context.computeOnClient(mc -> mc.gui.screen() instanceof ElderSlateScreen); waited += 2) {
				require(waited < 100, "the elder's slate didn't open");
				context.waitTicks(2);
			}

			context.runOnClient(mc -> ((ElderSlateScreen) mc.gui.screen()).skipAnimation());
			context.waitTicks(2);
			context.takeScreenshot("fairtrade_elder_slate_gifts");
			context.runOnClient(mc -> mc.gui.setScreen(null));

			// With as many deeds as the village counts, nothing more is taken.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				Villager elder = Arena.villager(s, id[0]);
				VillageTrust.deed(level, BELL, player, config.trust.deedsCap);
				require(ElderGifts.left(level, BELL, player) == ElderGifts.FULL, "full deeds, yet " + ElderGifts.left(level, BELL, player));
				require(use(player, level, elder, Items.STICK, 32) == InteractionResult.SUCCESS && held(player) == 32, "a parcel past full deeds was taken");
				player.setShiftKeyDown(false);
			});
		}
	}

	/** The player sneaks and uses the elder holding this many of the item. */
	private static InteractionResult use(ServerPlayer player, ServerLevel level, Villager elder, Item item, int count) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
		player.setShiftKeyDown(true);
		return ElderSlate.onUseEntity(player, level, InteractionHand.MAIN_HAND, elder, null);
	}

	private static int held(ServerPlayer player) {
		return player.getMainHandItem().getCount();
	}

	private static long stock(ServerLevel level, Item item) {
		return Markets.at(level, BELL).goods().get(BuiltInRegistries.ITEM.getKey(item)).stock();
	}

	private static double deeds(ServerLevel level, ServerPlayer player) {
		VillageTrust.View view = VillageTrust.view(level, BELL, player);
		return view != null ? view.standing().deeds() : 0.0;
	}
}
