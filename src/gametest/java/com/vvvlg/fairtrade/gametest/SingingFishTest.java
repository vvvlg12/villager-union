package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.FishScore;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.FishSongs;
import com.vvvlg.fairtrade.fish.SingingFish;
import com.vvvlg.fairtrade.fish.SingingFishBlock;
import com.vvvlg.fairtrade.fish.SingingFishBlockEntity;

import java.util.List;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The singing fish: its songs load from the datapack; a press sings the song picked (the fish turns out, a comparator
 * reads the song's number), takes a song from the battery and lies quiet after; a sneaking press picks the next song;
 * a flat battery only twitches until redstone dust charges it; a redstone signal starts it; broken, it keeps its kind
 * and its charge.
 */
public class SingingFishTest implements FabricClientGameTest {
	private static final BlockPos CENTER = new BlockPos(6, 200, 15600);
	/** The fish on the north wall, looking south at the player; a comparator reading it in front. */
	private static final BlockPos FISH = CENTER.offset(0, 0, -3);
	private static final BlockPos COMPARATOR = FISH.south();

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("forceload add -16 15584 16 15616");
			context.waitTicks(10);
			FairTradeConfig.Fish config = ConfigManager.get().fish;
			int pause = config.pauseSeconds;
			config.pauseSeconds = 0;
			try {
				this.songs();
				server.runOnServer(s -> {
					ServerLevel level = s.overworld();
					Arena.build(level, CENTER, 6, false);
					for (int x = -2; x <= 2; x++) {
						for (int y = 0; y <= 3; y++) {
							level.setBlockAndUpdate(CENTER.offset(x, y, -4), Blocks.SPRUCE_PLANKS.defaultBlockState());
						}
					}

					level.setBlockAndUpdate(FISH, FairTradeContent.singingFish().defaultBlockState()
						.setValue(SingingFishBlock.FACING, Direction.SOUTH).setValue(SingingFishBlock.KIND, FishKind.TROPICAL));
					level.setBlockAndUpdate(COMPARATOR, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH));
					require(level.getBlockEntity(FISH) instanceof SingingFishBlockEntity, "the fish has no block entity");
				});
				server.runCommand("gamemode survival @a");
				server.runCommand("tp @a 6.5 200 15599.5 180 15");
				server.runCommand("clear @a");
				context.waitTicks(20);
				context.takeScreenshot("fairtrade_fish_quiet");
				this.press(context, server, config);
				this.cycle(server);
				this.battery(context, server, config);
				this.redstone(context, server);
				this.drops(server);
			} finally {
				config.pauseSeconds = pause;
			}
		}
	}

	/** Every song the mod brings loads and has notes; the holiday one stays out on other days. */
	private void songs() {
		List<FishSongs.Entry> all = FishSongs.INSTANCE.all();
		require(all.size() >= 7, "the fish's songs didn't load: " + all.size());
		for (FishSongs.Entry entry : all) {
			require(entry.song().steps() > 0 && FishScore.parse(entry.song().voice()).length > 0, "song " + entry.id() + " has no notes");
		}

		require(all.stream().anyMatch(entry -> "fairtrade:new_year".equals(entry.song().holiday())), "the holiday song is missing");
		require(FishSongs.INSTANCE.now(false).stream().noneMatch(entry -> !entry.song().holiday().isEmpty()), "a holiday song is sung with holiday songs off");
	}

	private static SingingFishBlockEntity fish(MinecraftServer server) {
		if (server.overworld().getBlockEntity(FISH) instanceof SingingFishBlockEntity fish) {
			return fish;
		}

		throw new AssertionError("the fish is gone");
	}

	private static void use(MinecraftServer server) {
		ServerLevel level = server.overworld();
		BlockState state = level.getBlockState(FISH);
		state.useWithoutItem(level, player(server), new BlockHitResult(Vec3.atCenterOf(FISH), Direction.SOUTH, FISH, false));
	}

	private static int comparator(MinecraftServer server) {
		return server.overworld().getBlockEntity(COMPARATOR) instanceof ComparatorBlockEntity comparator ? comparator.getOutputSignal() : -1;
	}

	/** The button: the fish sings, the comparator reads song 1, the battery loses a song; then it lies quiet. */
	private void press(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		server.runOnServer(s -> {
			use(s);
			SingingFishBlockEntity fish = fish(s);
			require(fish.show().on(s.overworld().getGameTime()), "the fish didn't start singing");
			require(SingingFish.signal(fish, s.overworld().getGameTime()) == 1, "the fish's signal isn't the first song's number");
			require(fish.memory().charge == config.batterySongs - 1, "the song didn't come off the battery: " + fish.memory().charge);
			require(fish.memory().plays == 1, "the song wasn't counted");
		});
		context.waitTicks(4);
		require(server.computeOnServer(SingingFishTest::comparator) == 1, "the comparator doesn't read the song's number");
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_fish_singing");
		context.waitTicks(3);
		context.takeScreenshot("fairtrade_fish_singing_2");
		int ticks = server.computeOnServer(s -> {
			SingingFishBlockEntity fish = fish(s);
			return FishScore.showTicks(fish.show().steps, fish.show().stepTicks);
		});
		context.waitTicks(ticks);
		server.runOnServer(s -> require(!fish(s).show().on(s.overworld().getGameTime()), "the fish didn't stop singing"));
		context.waitTicks(4);
		require(server.computeOnServer(SingingFishTest::comparator) == 0, "the comparator still reads a song when the fish is quiet");
	}

	/** A sneaking press picks the next song without singing. */
	private void cycle(TestServerContext server) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			String before = fish(s).memory().song;
			player.setShiftKeyDown(true);
			use(s);
			player.setShiftKeyDown(false);
			SingingFishBlockEntity fish = fish(s);
			require(!fish.memory().song.equals(before), "a sneaking press didn't pick the next song");
			require(!fish.show().on(s.overworld().getGameTime()), "a sneaking press made the fish sing");
		});
	}

	/** A flat battery only twitches; a redstone dust charges it and is used up. */
	private void battery(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		context.waitTicks(2);
		server.runOnServer(s -> {
			SingingFishBlockEntity fish = fish(s);
			fish.memory().charge = 0;
			use(s);
			require(!fish.show().on(s.overworld().getGameTime()), "a fish with a flat battery sang");
			require(fish.show().twitch >= 0, "a fish with a flat battery didn't twitch");
			ServerPlayer player = player(s);
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.REDSTONE, 3));
			use(s);
			require(fish.memory().charge == config.chargePerDust, "the redstone dust didn't charge the battery: " + fish.memory().charge);
			require(player.getMainHandItem().getCount() == 2, "charging didn't use the redstone dust");
			player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		});
	}

	/** A redstone signal coming on starts a song. */
	private void redstone(ClientGameTestContext context, TestServerContext server) {
		context.waitTicks(2);
		server.runOnServer(s -> s.overworld().setBlockAndUpdate(FISH.above(), Blocks.REDSTONE_BLOCK.defaultBlockState()));
		context.waitTicks(3);
		server.runOnServer(s -> {
			require(fish(s).show().on(s.overworld().getGameTime()), "a redstone signal didn't start the fish");
			s.overworld().setBlockAndUpdate(FISH.above(), Blocks.AIR.defaultBlockState());
		});
		context.waitTicks(10);
		context.takeScreenshot("fairtrade_fish_redstone");
	}

	/** Broken, it drops itself with its kind and what is left in its battery. */
	private void drops(TestServerContext server) {
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			int charge = fish(s).memory().charge;
			level.destroyBlock(FISH, true, player(s));
			List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(FISH).inflate(2.0),
				item -> item.getItem().is(FairTradeContent.singingFish().asItem()));
			require(drops.size() == 1, "the fish didn't drop itself: " + drops.size());
			ItemStack stack = drops.getFirst().getItem();
			BlockItemStateProperties props = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
			require("tropical".equals(props.properties().get("kind")), "the fish lost its kind: " + props.properties());
			require(stack.has(DataComponents.CUSTOM_DATA) && stack.get(DataComponents.CUSTOM_DATA).copyTag().toString().contains(String.valueOf(charge)),
				"the fish lost its charge");
		});
	}
}
