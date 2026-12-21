package com.vvvlg.fairtrade.command;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.FishSongs;
import com.vvvlg.fairtrade.fish.SingingFish;
import com.vvvlg.fairtrade.fish.SingingFishBlock;
import com.vvvlg.fairtrade.fish.SingingFishBlockEntity;
import com.vvvlg.fairtrade.fish.SongSheet;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;

/**
 * The singing fish's test zone, for {@code /fairtrade demo fish}: on a flat floor north of the player, a wall with every
 * fish (the four plain ones, the five deluxe ones, which sing as a choir) and a row of odd ones (a dead battery, one
 * nearly flat, one with a name, one on a lever, a hoarse one, one set with a clock), villagers in front to come and
 * dance; and three booths: a fish the villagers are sick of, a fish with cats round it, and a fish the village protests
 * against (as soon as its villagers are up).
 */
final class FishDemo {
	/** Half its width (x) and half its length (z), and how high it is cleared. */
	static final int HALF_X = 16;
	static final int HALF_Z = 26;
	static final int HEIGHT = 6;
	private static final String ENTITY_TAG = "fairtrade_fish_demo";
	/** The wall of fish, its fish a block south of it, the villagers who come to listen further south. */
	private static final int WALL_Z = -24;
	private static final int LISTENERS_Z = -19;
	/** The booths: the fish the village is sick of, the cats', the protest's (far enough apart not to draw each other's villagers). */
	private static final BlockPos ANNOYED = new BlockPos(-12, 0, 18);
	private static final BlockPos CATS = new BlockPos(12, 0, 18);
	private static final BlockPos PROTEST = new BlockPos(0, 0, 0);
	private static final List<FishKind> PLAIN = List.of(FishKind.COD, FishKind.SALMON, FishKind.TROPICAL, FishKind.PUFFERFISH);
	private static final List<ResourceKey<VillagerProfession>> PROFESSIONS = List.of(VillagerProfession.FISHERMAN, VillagerProfession.FARMER,
		VillagerProfession.LIBRARIAN, VillagerProfession.CLERIC, VillagerProfession.MASON);

	private FishDemo() {
	}

