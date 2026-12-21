package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.player;
import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.FishFame;
import com.vvvlg.fairtrade.core.FishScore;
import com.vvvlg.fairtrade.client.fish.ComposerScreen;
import com.vvvlg.fairtrade.core.CustomSong;
import com.vvvlg.fairtrade.network.SaveSongPayload;
import com.vvvlg.fairtrade.client.fish.ChessScreen;
import com.vvvlg.fairtrade.core.ChessBoard;
import com.vvvlg.fairtrade.core.FishFame;
import com.vvvlg.fairtrade.fish.Stalefish;
import com.vvvlg.fairtrade.fish.StalefishBlock;
import com.vvvlg.fairtrade.network.ChessMovePayload;
import com.vvvlg.fairtrade.network.ChessPayload;
import com.vvvlg.fairtrade.fish.BandKind;
import com.vvvlg.fairtrade.fish.BandMemberBlock;
import com.vvvlg.fairtrade.fish.BandMemberItem;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.FishProtest;
import com.vvvlg.fairtrade.fish.FishSongs;
import com.vvvlg.fairtrade.fish.SingingFish;
import com.vvvlg.fairtrade.fish.SingingFishBlock;
import com.vvvlg.fairtrade.fish.SingingFishBlockEntity;
import com.vvvlg.fairtrade.fish.SongSheet;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.union.Union;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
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
	/** Plain (crafted) fish round it: the game's own fish. */
	private static final BlockPos[] PLAIN = {FISH.west(2), FISH.east(2), FISH.west(2).above(2), FISH.east(2).above(2)};
	private static final FishKind[] PLAIN_KINDS = {FishKind.COD, FishKind.PUFFERFISH, FishKind.SALMON, FishKind.TROPICAL};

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
			// The fish here hang close: each sings alone till the choir's turn.
			int choir = config.choirRadius;
			// No fans or haters while the old steps run: every villager the same.
			boolean fishDay = config.fishDay;
			config.fishDay = false;
			double fans = config.fans;
			double haters = config.haters;
			config.fans = 0.0;
			config.haters = 0.0;
			config.choirRadius = 0;
			try {
				this.songs();
				this.songFile(context, server);
				server.runOnServer(s -> {
					ServerLevel level = s.overworld();
					Arena.build(level, CENTER, 6, false);
					for (int x = -2; x <= 2; x++) {
						for (int y = 0; y <= 3; y++) {
							level.setBlockAndUpdate(CENTER.offset(x, y, -4), Blocks.SPRUCE_PLANKS.defaultBlockState());
						}
					}

					level.setBlockAndUpdate(FISH, FairTradeContent.singingFish().defaultBlockState()
						.setValue(SingingFishBlock.FACING, Direction.SOUTH).setValue(SingingFishBlock.KIND, FishKind.TROPICAL).setValue(SingingFishBlock.FANCY, true));
					for (int i = 0; i < PLAIN.length; i++) {
						level.setBlockAndUpdate(PLAIN[i], FairTradeContent.singingFish().defaultBlockState()
							.setValue(SingingFishBlock.FACING, Direction.SOUTH).setValue(SingingFishBlock.KIND, PLAIN_KINDS[i]));
					}
					level.setBlockAndUpdate(COMPARATOR, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.NORTH));
					require(level.getBlockEntity(FISH) instanceof SingingFishBlockEntity, "the fish has no block entity");
				});
				server.runCommand("gamemode survival @a");
				server.runCommand("tp @a 6.5 200 15599.5 180 15");
				server.runCommand("clear @a");
				context.waitTicks(20);
				context.takeScreenshot("fairtrade_fish_quiet");
				this.press(context, server, config);
				this.plain(context, server, config);
				this.cycle(server);
				this.battery(context, server, config);
				this.redstone(context, server);
				this.protest(context, server);
				this.testZone(context, server);
				this.extras(context, server, config, choir);
				this.medium(context, server, config);
				this.fame(context, server, config);
				this.band(context, server, config);
				this.composer(context, server, config);
				this.stalefish(context, server, config);
				this.drops(server);
			} finally {
				config.pauseSeconds = pause;
				config.fishDay = fishDay;
				config.fans = fans;
				config.haters = haters;
				config.choirRadius = choir;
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
		// Every fish has its homeland's song: a crafted one sings only that, a deluxe one sings it first (after a holiday's).
		for (FishKind kind : FishKind.values()) {
			require(all.stream().anyMatch(entry -> entry.song().home().equals(kind.getSerializedName())), "no song of " + kind + "'s homeland");
			BlockState plain = FairTradeContent.singingFish().defaultBlockState().setValue(SingingFishBlock.KIND, kind);
			List<FishSongs.Entry> one = SingingFish.songs(plain);
			require(one.size() == 1 && one.getFirst().song().home().equals(kind.getSerializedName()), kind + ": a crafted fish sings " + one);
			List<FishSongs.Entry> every = SingingFish.songs(plain.setValue(SingingFishBlock.FANCY, true));
			require(every.stream().filter(entry -> entry.song().holiday().isEmpty()).findFirst().orElseThrow() == one.getFirst(),
				kind + ": a deluxe fish doesn't start with its homeland's song");
		}
	}

	/**
	 * A Note Block Studio song put in the config folder loads on /reload as a deluxe fish's song; a plain fish keeps its one.
	 * The file is the old format: a C major run on the harp over a bass.
	 */
	private void songFile(ClientGameTestContext context, TestServerContext server) {
		Path file = Platform.INSTANCE.configDir().resolve("fairtrade/fish_songs/fish_test_tune.nbs");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		int[] keys = {45, 47, 49, 50, 52, 54, 56, 57};
		shortLe(out, keys.length);
		shortLe(out, 2);
		for (String text : new String[] {"Test Tune", "", "", ""}) {
			string(out, text);
		}

		shortLe(out, 1000);
		out.write(0);
		out.write(10);
		out.write(4);
		for (int i = 0; i < 10; i++) {
			shortLe(out, 0);
		}

		string(out, "");
		for (int key : keys) {
			shortLe(out, 1);
			shortLe(out, 1);
			out.write(0);
			out.write(key);
			shortLe(out, 1);
			out.write(1);
			out.write(key - 12);
			shortLe(out, 0);
		}

		shortLe(out, 0);
		try {
			Files.createDirectories(file.getParent());
			Files.write(file, out.toByteArray());
			server.runCommand("reload");
			context.waitTicks(40);
			FishSongs.Entry song = FishSongs.INSTANCE.get("fairtrade:nbs/fish_test_tune");
			require(song != null, "the song file didn't load");
			require("Test Tune".equals(song.song().title()) && song.song().steps() == keys.length && song.song().parts().size() == 1,
				"the song file read wrong: " + song.song());
			BlockState plain = FairTradeContent.singingFish().defaultBlockState();
			require(SingingFish.songs(plain).size() == 1 && SingingFish.songs(plain.setValue(SingingFishBlock.FANCY, true)).contains(song),
				"only a deluxe fish sings song files");
			Files.delete(file);
		} catch (IOException e) {
			throw new AssertionError("could not write the song file", e);
		}

		server.runCommand("reload");
		context.waitTicks(40);
		require(FishSongs.INSTANCE.get("fairtrade:nbs/fish_test_tune") == null, "a taken away song file stays");
	}

	private static void shortLe(ByteArrayOutputStream out, int value) {
		out.write(value & 0xFF);
		out.write(value >> 8 & 0xFF);
	}

	private static void string(ByteArrayOutputStream out, String text) {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		shortLe(out, bytes.length);
		shortLe(out, 0);
		out.write(bytes, 0, bytes.length);
	}

	private static Cat cat(MinecraftServer server) {
		List<Cat> cats = server.overworld().getEntitiesOfClass(Cat.class, new AABB(CENTER).inflate(16));
		require(cats.size() == 1, "the cat is gone: " + cats.size());
		return cats.getFirst();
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
		// From the side: the body stays on the board, the head turns out from it.
		server.runCommand("tp @a 4.9 200 15598.7 facing 6.3 198.6 15597.4");
		context.waitTicks(3);
		context.takeScreenshot("fairtrade_fish_side");
		server.runCommand("tp @a 6.5 200 15599.5 180 15");
		int ticks = server.computeOnServer(s -> {
			SingingFishBlockEntity fish = fish(s);
			return FishScore.showTicks(fish.show().steps, fish.show().stepTicks);
		});
		context.waitTicks(ticks);
		server.runOnServer(s -> require(!fish(s).show().on(s.overworld().getGameTime()), "the fish didn't stop singing"));
		context.waitTicks(4);
		require(server.computeOnServer(SingingFishTest::comparator) == 0, "the comparator still reads a song when the fish is quiet");
	}

	/** A plain fish knows one song, a sneaking press doesn't change it, and a song costs it more battery. All of them sing at once for a look. */
	private void plain(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		server.runCommand("tp @a 6.5 200.5 15601.5 180 5");
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_fish_plain_quiet");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			require(cat != null, "no cat");
			cat.snapTo(6.5, 200.0, 15602.5, 0.0F, 0.0F);
			cat.setPersistenceRequired();
			level.addFreshEntity(cat);
			BlockPos cod = PLAIN[0];
			BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(cod), Direction.SOUTH, cod, false);
			player.setShiftKeyDown(true);
			level.getBlockState(cod).useWithoutItem(level, player, hit);
			player.setShiftKeyDown(false);
			SingingFishBlockEntity fish = (SingingFishBlockEntity) level.getBlockEntity(cod);
			require(fish != null && fish.memory().song.isEmpty(), "a plain fish picked another song");
			for (BlockPos at : PLAIN) {
				level.getBlockState(at).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
			}

			require(fish.show().on(level.getGameTime()), "a plain fish didn't sing");
			require(fish.memory().charge == config.batterySongs - config.plainCost, "a plain fish's song didn't cost it more: " + fish.memory().charge);
		});
		server.runCommand("tp @a 6.5 200.5 15601.5 180 5");
		context.waitTicks(30);
		context.takeScreenshot("fairtrade_fish_plain");
		context.waitTicks(52);
		context.takeScreenshot("fairtrade_fish_plain_chorus");
		server.runCommand("tp @a 2.9 200 15598.7 facing 4.3 198.6 15597.4");
		context.waitTicks(3);
		server.runOnServer(s -> {
			Cat cat = cat(s);
			require(cat.isInSittingPose(), "the cat didn't sit down to watch the fish: at " + cat.position() + ", " + cat.getNavigation().isDone());
			double near = Double.MAX_VALUE;
			for (BlockPos at : PLAIN) {
				near = Math.min(near, cat.distanceToSqr(Vec3.atCenterOf(at)));
			}

			require(near < 4.0 * 4.0, "the cat sat away from the fish: " + Math.sqrt(near));
		});
		context.takeScreenshot("fairtrade_fish_plain_side");
		// Until every fish is quiet again (the longest song, then the fish lying flat).
		context.waitTicks(260);
		server.runOnServer(s -> {
			Cat cat = cat(s);
			require(!cat.isInSittingPose(), "the cat still sits after the song");
			cat.discard();
		});
		server.runCommand("tp @a 6.5 200 15599.5 180 15");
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
	/**
	 * The village's protest against a fish: villagers come out with placards of the fish struck through and stand round it;
	 * the fish taken down, the protest is over and they cheer.
	 */
	/**
	 * The little things: fish near one that starts a song sing along (three of them earn an advancement), a villager is
	 * glad of its favourite song and warms to whoever played it, a honey bottle cures a hoarse fish, a clock sets one to
	 * sing at sunrise.
	 */
	private void extras(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config, int choirRadius) {
		BlockPos wall = new BlockPos(-14, 200, 15588);
		BlockPos[] choir = {wall.offset(0, 1, 1), wall.offset(2, 1, 1), wall.offset(4, 1, 1)};
		UUID fan = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			Arena.build(level, wall.offset(3, 0, 3), 4, false);
			for (int x = -1; x <= 5; x++) {
				for (int y = 0; y <= 3; y++) {
					level.setBlockAndUpdate(wall.offset(x, y, 0), Blocks.SPRUCE_PLANKS.defaultBlockState());
				}
			}

			for (BlockPos at : choir) {
				level.setBlockAndUpdate(at, FairTradeContent.singingFish().defaultBlockState().setValue(SingingFishBlock.FACING, Direction.SOUTH)
					.setValue(SingingFishBlock.KIND, FishKind.COD).setValue(SingingFishBlock.FANCY, true));
			}

			Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
			require(villager != null, "no villager");
			villager.snapTo(choir[0].getX() + 0.5, wall.getY(), choir[0].getZ() + 2.5, 180.0F, 0.0F);
			level.addFreshEntity(villager);
			Identifier favorite = SingingFish.favorite(villager);
			require(favorite != null, "the villager has no favourite song");
			// A favourite may be a song only sheets teach: the fish learned it.
			for (BlockPos at : choir) {
				((SingingFishBlockEntity) level.getBlockEntity(at)).memory().learned.add(favorite.toString());
			}

			((SingingFishBlockEntity) level.getBlockEntity(choir[0])).memory().song = favorite.toString();
			return villager.getUUID();
		});
		config.choirRadius = choirRadius;
		server.runCommand("tp @a -10.5 200 15595.5 180 10");
		context.waitTicks(10);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			SingingFish.press(level, choir[0], level.getBlockState(choir[0]), (SingingFishBlockEntity) level.getBlockEntity(choir[0]), player(s));
			long now = level.getGameTime();
			for (BlockPos at : choir) {
				require(SingingFish.signal((SingingFishBlockEntity) level.getBlockEntity(at), now) > 0, "the fish at " + at + " doesn't sing along");
			}

			AdvancementHolder advancement = s.getAdvancements().get(FairTradeAdvancements.FISH_CHOIR);
			require(advancement != null && player(s).getAdvancements().getOrStartProgress(advancement).isDone(), "no advancement for the choir");
		});
		context.waitTicks(80);
		context.takeScreenshot("fairtrade_fish_choir");
		server.runOnServer(s -> {
			Villager villager = Arena.villager(s, fan);
			require(Affinity.points(villager, player(s).getUUID()) > 0.0, "the villager didn't warm to whoever played its favourite song");
			villager.discard();

			ServerLevel level = s.overworld();
			SingingFishBlockEntity fish = (SingingFishBlockEntity) level.getBlockEntity(choir[1]);
			fish.memory().wear = Math.max(1, config.hoarseAfter);
			require(SingingFish.honey(level, choir[1], fish, player(s), new ItemStack(Items.HONEY_BOTTLE)) && fish.memory().wear == 0, "the honey didn't cure the fish");
			require(SingingFish.alarm(level, choir[1], fish, player(s)) && fish.memory().alarm, "the clock didn't set the alarm");
		});
		// The choir done, sunrise: the fish set with the clock sings.
		context.waitTicks(320);
		long clock = server.computeOnServer(s -> s.overworld().getOverworldClockTime());
		server.runCommand("time set " + (config.alarmTime + 50));
		context.waitTicks(30);
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			SingingFishBlockEntity fish = (SingingFishBlockEntity) level.getBlockEntity(choir[1]);
			require(fish.memory().lastAlarm >= 0 && SingingFish.signal(fish, level.getGameTime()) > 0, "the alarm didn't sing at sunrise");
			fish.memory().alarm = false;
		});
		server.runCommand("time set " + clock);
		server.runCommand("tp @a 6.5 200 15599.5 180 15");
	}

	/** The test zone: {@code /fairtrade demo fish} builds every fish, villagers and cats. */
	private void testZone(ClientGameTestContext context, TestServerContext server) {
		server.runCommand("tp @a 200.5 200 15600.5 180 20");
		context.waitTicks(5);
		server.runCommand("execute as @p at @p run fairtrade demo fish force");
		context.waitTicks(40);
		context.takeScreenshot("fairtrade_fish_test_zone");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			AABB zone = new AABB(160, 190, 15540, 240, 210, 15640);
			int fish = 0;
			for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(zone.minX, zone.minY, zone.minZ), BlockPos.containing(zone.maxX, zone.maxY, zone.maxZ))) {
				if (level.getBlockEntity(pos) instanceof SingingFishBlockEntity) {
					fish++;
				}
			}

			// With the Stalefish on: the legend drying over its campfire too.
			int expected = FairTradeContent.stalefish() != null ? 20 : 19;
			require(fish == expected, "the test zone has " + fish + " fish, not " + expected);
			require(level.getEntitiesOfClass(Villager.class, zone).size() == 10, "the test zone's villagers are missing");
			require(level.getEntitiesOfClass(Cat.class, zone).size() == 2, "the test zone's cats are missing");
			for (Entity entity : level.getEntitiesOfClass(Entity.class, zone, e -> !(e instanceof ServerPlayer))) {
				entity.discard();
			}
		});
		server.runCommand("tp @a 6.5 200 15599.5 180 15");
	}

	private void protest(ClientGameTestContext context, TestServerContext server) {
		BlockPos target = PLAIN[1];
		List<UUID> ids = server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			List<UUID> spawned = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				require(villager != null, "no villager");
				villager.snapTo(5.5 + i * 2, 200.0, 15603.5, 0.0F, 0.0F);
				level.addFreshEntity(villager);
				spawned.add(villager.getUUID());
			}

			require(FishProtest.start(level, target, player(s).getUUID(), true), "no protest started");
			require(FishProtest.on(level, target), "the protest isn't on");
			return spawned;
		});
		server.runCommand("tp @a 8.5 200 15605.5 180 10");
		context.waitTicks(120);
		context.takeScreenshot("fairtrade_fish_protest");
		server.runOnServer(s -> {
			for (UUID id : ids) {
				Villager villager = Arena.villager(s, id);
				require(Union.rallying(villager) != null, "a villager isn't out against the fish");
				require(FishProtest.PICTURE.equals(Union.PLACARD_PICTURE.get(villager)), "a villager's placard doesn't show the fish");
			}

			AdvancementHolder critics = s.getAdvancements().get(FairTradeAdvancements.MUSIC_CRITICS);
			require(critics != null && player(s).getAdvancements().getOrStartProgress(critics).isDone(), "no advancement for the protest");
			s.overworld().removeBlock(target, false);
		});
		context.waitTicks(30);
		server.runOnServer(s -> {
			require(!FishProtest.on(s.overworld(), target), "the protest goes on with the fish gone");
			for (UUID id : ids) {
				Villager villager = Arena.villager(s, id);
				require(Union.rallying(villager) == null, "a villager still protests");
				villager.discard();
			}
		});
		server.runCommand("tp @a 6.5 200 15599.5 180 15");
	}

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
	/**
	 * Sheets, the anthem, the radio, fans and haters: a deluxe fish learns a song from a sheet (a plain one can't), the
	 * union's anthem is sung by the fish nearest the bell and its sheet given once, the fish around a radio station sing
	 * with it, and villagers take to the fish as fans or haters by the settings.
	 */
	private void medium(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		BlockPos wall = new BlockPos(0, 200, 15588);
		BlockPos[] fish = {wall.offset(0, 1, 1), wall.offset(4, 1, 1), wall.offset(8, 1, 1)};
		int choir = config.choirRadius;
		config.choirRadius = 0;
		try {
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 9; x++) {
					for (int y = 0; y <= 2; y++) {
						level.setBlockAndUpdate(wall.offset(x, y, 0), Blocks.SPRUCE_PLANKS.defaultBlockState());
					}
				}

				for (BlockPos at : fish) {
					level.setBlockAndUpdate(at, FairTradeContent.singingFish().defaultBlockState().setValue(SingingFishBlock.FACING, Direction.SOUTH)
						.setValue(SingingFishBlock.KIND, FishKind.SALMON).setValue(SingingFishBlock.FANCY, true));
				}
			});
			// A second or so: the new fish make themselves known to the radio.
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				ServerPlayer player = player(s);
				player.getInventory().clearContent();
				SingingFishBlockEntity first = (SingingFishBlockEntity) level.getBlockEntity(fish[0]);
				BlockState state = level.getBlockState(fish[0]);
				FishSongs.Entry blues = FishSongs.INSTANCE.get("fairtrade:lighthouse_blues");
				require(blues != null && blues.song().sheet(), "the blues is not a sheet's song");
				require(!SingingFish.songs(state, first.memory()).contains(blues), "a deluxe fish knows a sheet's song before it learned it");
				ItemStack sheet = SongSheet.of(blues);
				require(SongSheet.song(sheet).equals(blues.id().toString()), "the sheet doesn't carry its song");
				SingingFishBlockEntity plain = (SingingFishBlockEntity) level.getBlockEntity(PLAIN[0]);
				SingingFish.learn(level, PLAIN[0], level.getBlockState(PLAIN[0]), plain, player, sheet);
				require(sheet.getCount() == 1 && plain.memory().learned.isEmpty(), "a plain fish learned from a sheet");
				SingingFish.learn(level, fish[0], state, first, player, sheet);
				require(sheet.isEmpty() && SingingFish.songs(state, first.memory()).contains(blues), "the deluxe fish didn't learn the sheet's song");

				// The union thanks the player at a bell by the last fish: it sings the anthem, though it never learned it.
				require(SingingFish.anthem(level, fish[2], player), "no fish sang the anthem");
				require(SingingFish.signal((SingingFishBlockEntity) level.getBlockEntity(fish[2]), level.getGameTime()) > 0, "the anthem's fish is quiet");
				SingingFish.anthemSheet(player);
				SingingFish.anthemSheet(player);
				int anthems = 0;
				for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
					ItemStack held = player.getInventory().getItem(i);
					if (held.getItem() instanceof SongSheet && SongSheet.song(held).equals(config.anthem)) {
						anthems += held.getCount();
					}
				}

				require(anthems == 1, "the anthem's sheet was given " + anthems + " times, not once");

				// The first fish a radio station: the middle one, quiet, sings with it.
				require(SingingFish.radio(level, fish[0], first, player) && first.memory().radio, "the lightning rod didn't make a radio station");
				SingingFish.press(level, fish[0], state, first, player);
				long now = level.getGameTime();
				require(SingingFish.signal(first, now) > 0, "the radio station doesn't sing");
				require(SingingFish.signal((SingingFishBlockEntity) level.getBlockEntity(fish[1]), now) > 0, "the fish near the radio station don't sing along");
				// Not a station any more: a station would lead the whole wall on Fish Day.
				first.memory().radio = false;
				player.getInventory().clearContent();

				// Fans and haters, by the settings.
				Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
				require(villager != null, "no villager");
				config.fans = 1.0;
				config.haters = 0.0;
				require(SingingFish.attitude(villager) == SingingFish.Attitude.FAN, "with every villager a fan, one isn't");
				config.fans = 0.0;
				config.haters = 1.0;
				require(SingingFish.attitude(villager) == SingingFish.Attitude.HATER, "with every villager a hater, one isn't");
				config.haters = 0.0;
			});
			context.waitTicks(10);
			context.takeScreenshot("fairtrade_fish_radio");
		} finally {
			config.choirRadius = choir;
		}
	}

	/**
	 * Fame and tours, the hit of the week and Fish Day: a finished song earns fame, a village it never sang in earns a
	 * bonus, the hit earns more, and on Fish Day every fish that did not sing yet strikes up by itself.
	 */
	private void fame(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		BlockPos wall = new BlockPos(-12, 200, 15606);
		BlockPos fish = wall.offset(0, 1, 1);
		BlockPos bell = wall.offset(5, 1, 3);
		int choir = config.choirRadius;
		config.choirRadius = 0;
		int step = config.fameStep;
		config.fameStep = 10;
		try {
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int x = -1; x <= 7; x++) {
					for (int y = 0; y <= 2; y++) {
						level.setBlockAndUpdate(wall.offset(x, y, 0), Blocks.SPRUCE_PLANKS.defaultBlockState());
					}
				}

				// A floor for the player in front of the wall.
				for (BlockPos floor : BlockPos.betweenClosed(wall.offset(-2, -1, 1), wall.offset(10, -1, 10))) {
					level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
				}

				level.setBlockAndUpdate(bell.below(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(bell, Blocks.BELL.defaultBlockState());
				level.setBlockAndUpdate(fish, FairTradeContent.singingFish().defaultBlockState().setValue(SingingFishBlock.FACING, Direction.SOUTH)
					.setValue(SingingFishBlock.KIND, FishKind.SALMON).setValue(SingingFishBlock.FANCY, true));
				require(SingingFish.hit(level) != null, "no hit of the week");
				require(SingingFish.fishDay(level) == false, "Fish Day on an ordinary day");
			});
			context.waitTicks(25);
			int[] ticks = new int[1];
			int[] before = new int[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
				FishSongs.Entry hit = SingingFish.hit(level);
				// The hit of the week, sung by a fish that knows it: it is the hit, and it ends a rank higher.
				entity.memory().learned.add(hit.id().toString());
				entity.memory().song = hit.id().toString();
				entity.memory().fame = FishFame.fameFor(1, config.fameStep) - 1;
				before[0] = entity.memory().fame;
				SingingFish.press(level, fish, level.getBlockState(fish), entity, player(s));
				require(entity.show().hit, "the hit of the week isn't marked as the hit");
				ticks[0] = FishScore.showTicks(entity.show().steps, entity.show().stepTicks);
			});
			context.waitTicks(ticks[0] + 20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
				SingingFish.Memory memory = entity.memory();
				require(memory.towns.size() == 1, "the fish's tour has " + memory.towns.size() + " stops, not 1");
				int gain = memory.fame - before[0];
				require(gain >= config.tourBonus + (int) Math.round(config.fameBase * config.hitTimes), "the song earned " + gain + " fame, too little for the hit and a new village");
				require(FishFame.rank(memory.fame, config.fameStep) >= 1, "the fish didn't rank up");
			});
			// Another song in the same village earns no more tour bonus.
			context.waitTicks(10);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
				before[0] = entity.memory().fame;
				SingingFish.press(level, fish, level.getBlockState(fish), entity, player(s));
				ticks[0] = FishScore.showTicks(entity.show().steps, entity.show().stepTicks);
			});
			context.waitTicks(ticks[0] + 20);
			server.runOnServer(s -> {
				SingingFishBlockEntity entity = (SingingFishBlockEntity) s.overworld().getBlockEntity(fish);
				require(entity.memory().towns.size() == 1, "the same village counted twice");
				require(entity.memory().fame - before[0] < config.tourBonus, "a second song in the same village earned the tour bonus again");
			});

			// Fish Day: always on for this test; a fish that has not sung today strikes up by itself, and the fish near it too.
			boolean day = config.fishDay;
			int every = config.fishDayEvery;
			int hour = config.fishDayHour;
			int length = config.fishDayLength;
			config.fishDay = true;
			config.fishDayEvery = 1;
			config.fishDayHour = 0;
			config.fishDayLength = 24000;
			try {
				server.runCommand("tp @a -9.5 200 15611.5 180 10");
				server.runOnServer(s -> {
					ServerLevel level = s.overworld();
					require(SingingFish.fishDay(level), "no Fish Day when it is always one");
					SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
				});
				context.waitTicks(60);
				server.runOnServer(s -> {
					ServerLevel level = s.overworld();
					SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
					require(entity.memory().lastFishDay >= 0 && SingingFish.signal(entity, level.getGameTime()) > 0, "the fish didn't strike up on Fish Day (day " + entity.memory().lastFishDay + ", signal " + SingingFish.signal(entity, level.getGameTime()) + ", charge " + entity.memory().charge + ", on " + entity.show().on(level.getGameTime()) + ")");
					AdvancementHolder advancement = s.getAdvancements().get(FairTradeAdvancements.FISH_DAY);
					require(advancement != null && player(s).getAdvancements().getOrStartProgress(advancement).isDone(), "no advancement for Fish Day");
				});
				context.takeScreenshot("fairtrade_fish_day");
			} finally {
				config.fishDay = day;
				config.fishDayEvery = every;
				config.fishDayHour = hour;
				config.fishDayLength = length;
			}
		} finally {
			config.choirRadius = choir;
			config.fameStep = step;
		}
	}

	/** The composer: a blank sheet opens the screen, a song written there lands on the sheet, a fish learns it and sings it; bad songs are refused. */
	private void composer(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		BlockPos wall = new BlockPos(-12, 200, 15606);
		BlockPos fish = wall.offset(0, 1, 1);
		int[] ticks = new int[1];
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			player.getInventory().clearContent();
			level.setBlockAndUpdate(fish, level.getBlockState(fish).setValue(SingingFishBlock.FANCY, true));
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(FairTradeContent.songSheet(), 2));
			require(SongSheet.blank(player.getMainHandItem()), "a new sheet is not blank");
			require(SongSheet.onUseItem(player, level, InteractionHand.MAIN_HAND) == InteractionResult.SUCCESS, "a blank sheet in the air doesn't open the composer");
			// Songs the screen would never send: no title, a note out of range, too long, no notes.
			for (SaveSongPayload bad : new SaveSongPayload[] {new SaveSongPayload("", 4, "1 2 3"), new SaveSongPayload("Bad", 4, "1 99 3"),
				new SaveSongPayload("Bad", 4, "1 ".repeat(config.composeSteps + 1).strip()), new SaveSongPayload("Bad", 4, ". . ."), new SaveSongPayload("Bad", 40, "1 2")}) {
				SongSheet.save(player, bad);
			}

			require(player.getMainHandItem().getCount() == 2 && SongSheet.blank(player.getMainHandItem()), "a bad song went on the sheet");
		});
		context.waitTicks(10);
		require(context.computeOnClient(mc -> mc.gui.screen() instanceof ComposerScreen), "the composer did not open over the network");
		context.runOnClient(mc -> {
			ComposerScreen screen = (ComposerScreen) mc.gui.screen();
			int[] tune = {12, 14, 16, 17, 19, 17, 16, 14, 12, -1, 7, 9, 12, 14, 12, 9, 7, 7, 9, 12, 16, 19, 24, 19};
			for (int i = 0; i < tune.length; i++) {
				if (tune[i] >= 0) {
					screen.toggle(i, tune[i]);
				}
			}

			screen.toggle(9, 5);
			screen.toggle(9, 5);
			screen.name("Wall Waltz");
		});
		context.waitTicks(5);
		context.takeScreenshot("fairtrade_fish_composer");
		context.runOnClient(mc -> ((ComposerScreen) mc.gui.screen()).save());
		context.waitTicks(10);
		require(context.computeOnClient(mc -> !(mc.gui.screen() instanceof ComposerScreen)), "the composer stays open after saving");
		server.runOnServer(s -> {
			ServerLevel level = s.overworld();
			ServerPlayer player = player(s);
			ItemStack written = ItemStack.EMPTY;
			int blank = 0;
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				ItemStack held = player.getInventory().getItem(i);
				if (SongSheet.blank(held)) {
					blank += held.getCount();
				} else if (SongSheet.custom(held) != null) {
					written = held;
				}
			}

			require(blank == 1, "the blank sheet was not used up (" + blank + ")");
			CustomSong song = SongSheet.custom(written);
			require(song != null && song.title().equals("Wall Waltz") && song.voice().startsWith("12 14 16 17"), "the sheet carries the wrong song: " + song);
			require(!SongSheet.blank(written) && SongSheet.onUseItem(player, level, InteractionHand.MAIN_HAND) != null, "a written sheet counts as blank");
			player.setItemInHand(InteractionHand.MAIN_HAND, written);
			require(SongSheet.onUseItem(player, level, InteractionHand.MAIN_HAND) == InteractionResult.PASS, "a written sheet opens the composer");
			SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
			BlockState state = level.getBlockState(fish);
			entity.memory().custom.clear();
			SingingFish.learn(level, fish, state, entity, player, written);
			require(entity.memory().custom.size() == 1 && written.isEmpty(), "the fish didn't learn the written song");
			FishSongs.Entry entry = SingingFish.songs(state, entity.memory()).stream().filter(e -> e.song().title().equals("Wall Waltz")).findFirst().orElse(null);
			require(entry != null && entry.id().toString().equals(entity.memory().song), "the written song isn't among the fish's songs");
			AdvancementHolder advancement = s.getAdvancements().get(FairTradeAdvancements.FISH_COMPOSER);
			require(advancement != null && player.getAdvancements().getOrStartProgress(advancement).isDone(), "no advancement for the composer");
			// Same song again: the fish knows it; and a fish keeps only so many.
			ItemStack again = SongSheet.written(song);
			SingingFish.learn(level, fish, state, entity, player, again);
			require(entity.memory().custom.size() == 1 && !again.isEmpty(), "a fish learned the same song twice");
			int most = config.composeSongs;
			for (int i = 1; i < most; i++) {
				entity.memory().custom.add((4 + i % 5) + "|1 2 3|Filler " + i);
			}

			ItemStack extra = SongSheet.written(new CustomSong("One Too Many", 4, "1 2 3"));
			SingingFish.learn(level, fish, state, entity, player, extra);
			require(entity.memory().custom.size() == most && !extra.isEmpty(), "a fish learned more songs than it keeps");
			// The written song is sung.
			entity.memory().custom.removeIf(line -> line.contains("Filler"));
			entity.memory().song = entry.id().toString();
			SingingFish.press(level, fish, state, entity, player);
			require(entity.show().on(level.getGameTime()) && entry.id().equals(entity.show().songId), "the fish didn't sing the written song");
			ticks[0] = FishScore.showTicks(entity.show().steps, entity.show().stepTicks);
		});
		context.waitTicks(ticks[0] + 20);
		server.runOnServer(s -> player(s).getInventory().clearContent());
	}

	/**
	 * The Stalefish: a legend over a lit campfire dries into it; a click opens a game of chess; the server answers a move
	 * with the fish's, refuses an illegal one, and a mate by the player wins the game and the advancement.
	 */
	private static final long[] STARTED = new long[1];
	/** The chess table in front of the Stalefish, on the floor. */
	private static final BlockPos TABLE = new BlockPos(0, 200, 15608);

	private void stalefish(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		BlockPos wall = new BlockPos(-12, 200, 15606);
		BlockPos fish = wall.offset(12, 1, 1);
		// The composer step leaves its screen open, and a screen that pauses would stop the drying.
		context.runOnClient(mc -> mc.gui.setScreen(null));
		context.waitTicks(2);
		int dry = config.chessDrySeconds;
		config.chessDrySeconds = 2;
		try {
			server.runCommand("fill -3 199 15608 3 199 15614 minecraft:stone");
			server.runCommand("tp @a -0.5 200 15611.5 180 10");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				level.setBlockAndUpdate(fish.north(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(fish.below(), Blocks.CAMPFIRE.defaultBlockState());
				level.setBlockAndUpdate(fish, FairTradeContent.singingFish().defaultBlockState().setValue(SingingFishBlock.FACING, Direction.SOUTH)
					.setValue(SingingFishBlock.FANCY, true));
				SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
				entity.memory().fame = FishFame.fameFor(FishFame.MAX_RANK, config.fameStep);
				entity.setChanged();
				STARTED[0] = level.getGameTime();
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(level.getGameTime() - STARTED[0] >= 60, "the server stood still: " + (level.getGameTime() - STARTED[0]) + " ticks, paused " + s.isPaused()
					+ ", band fish ticking " + (SingingFish.nearest(level, wall.offset(0, 1, 1), 1.0) != null));
				require(level.getBlockState(fish).getBlock() instanceof StalefishBlock, "the legend over the fire didn't dry: " + level.getBlockState(fish) + ", fire " + level.getBlockState(fish.below())
					+ (level.getBlockEntity(fish) instanceof SingingFishBlockEntity left ? ", dried " + left.memory().dried + ", fame " + left.memory().fame + ", rank " + FishFame.rank(left.memory().fame, config.fameStep) : "") + ", on " + Stalefish.enabled() + ", ticking " + (SingingFish.nearest(level, fish, 1.0) != null) + ", block " + FairTradeContent.stalefish() + ", time " + level.getGameTime() + ", hash " + fish.hashCode());
				AdvancementHolder advancement = s.getAdvancements().get(FairTradeAdvancements.STALEFISH);
				require(advancement != null && player(s).getAdvancements().getOrStartProgress(advancement).isDone(), "no advancement for the dried fish: " + advancement + ", player at " + player(s).position() + ", fish at " + fish + ", players " + level.players().size());
				// A fish not yet a legend stays a singer over the same fire.
				level.setBlockAndUpdate(fish.east(2).north(), Blocks.STONE.defaultBlockState());
				level.setBlockAndUpdate(fish.east(2).below(), Blocks.CAMPFIRE.defaultBlockState());
				level.setBlockAndUpdate(fish.east(2), FairTradeContent.singingFish().defaultBlockState().setValue(SingingFishBlock.FACING, Direction.SOUTH));
				// Without a chess table the fish won't play; with one in front of it, white sits to the south.
				Stalefish.open(player(s), fish);
				require(Stalefish.fen(player(s)) == null, "the fish played without a table");
				level.setBlockAndUpdate(TABLE, FairTradeContent.chessTable().defaultBlockState().setValue(com.vvvlg.fairtrade.fish.ChessTableBlock.FACING, Direction.SOUTH));
				com.vvvlg.fairtrade.fish.Stalefish.openAtTable(player(s), TABLE);
				require(TABLE.equals(Stalefish.table(player(s))), "the game isn't at the table");
			});
			context.waitTicks(10);
			require(context.computeOnClient(mc -> mc.gui.screen() instanceof ChessScreen), "the chess screen did not open over the network");
			// e2-e4: the fish answers, and it is white's move again.
			require(context.computeOnClient(mc -> ((ChessScreen) mc.gui.screen()).play(12, 28)), "the screen didn't send e2-e4");
			// The fish thinks a moment first: white's move is shown, black hasn't moved.
			context.waitTicks(4);
			server.runOnServer(s -> require(Stalefish.fen(player(s)).contains(" b "), "the fish answered without thinking: " + Stalefish.fen(player(s))));
			context.waitTicks(30);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				require(level.getBlockState(fish.east(2)).getBlock() instanceof SingingFishBlock, "a fish that is no legend dried");
				String fen = Stalefish.fen(player(s));
				require(fen != null && fen.contains(" w ") && !fen.equals(ChessBoard.START), "the fish didn't answer: " + fen);
				ChessBoard board = ChessBoard.fromFen(fen);
				require(board.at(28) == ChessBoard.PAWN, "white's pawn isn't on e4: " + fen);
				// Moves the rules don't allow, and a move from too far away, change nothing.
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessBoard.move(28, 44, 0)));
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessBoard.move(4, 20, 0)));
				Stalefish.move(player(s), new ChessMovePayload(fish.east(2), ChessBoard.move(11, 27, 0)));
				require(fen.equals(Stalefish.fen(player(s))), "an illegal move went through: " + Stalefish.fen(player(s)));
				require(level.getBlockEntity(TABLE) instanceof com.vvvlg.fairtrade.fish.ChessTableBlockEntity table && table.board().fen().equals(fen), "the table doesn't show the game");
			});
			context.waitTicks(5);
			context.takeScreenshot("fairtrade_stalefish_game");
			// A move, and the screen shut while the fish thinks: the answer comes, but the screen stays shut.
			require(context.computeOnClient(mc -> ((ChessScreen) mc.gui.screen()).play(11, 27)), "the screen didn't send d2-d4");
			// The game on the table, as everyone around sees it.
			context.runOnClient(mc -> mc.gui.setScreen(null));
			server.runCommand("setblock 0 200 15607 minecraft:air");
			server.runCommand("setblock 2 200 15607 minecraft:air");
			server.runCommand("kill @e[type=minecraft:item]");
			server.runCommand("tp @a 0.5 200 15610.2 180 32");
			context.waitTicks(60);
			require(context.computeOnClient(mc -> mc.gui.screen() == null), "the fish's answer opened the shut screen again");
			server.runOnServer(s -> require(!Stalefish.watching(player(s)) && Stalefish.fen(player(s)).contains(" w "), "the fish didn't answer: " + Stalefish.fen(player(s))));
			context.takeScreenshot("fairtrade_chess_table");
			server.runCommand("tp @a -0.5 200 15611.5 180 10");
			server.runOnServer(s -> Stalefish.open(player(s), fish));
			context.waitTicks(5);
			// A ginger cat at the board takes the game over: the player's moves wait, the cat plays and its win is its own.
			server.runOnServer(s -> Stalefish.openAt(player(s), fish, ChessBoard.START));
			server.runCommand("summon minecraft:cat 0.5 200 15609.5 {variant:\"minecraft:red\",NoAI:1b,Tags:[\"fairtrade_chess_cat\"]}");
			context.waitTicks(15);
			server.runOnServer(s -> {
				require(Stalefish.catPlays(player(s)), "the ginger cat didn't take the game over");
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessBoard.move(12, 28, 0)));
				require(ChessBoard.START.equals(Stalefish.fen(player(s))), "the player moved while the cat plays: " + Stalefish.fen(player(s)));
				Stalefish.openAt(player(s), fish, "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1");
			});
			context.waitTicks(80);
			server.runOnServer(s -> {
				require(Stalefish.result(player(s)) == ChessPayload.WON, "the cat didn't mate: " + Stalefish.fen(player(s)));
				AdvancementHolder cat = s.getAdvancements().get(FairTradeAdvancements.STALEFISH_CAT);
				require(cat != null && player(s).getAdvancements().getOrStartProgress(cat).isDone(), "no advancement for the cat's win");
				AdvancementHolder win = s.getAdvancements().get(FairTradeAdvancements.STALEFISH_WIN);
				require(win != null && !player(s).getAdvancements().getOrStartProgress(win).isDone(), "the cat's win counted as the player's");
				var cats = s.overworld().getEntitiesOfClass(net.minecraft.world.entity.animal.feline.Cat.class, new AABB(fish).inflate(4), c -> c.entityTags().contains("fairtrade_chess_cat"));
				require(cats.size() == 1 && cats.get(0).hasCustomName(), "the ginger cat got no name");
			});
			require(context.computeOnClient(mc -> mc.gui.screen() instanceof ChessScreen screen && !screen.data().cat().getString().isEmpty()), "the screen doesn't show the cat");
			context.takeScreenshot("fairtrade_stalefish_cat");
			server.runCommand("kill @e[tag=fairtrade_chess_cat]");
			context.waitTicks(5);
			// A mate in one for the player: the back rank.
			server.runOnServer(s -> Stalefish.openAt(player(s), fish, "6k1/5ppp/8/8/8/8/5PPP/R5K1 w - - 0 1"));
			context.waitTicks(10);
			require(context.computeOnClient(mc -> mc.gui.screen() instanceof ChessScreen screen && screen.board().at(0) == ChessBoard.ROOK), "the screen missed the new position");
			require(context.computeOnClient(mc -> ((ChessScreen) mc.gui.screen()).play(0, 56)), "the screen didn't send the mate");
			context.waitTicks(10);
			server.runOnServer(s -> {
				require(Stalefish.result(player(s)) == ChessPayload.WON, "the mate didn't win the game: " + Stalefish.fen(player(s)));
				AdvancementHolder advancement = s.getAdvancements().get(FairTradeAdvancements.STALEFISH_WIN);
				require(advancement != null && player(s).getAdvancements().getOrStartProgress(advancement).isDone(), "no advancement for beating the fish");
			});
			require(context.computeOnClient(mc -> mc.gui.screen() instanceof ChessScreen screen && screen.data().result() == ChessPayload.WON), "the screen doesn't show the win");
			context.takeScreenshot("fairtrade_stalefish_won");
			// A pawn at the far end: the screen offers what it becomes, and the server gets the knight picked.
			server.runOnServer(s -> Stalefish.openAt(player(s), fish, "7k/1P6/8/8/8/8/8/K7 w - - 0 1"));
			context.waitTicks(10);
			require(context.computeOnClient(mc -> {
				ChessScreen screen = (ChessScreen) mc.gui.screen();
				screen.click(49);
				return !screen.click(57) && screen.promoting();
			}), "the screen didn't offer a choice for the pawn");
			context.takeScreenshot("fairtrade_chess_promotion");
			require(context.computeOnClient(mc -> ((ChessScreen) mc.gui.screen()).click(49)), "the screen didn't send the knight");
			context.waitTicks(30);
			server.runOnServer(s -> require(ChessBoard.fromFen(Stalefish.fen(player(s))).at(57) == ChessBoard.KNIGHT, "the pawn didn't become a knight: " + Stalefish.fen(player(s))));
			// A draw offered: no at the start, yes two queens behind.
			server.runOnServer(s -> {
				Stalefish.openAt(player(s), fish, ChessBoard.START);
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessMovePayload.OFFER_DRAW));
				require(Stalefish.result(player(s)) == ChessPayload.PLAYING, "the fish took a draw at the start");
				Stalefish.openAt(player(s), fish, "7k/8/8/8/8/8/Q7/KQ6 w - - 0 1");
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessBoard.move(0, 9, 0)));
			});
			context.waitTicks(30);
			server.runOnServer(s -> {
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessMovePayload.OFFER_DRAW));
				require(Stalefish.result(player(s)) == ChessPayload.DRAWN, "the fish two queens behind didn't take a draw: " + Stalefish.fen(player(s)));
			});
			// A game lost with the ginger cat at the board: it sweeps the pieces off the table, all but the kings.
			server.runOnServer(s -> Stalefish.openAt(player(s), fish, ChessBoard.START));
			server.runCommand("summon minecraft:cat 0.5 200 15609.5 {variant:\"minecraft:red\",NoAI:1b,Tags:[\"fairtrade_chess_cat\"]}");
			context.waitTicks(15);
			server.runOnServer(s -> {
				require(Stalefish.catPlays(player(s)), "the ginger cat didn't come to the board");
				Stalefish.move(player(s), new ChessMovePayload(fish, ChessMovePayload.RESIGN));
				require(s.overworld().getBlockEntity(TABLE) instanceof com.vvvlg.fairtrade.fish.ChessTableBlockEntity table && table.board().fen().startsWith("4k3/8/8/8/8/8/8/4K3"),
					"the cat didn't sweep the board");
			});
			server.runCommand("kill @e[tag=fairtrade_chess_cat]");
			// The fish taken down mid-game: the game is off, and the screen says so instead of waiting.
			server.runOnServer(s -> Stalefish.openAt(player(s), fish, ChessBoard.START));
			context.waitTicks(5);
			server.runOnServer(s -> s.overworld().setBlockAndUpdate(fish, Blocks.AIR.defaultBlockState()));
			context.waitTicks(5);
			server.runOnServer(s -> require(Stalefish.result(player(s)) == ChessPayload.GONE, "the game went on without its fish"));
			require(context.computeOnClient(mc -> mc.gui.screen() instanceof ChessScreen screen && screen.data().result() == ChessPayload.GONE), "the screen still waits for the fish");
			context.runOnClient(mc -> mc.gui.setScreen(null));
		} finally {
			config.chessDrySeconds = dry;
		}
	}

	/** The wall band: a crab, a frog and a turtle near a singing fish move and play while it sings, and rest when it is over. */
	private void band(ClientGameTestContext context, TestServerContext server, FairTradeConfig.Fish config) {
		BlockPos wall = new BlockPos(-12, 200, 15606);
		BlockPos fish = wall.offset(0, 1, 1);
		BlockPos[] members = {wall.offset(2, 1, 1), wall.offset(4, 1, 1), wall.offset(6, 1, 1)};
		BandKind[] kinds = BandKind.values();
		int choir = config.choirRadius;
		config.choirRadius = 0;
		int[] ticks = new int[1];
		try {
			// The fish may still be singing from Fish Day.
			for (int i = 0; i < 40 && server.computeOnServer(s -> ((SingingFishBlockEntity) s.overworld().getBlockEntity(fish)).show().on(s.overworld().getGameTime())); i++) {
				context.waitTicks(20);
			}

			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (int i = 0; i < members.length; i++) {
					ItemStack stack = FairTradeContent.bandMember(kinds[i]);
					require(!stack.isEmpty() && BandMemberItem.kind(stack) == kinds[i], "the " + kinds[i] + " item is wrong");
					level.setBlockAndUpdate(members[i], FairTradeContent.bandMember().defaultBlockState().setValue(BandMemberBlock.FACING, Direction.SOUTH)
						.setValue(BandMemberBlock.KIND, kinds[i]));
				}

				SingingFishBlockEntity entity = (SingingFishBlockEntity) level.getBlockEntity(fish);
				entity.memory().song = "";
				SingingFish.press(level, fish, level.getBlockState(fish), entity, player(s));
				ticks[0] = FishScore.showTicks(entity.show().steps, entity.show().stepTicks);
			});
			server.runCommand("tp @a -8.5 200 15612.5 180 8");
			context.waitTicks(40);
			context.takeScreenshot("fairtrade_fish_band");
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				boolean moved = false;
				for (BlockPos at : members) {
					moved |= level.getBlockState(at).getValue(BandMemberBlock.POSE) != 0;
				}

				SingingFishBlockEntity singer = (SingingFishBlockEntity) level.getBlockEntity(fish);
				require(moved, "the band doesn't move while the fish sings (signal " + SingingFish.signal(singer, level.getGameTime()) + ", blocks " + level.getBlockState(members[0]) + ")");
				AdvancementHolder advancement = s.getAdvancements().get(FairTradeAdvancements.FISH_BAND);
				require(advancement != null && player(s).getAdvancements().getOrStartProgress(advancement).isDone(), "no advancement for the band");
			});
			context.waitTicks(ticks[0] + 20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (BlockPos at : members) {
					require(level.getBlockState(at).getValue(BandMemberBlock.POSE) == 0, "a band member is still playing after the song");
				}
			});
		} finally {
			config.choirRadius = choir;
		}
	}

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
			require("tropical".equals(props.properties().get("kind")) && "true".equals(props.properties().get("fancy")), "the fish lost its kind: " + props.properties());
			require(stack.has(DataComponents.CUSTOM_DATA) && stack.get(DataComponents.CUSTOM_DATA).copyTag().toString().contains(String.valueOf(charge)),
				"the fish lost its charge");
		});
	}
}
