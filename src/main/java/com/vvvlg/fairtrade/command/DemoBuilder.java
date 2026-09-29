package com.vvvlg.fairtrade.command;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.version.VersionBridge;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.vehicle.boat.Boat;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;

/**
 * /fairtrade demo: builds a small showcase market around the player, to show the mod to friends. Every station has
 * a sign explaining it: shops of tier 3, 2 and 1, a villager locked in a 1x1 cell, one sitting in a boat, the market
 * board, a shop sign hanging under a lamp, beds for the night and a chest with every item of the mod.
 */
public final class DemoBuilder {
	/** Half size of the cleared square; the demo needs about 53x53 blocks and 10 of height. */
	public static final int HALF = 26;
	private static final int HEIGHT = 10;
	/** Marks the villagers and the boat the demo spawned, so building it again replaces them instead of adding more. */
	public static final String ENTITY_TAG = "fairtrade_demo";

	public static final BlockPos LIBRARY = new BlockPos(-12, 0, -12);
	/** The library's shop sign, hanging under a redstone lamp. */
	public static final BlockPos LIBRARY_SIGN = LIBRARY.offset(1, 2, -1);
	public static final BlockPos TOOLSMITH = new BlockPos(12, 0, -12);
	public static final BlockPos BUTCHER = new BlockPos(12, 0, 12);
	public static final BlockPos CELL = new BlockPos(-12, 0, 12);
	public static final BlockPos BOAT = new BlockPos(0, 0, 14);
	public static final BlockPos BOARD = new BlockPos(0, 0, -4);
	public static final BlockPos KIT = new BlockPos(-3, 0, 0);

	private DemoBuilder() {
	}

	/** Villagers that were spawned, by station name, for tests. */
	public record Result(List<Villager> villagers) {
	}