	/** Blocks in the way (the floor below is replaced as it is). */
	static int obstructions(ServerLevel level, BlockPos origin) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-HALF_X, 0, -HALF_Z), origin.offset(HALF_X, HEIGHT, HALF_Z))) {
			BlockState state = level.getBlockState(pos);
			if (level.getBlockEntity(pos) != null || !state.canBeReplaced()) {
				count++;
			}
		}

		return count;
	}

	/** Builds it round the origin (removing a zone built there before). */
	static void build(ServerLevel level, BlockPos origin, ServerPlayer player) {
		AABB area = AABB.encapsulatingFullBlocks(origin.offset(-HALF_X, -1, -HALF_Z), origin.offset(HALF_X, HEIGHT, HALF_Z));
		for (Entity entity : level.getEntitiesOfClass(Entity.class, area, entity -> entity.entityTags().contains(ENTITY_TAG))) {
			entity.discard();
		}

		for (int x = -HALF_X; x <= HALF_X; x++) {
			for (int z = -HALF_Z; z <= HALF_Z; z++) {
				level.setBlockAndUpdate(origin.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState());
				for (int y = 0; y <= HEIGHT; y++) {
					level.setBlockAndUpdate(origin.offset(x, y, z), Blocks.AIR.defaultBlockState());
				}
			}
		}

		FairTradeConfig.Fish config = ConfigManager.get().fish;
		long today = SingingFish.today(level);

		// The wall: the plain fish on the left, the deluxe ones on the right, the odd ones above.
		wall(level, origin.offset(-11, 0, WALL_Z), origin.offset(11, 4, WALL_Z));
		for (int i = 0; i < PLAIN.size(); i++) {
			fish(level, origin.offset(-10 + 2 * i, 1, WALL_Z + 1), PLAIN.get(i), false);
		}

		for (int i = 0; i < FishKind.values().length; i++) {
			fish(level, origin.offset(2 + 2 * i, 1, WALL_Z + 1), FishKind.values()[i], true);
		}

		fish(level, origin.offset(-10, 3, WALL_Z + 1), FishKind.COD, true).memory().charge = 0;
		fish(level, origin.offset(-8, 3, WALL_Z + 1), FishKind.SALMON, false).memory().charge = 2;
		fish(level, origin.offset(-6, 3, WALL_Z + 1), FishKind.GOLDEN, true).memory().name = "Wanda";
		// On the right, above the deluxe fish: a hoarse one (honey cures it) and one set with a clock.
		fish(level, origin.offset(4, 3, WALL_Z + 1), FishKind.PUFFERFISH, true).memory().wear = Math.max(1, config.hoarseAfter);
		fish(level, origin.offset(8, 3, WALL_Z + 1), FishKind.SALMON, true).memory().alarm = true;
		// And a radio station: the whole wall sings along with it.
		fish(level, origin.offset(10, 3, WALL_Z + 1), FishKind.TROPICAL, true).memory().radio = config.radioRadius > 0;
		// The Stalefish in the middle of the bottom row, and next to it a legend over a campfire that dries in half a minute.
		Block stalefish = FairTradeContent.stalefish();
		if (stalefish != null) {
			level.setBlockAndUpdate(origin.offset(0, 1, WALL_Z + 1), stalefish.defaultBlockState().setValue(com.vvvlg.fairtrade.fish.StalefishBlock.FACING, Direction.SOUTH));
			Block table = FairTradeContent.chessTable();
			if (table != null) {
				level.setBlockAndUpdate(origin.offset(0, 0, WALL_Z + 2), table.defaultBlockState().setValue(com.vvvlg.fairtrade.fish.ChessTableBlock.FACING, Direction.SOUTH));
			}
			SingingFishBlockEntity drying = fish(level, origin.offset(-2, 1, WALL_Z + 1), FishKind.COD, true);
			drying.memory().fame = com.vvvlg.fairtrade.core.FishFame.fameFor(Math.max(1, config.chessRank), config.fameStep);
			drying.memory().dried = Math.max(0, config.chessDrySeconds - 30);
			level.setBlockAndUpdate(origin.offset(-2, 0, WALL_Z + 1), Blocks.CAMPFIRE.defaultBlockState());
		}

		// The wall band, in the middle: it plays along with the fish around it.
		Block band = FairTradeContent.bandMember();
		if (band != null) {
			com.vvvlg.fairtrade.fish.BandKind[] kinds = com.vvvlg.fairtrade.fish.BandKind.values();
			for (int i = 0; i < kinds.length; i++) {
				level.setBlockAndUpdate(origin.offset(-1 + i, 3, WALL_Z + 1), band.defaultBlockState()
					.setValue(com.vvvlg.fairtrade.fish.BandMemberBlock.FACING, Direction.SOUTH).setValue(com.vvvlg.fairtrade.fish.BandMemberBlock.KIND, kinds[i]));
			}
		}

		BlockPos levered = origin.offset(-4, 3, WALL_Z + 1);
		fish(level, levered, FishKind.TROPICAL, false);
		level.setBlockAndUpdate(levered.east(), Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.WALL)
			.setValue(LeverBlock.FACING, Direction.SOUTH));
		for (int i = 0; i < 3; i++) {
			villager(level, origin.offset(-4 + 4 * i, 0, LISTENERS_Z), i);
		}

		// The fish the village is sick of: it sang too often today, the villagers grumble at it.
		wall(level, origin.offset(ANNOYED).offset(-1, 0, 0), origin.offset(ANNOYED).offset(1, 2, 0));
		SingingFishBlockEntity annoyed = fish(level, origin.offset(ANNOYED).offset(0, 1, 1), FishKind.SALMON, true);
		annoyed.memory().day = today;
		annoyed.memory().playsToday = config.annoyAfter + 1;
		for (int i = 0; i < 3; i++) {
			villager(level, origin.offset(ANNOYED).offset(i - 1, 0, 4), i + 1);
		}

		// The cats' fish.
		wall(level, origin.offset(CATS).offset(-1, 0, 0), origin.offset(CATS).offset(1, 2, 0));
		fish(level, origin.offset(CATS).offset(0, 1, 1), FishKind.COD, false);
		for (int i = 0; i < 2; i++) {
			Cat cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			if (cat != null) {
				BlockPos at = origin.offset(CATS).offset(4 * i - 2, 0, 6);
				cat.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180.0F, 0.0F);
				cat.setPersistenceRequired();
				cat.addTag(ENTITY_TAG);
				level.addFreshEntity(cat);
			}
		}

		// The protest: the fish woke the village on enough nights; its villagers come out as soon as they are up.
		wall(level, origin.offset(PROTEST).offset(-1, 0, 0), origin.offset(PROTEST).offset(1, 2, 0));
		SingingFishBlockEntity noisy = fish(level, origin.offset(PROTEST).offset(0, 1, 1), FishKind.PUFFERFISH, true);
		noisy.memory().wakeNights = Math.max(1, config.protestNights);
		noisy.memory().protestDay = today;
		noisy.memory().protestCulprit = player.getUUID().toString();
		for (int i = 0; i < 4; i++) {
			villager(level, origin.offset(PROTEST).offset(2 * i - 3, 0, 5), i + 2);
		}

		player.getInventory().add(new ItemStack(Items.REDSTONE, 16));
		player.getInventory().add(new ItemStack(Items.HONEY_BOTTLE, 2));
		player.getInventory().add(new ItemStack(Items.CLOCK));
		// A blank sheet of music to write a song on (right-click it in the air), and a band member of each kind.
		if (FairTradeContent.songSheet() != null) {
			player.getInventory().add(new ItemStack(FairTradeContent.songSheet(), 2));
		}

		for (com.vvvlg.fairtrade.fish.BandKind kind : com.vvvlg.fairtrade.fish.BandKind.values()) {
			player.getInventory().add(FairTradeContent.bandMember(kind));
		}

		player.getInventory().add(new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace("lightning_rod"))));
		for (FishSongs.Entry entry : FishSongs.INSTANCE.all()) {
			if (entry.song().sheet()) {
				player.getInventory().add(SongSheet.of(entry));
			}
		}
	}

	private static void wall(ServerLevel level, BlockPos from, BlockPos to) {
		for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
			level.setBlockAndUpdate(pos, Blocks.SPRUCE_PLANKS.defaultBlockState());
		}
	}

	/** A fish facing south, hung on the wall north of it. */
	private static SingingFishBlockEntity fish(ServerLevel level, BlockPos pos, FishKind kind, boolean fancy) {
		Block block = FairTradeContent.singingFish();
		if (block == null) {
			throw new IllegalStateException("the singing fish isn't registered");
		}

		level.setBlockAndUpdate(pos, block.defaultBlockState().setValue(SingingFishBlock.FACING, Direction.SOUTH).setValue(SingingFishBlock.KIND, kind)
			.setValue(SingingFishBlock.FANCY, fancy || kind == FishKind.GOLDEN));
		if (!(level.getBlockEntity(pos) instanceof SingingFishBlockEntity fish)) {
			throw new IllegalStateException("no singing fish at " + pos);
		}

		fish.setChanged();
		return fish;
	}

	private static void villager(ServerLevel level, BlockPos pos, int which) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (villager == null) {
			throw new IllegalStateException("could not create a villager");
		}

		villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 180.0F, 0.0F);
		// Some experience, so it keeps its profession without a workstation.
		ResourceKey<VillagerProfession> profession = PROFESSIONS.get(which % PROFESSIONS.size());
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), profession).withLevel(1));
		villager.setVillagerXp(1);
		villager.setPersistenceRequired();
		villager.addTag(ENTITY_TAG);
		level.addFreshEntity(villager);
	}
}