	/**
	 * What the demo would destroy: blocks that aren't air or plants in the space it clears, block entities (chests,
	 * furnaces, ...) down to its foundation, and hanging items or armor stands. Natural ground under the demo is fine.
	 */
	public static int obstructions(ServerLevel level, BlockPos origin) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-HALF, -2, -HALF), origin.offset(HALF, HEIGHT, HALF))) {
			BlockState state = level.getBlockState(pos);
			boolean above = pos.getY() >= origin.getY();
			if (level.getBlockEntity(pos) != null || (above && !state.canBeReplaced())) {
				count++;
			}
		}

		count += level.getEntitiesOfClass(Entity.class, area(origin),
			entity -> entity instanceof HangingEntity || entity instanceof ArmorStand).size();
		return count;
	}

	/** Removes the villagers and boat of a demo built here before. */
	public static void removeOldDemo(ServerLevel level, BlockPos origin) {
		for (Entity entity : level.getEntitiesOfClass(Entity.class, area(origin), entity -> entity.entityTags().contains(ENTITY_TAG))) {
			entity.discard();
		}
	}

	private static AABB area(BlockPos origin) {
		return AABB.encapsulatingFullBlocks(origin.offset(-HALF, -2, -HALF), origin.offset(HALF, HEIGHT, HALF));
	}

	/** Builds the demo with {@code origin} at the bell in the middle of the plaza. */
	public static Result build(ServerLevel level, BlockPos origin) {
		clear(level, origin);
		place(level, origin, BlockPos.ZERO, Blocks.BELL.defaultBlockState());
		place(level, origin, BOARD, board(Direction.SOUTH));
		kitChest(level, origin);

		// Store (tier 3) library, open to the plaza in the south: plank floor, a back wall of bookshelves (the
		// library a store needs), side walls with windows and a gate, a counter, lantern, shop sign, chest.
		stall(level, origin, LIBRARY, Blocks.LECTERN, true);
		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				place(level, origin, LIBRARY.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState());
			}
		}

		for (int y = 0; y <= 2; y++) {
			for (int x = -2; x <= 2; x++) {
				place(level, origin, LIBRARY.offset(x, y, -3), Blocks.BOOKSHELF.defaultBlockState());
			}

			for (int z = -2; z <= 2; z++) {
				boolean shelves = z >= -1 && z <= 1 && y <= 1;
				place(level, origin, LIBRARY.offset(-3, y, z), (shelves ? Blocks.BOOKSHELF : Blocks.SPRUCE_PLANKS).defaultBlockState());
				boolean window = y == 1 && z >= -1 && z <= 1;
				place(level, origin, LIBRARY.offset(3, y, z), (window ? Blocks.GLASS_PANE : Blocks.SPRUCE_PLANKS).defaultBlockState());
			}
		}

		// A door the villagers can open themselves.
		BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
		place(level, origin, LIBRARY.offset(3, 0, 1), door);
		place(level, origin, LIBRARY.offset(3, 1, 1), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		place(level, origin, LIBRARY.offset(-1, 0, 2), Blocks.SPRUCE_SLAB.defaultBlockState());
		place(level, origin, LIBRARY.offset(1, 0, 2), Blocks.SPRUCE_SLAB.defaultBlockState());
		place(level, origin, LIBRARY.offset(-2, 0, -2), Blocks.POTTED_FERN.defaultBlockState());
		place(level, origin, LIBRARY.offset(2, 0, 2), Blocks.LANTERN.defaultBlockState());
		place(level, origin, LIBRARY.offset(-2, 0, 2), Blocks.CHEST.defaultBlockState());
		Block shopSign = FairTradeContent.shopSign();
		if (shopSign != null) {
			// The sign hangs under a lamp over the counter and lights it while the shop is open.
			place(level, origin, LIBRARY_SIGN.above(), Blocks.REDSTONE_LAMP.defaultBlockState());
			place(level, origin, LIBRARY_SIGN, shopSign.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
		}

		// Shop (tier 2) toolsmith: roof, lantern, sign, barrel and an anvil.
		stall(level, origin, TOOLSMITH, Blocks.SMITHING_TABLE, true);
		place(level, origin, TOOLSMITH.offset(2, 0, 2), Blocks.LANTERN.defaultBlockState());
		place(level, origin, TOOLSMITH.offset(-2, 0, 2), Blocks.BARREL.defaultBlockState());
		place(level, origin, TOOLSMITH.offset(-2, 0, 0), Blocks.ANVIL.defaultBlockState());
		place(level, origin, TOOLSMITH.offset(2, 0, -1), Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 0));

		// Tier 1 butcher: a bare workstation near the bell.
		stall(level, origin, BUTCHER, Blocks.SMOKER, false);

		// Cleric locked in a glass cell next to its brewing stand.
		place(level, origin, CELL, Blocks.BREWING_STAND.defaultBlockState());
		for (int y = 0; y <= 1; y++) {
			place(level, origin, CELL.offset(-1, y, 1), Blocks.GLASS.defaultBlockState());
			place(level, origin, CELL.offset(1, y, 1), Blocks.GLASS.defaultBlockState());
			place(level, origin, CELL.offset(0, y, 2), Blocks.GLASS.defaultBlockState());
		}

		place(level, origin, CELL.offset(0, 1, 0), Blocks.GLASS.defaultBlockState());
		place(level, origin, CELL.offset(0, 2, 1), Blocks.GLASS.defaultBlockState());

		// Fletcher sitting in a boat, its fletching table next to it.
		place(level, origin, BOAT.offset(0, 0, 2), Blocks.FLETCHING_TABLE.defaultBlockState());

		// Beds for the night, one per villager.
		for (int i = 0; i < 5; i++) {
			bed(level, origin.offset(-8 + i * 4, 0, 22));
		}

		infoSign(level, origin, LIBRARY.offset(0, 0, 5), 0, "library");
		infoSign(level, origin, TOOLSMITH.offset(0, 0, 5), 0, "toolsmith");
		infoSign(level, origin, BUTCHER.offset(0, 0, -5), 8, "butcher");
		infoSign(level, origin, CELL.offset(0, 0, -5), 8, "cell");
		infoSign(level, origin, BOAT.offset(0, 0, -5), 8, "boat");
		infoSign(level, origin, KIT.offset(0, 0, 2), 8, "kit");
		infoSign(level, origin, BOARD.offset(2, 0, 0), 0, "board");

		List<Villager> villagers = new ArrayList<>();
		Villager librarian = villager(level, origin.offset(LIBRARY.offset(0, 0, 1)), VillagerProfession.LIBRARIAN, origin.offset(LIBRARY), PoiTypes.LIBRARIAN);
		librarian.getOffers().add(mendingOffer(level));
		villagers.add(librarian);
		villagers.add(villager(level, origin.offset(TOOLSMITH.offset(0, 0, 1)), VillagerProfession.TOOLSMITH, origin.offset(TOOLSMITH), PoiTypes.TOOLSMITH));
		villagers.add(villager(level, origin.offset(BUTCHER.offset(0, 0, 1)), VillagerProfession.BUTCHER, origin.offset(BUTCHER), PoiTypes.BUTCHER));
		villagers.add(villager(level, origin.offset(CELL.offset(0, 0, 1)), VillagerProfession.CLERIC, origin.offset(CELL), PoiTypes.CLERIC));
		Villager fletcher = villager(level, origin.offset(BOAT), VillagerProfession.FLETCHER, origin.offset(BOAT.offset(0, 0, 2)), PoiTypes.FLETCHER);
		Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
		if (boat != null) {
			boat.snapTo(fletcher.getX(), fletcher.getY(), fletcher.getZ());
			boat.addTag(ENTITY_TAG);
			level.addFreshEntity(boat);
			fletcher.startRiding(boat, true, true);
		}

		villagers.add(fletcher);
		return new Result(villagers);
	}

	/** Grass everywhere, a stone brick plaza and paths, and nothing above. */
	private static void clear(ServerLevel level, BlockPos origin) {
		for (int x = -HALF; x <= HALF; x++) {
			for (int z = -HALF; z <= HALF; z++) {
				boolean plaza = Math.abs(x) <= 5 && Math.abs(z) <= 5;
				boolean path = Math.abs(x) <= 1 || Math.abs(z) <= 1 || Math.abs(x) == Math.abs(z);
				BlockState floor = plaza || path ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
				level.setBlock(origin.offset(x, -2, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(origin.offset(x, -1, z), floor, Block.UPDATE_CLIENTS);
				for (int y = 0; y <= HEIGHT; y++) {
					level.setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	/** A 7x7 market stall: the workstation in the middle, oak log posts, optionally a plank roof. */
	private static void stall(ServerLevel level, BlockPos origin, BlockPos anchor, Block workstation, boolean roof) {
		place(level, origin, anchor, workstation.defaultBlockState());
		if (!roof) {
			return;
		}

		for (int x = -3; x <= 3; x += 6) {
			for (int z = -3; z <= 3; z += 6) {
				for (int y = 0; y <= 3; y++) {
					place(level, origin, anchor.offset(x, y, z), Blocks.OAK_LOG.defaultBlockState());
				}
			}
		}

		for (int x = -3; x <= 3; x++) {
			for (int z = -3; z <= 3; z++) {
				place(level, origin, anchor.offset(x, 4, z), Blocks.OAK_PLANKS.defaultBlockState());
			}
		}
	}

	private static void kitChest(ServerLevel level, BlockPos origin) {
		place(level, origin, KIT, Blocks.CHEST.defaultBlockState());
		if (!(level.getBlockEntity(origin.offset(KIT)) instanceof Container chest)) {
			return;
		}

		List<ItemStack> kit = new ArrayList<>();
		for (String id : List.of("ledger", "labor_contract", "work_schedule", "shop_sign", "market_board")) {
			BuiltInRegistries.ITEM.getOptional(FairTrade.id(id)).ifPresent(item -> kit.add(new ItemStack(item, item.getDefaultMaxStackSize() > 1 ? 4 : 1)));
		}

		kit.add(new ItemStack(Items.EMERALD, 64));
		kit.add(new ItemStack(Items.LECTERN, 2));
		kit.add(new ItemStack(Items.BOOKSHELF, 12));
		kit.add(new ItemStack(Items.LANTERN, 4));
		kit.add(new ItemStack(Items.BELL));
		for (int slot = 0; slot < kit.size(); slot++) {
			chest.setItem(slot, kit.get(slot));
		}
	}

	private static void bed(ServerLevel level, BlockPos foot) {
		BlockState bed = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
		level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
		level.setBlockAndUpdate(foot.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
	}

	/** A standing sign with four lines from the lang file (fairtrade.demo.&lt;name&gt;.1-4). */
	private static void infoSign(ServerLevel level, BlockPos origin, BlockPos offset, int rotation, String name) {
		BlockPos pos = origin.offset(offset);
		level.setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation));
		if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
			List<Component> lines = new ArrayList<>();
			for (int line = 1; line <= 4; line++) {
				lines.add(ServerText.tr("fairtrade.demo." + name + "." + line));
			}

			VersionBridge.setFrontText(sign, lines, DyeColor.BLACK, true);
			sign.setWaxed(true);
		}
	}

	private static BlockState board(Direction facing) {
		Block board = FairTradeContent.marketBoard();
		return board != null ? board.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing) : Blocks.AIR.defaultBlockState();
	}

	/** An apprentice with a little experience (so vanilla never resets it) that already claimed its workstation. */
	private static Villager villager(ServerLevel level, BlockPos pos, ResourceKey<VillagerProfession> profession, BlockPos jobSite, ResourceKey<PoiType> poi) {
		Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
		if (villager == null) {
			throw new IllegalStateException("could not create a villager");
		}

		villager.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
		villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), profession).withLevel(2));
		villager.setVillagerXp(10);
		villager.addTag(ENTITY_TAG);
		level.addFreshEntity(villager);
		villager.refreshBrain(level);
		if (level.getPoiManager().take(type -> type.is(poi), (type, p) -> p.equals(jobSite), jobSite, 1).isPresent()) {
			villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, GlobalPos.of(level.dimension(), jobSite));
		} else {
			FairTrade.LOGGER.warn("demo: {} could not claim {}", profession, jobSite);
		}

		villager.getOffers();
		return villager;
	}

	/** A Mending book, so the board's search has something to find. */
	private static MerchantOffer mendingOffer(ServerLevel level) {
		var mending = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.MENDING);
		return new MerchantOffer(new ItemCost(Items.EMERALD, 24), Optional.of(new ItemCost(Items.BOOK)),
			EnchantmentHelper.createBook(new EnchantmentInstance(mending, 1)), 12, 10, 0.2F);
	}

	private static void place(ServerLevel level, BlockPos origin, BlockPos offset, BlockState state) {
		level.setBlockAndUpdate(origin.offset(offset), state);
	}
}
