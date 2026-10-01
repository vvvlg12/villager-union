package com.vvvlg.fairtrade.command;

import com.vvvlg.fairtrade.content.FairTradeContent;

import java.util.List;
import java.util.function.BiConsumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The demo's workshops: a store (tier 3) for each of the 13 professions with every station of its trade, so its
 * villager goes round all of them (see WorkSteps). Each is a small building open to the street over a counter with
 * the workstation in it: walls with two windows and a door, a roof with a lantern under it, a floor, a chest, a bed,
 * and a shop sign under a lamp over the counter. The stations stand along the side and back walls, the villager
 * works between them.
 *
 * <p>Coordinates are the workshop's own: the workstation at 0,0,0, the street to the north (-z), x from -4 to 4
 * and z from -1 to 5 inside the walls, the roof at y 4. {@link Frame} turns them to where the workshop stands.
 */
public final class Workshops {
	/** The building's extent around the workstation, roof and overhang included. */
	public static final BlockPos MIN = new BlockPos(-5, -1, -2);
	public static final BlockPos MAX = new BlockPos(5, 4, 6);
	/** Where the villager stands behind its counter. */
	public static final BlockPos COUNTER = new BlockPos(0, 0, 1);
	/** The shop sign over the counter, under its lamp. */
	public static final BlockPos SIGN = new BlockPos(2, 2, -1);
	/** The sign in the street saying what the villager does. */
	public static final BlockPos INFO = new BlockPos(-3, 0, -2);

	private Workshops() {
	}

	/** What a workshop is built of. */
	public record Materials(Block floor, Block wall, Block pillar, Block roof, Block counter, Block door) {
	}

	/**
	 * One workshop.
	 *
	 * @param id        the profession's id path, for the info sign's text
	 * @param goods     what its villager sells in the demo if its own offers sell nothing (a cartographer that rolled
	 *                  only a purchase): something to make while you watch
	 * @param stations  places the stations of its trade
	 */
	public record Workshop(String id, ResourceKey<VillagerProfession> profession, ResourceKey<PoiType> poi, Block workstation, Item goods,
		Materials materials, BiConsumer<ServerLevel, Frame> stations) {
	}

	/** Where a workshop stands: its workstation, and how it is turned (none: the street to the north). */
	public record Frame(BlockPos origin, Rotation rotation) {
		public BlockPos pos(int x, int y, int z) {
			return this.origin.offset(new BlockPos(x, y, z).rotate(this.rotation));
		}

		public BlockPos pos(BlockPos local) {
			return this.origin.offset(local.rotate(this.rotation));
		}

		void set(ServerLevel level, int x, int y, int z, BlockState state) {
			level.setBlockAndUpdate(this.pos(x, y, z), state.rotate(this.rotation));
		}

		void set(ServerLevel level, int x, int y, int z, Block block) {
			this.set(level, x, y, z, block.defaultBlockState());
		}
	}

	// ---- The trades ----------------------------------------------------------------------------------------------
	// Free spots for stations: -3,0,1 and -3,0,2 by the west wall (the villager stands east of them), -2..2,0,4 by
	// the back wall (it stands north of them). The bed takes -3,0,3..4, the chest 3,0,1, the door 4,0..1,3.

	public static final List<Workshop> ALL = List.of(
		new Workshop("weaponsmith", VillagerProfession.WEAPONSMITH, PoiTypes.WEAPONSMITH, Blocks.GRINDSTONE, Items.IRON_SWORD,
			new Materials(Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.STONE_BRICK_SLAB, Blocks.DARK_OAK_DOOR),
			(level, f) -> {
				forge(level, f);
				f.set(level, 2, 0, 4, facing(Blocks.FURNACE, Direction.NORTH));
			}),
		new Workshop("armorer", VillagerProfession.ARMORER, PoiTypes.ARMORER, Blocks.BLAST_FURNACE, Items.IRON_CHESTPLATE,
			new Materials(Blocks.SMOOTH_STONE, Blocks.BRICKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SMOOTH_STONE_SLAB, Blocks.SPRUCE_DOOR),
			(level, f) -> {
				forge(level, f);
				f.set(level, 2, 0, 4, floorGrindstone());
			}),
		new Workshop("toolsmith", VillagerProfession.TOOLSMITH, PoiTypes.TOOLSMITH, Blocks.SMITHING_TABLE, Items.IRON_PICKAXE,
			new Materials(Blocks.POLISHED_DEEPSLATE, Blocks.DEEPSLATE_BRICKS, Blocks.OAK_LOG, Blocks.OAK_PLANKS, Blocks.POLISHED_DEEPSLATE_SLAB, Blocks.OAK_DOOR),
			(level, f) -> {
				forge(level, f);
				f.set(level, 2, 0, 4, floorGrindstone());
				f.set(level, -2, 0, 4, facing(Blocks.FURNACE, Direction.NORTH));
			}),
		new Workshop("librarian", VillagerProfession.LIBRARIAN, PoiTypes.LIBRARIAN, Blocks.LECTERN, Items.BOOKSHELF,
			new Materials(Blocks.OAK_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_DOOR),
			(level, f) -> {
				// The back wall is the library.
				for (int x = -3; x <= 3; x++) {
					for (int y = 0; y <= 2; y++) {
						f.set(level, x, y, 5, Blocks.BOOKSHELF);
					}
				}

				f.set(level, 2, 0, 4, facing(Blocks.CHISELED_BOOKSHELF, Direction.NORTH));
				for (int z = 1; z <= 2; z++) {
					f.set(level, -3, 0, z, Blocks.BOOKSHELF);
					f.set(level, -3, 1, z, Blocks.BOOKSHELF);
				}

				f.set(level, -3, 2, 1, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
			}),
		new Workshop("cartographer", VillagerProfession.CARTOGRAPHER, PoiTypes.CARTOGRAPHER, Blocks.CARTOGRAPHY_TABLE, Items.MAP,
			new Materials(Blocks.BIRCH_PLANKS, Blocks.TERRACOTTA, Blocks.BIRCH_LOG, Blocks.BIRCH_PLANKS, Blocks.BIRCH_SLAB, Blocks.BIRCH_DOOR),
			(level, f) -> {
				// Maps on the back wall, the atlas on a shelf, paper in a barrel.
				f.set(level, -1, 2, 4, facing(Blocks.WALL_BANNER.pick(DyeColor.BLUE), Direction.NORTH));
				f.set(level, 1, 2, 4, facing(Blocks.WALL_BANNER.pick(DyeColor.YELLOW), Direction.NORTH));
				f.set(level, 0, 0, 4, facing(Blocks.OAK_SHELF, Direction.NORTH));
				f.set(level, -3, 0, 1, facing(Blocks.BARREL, Direction.UP));
			}),
		new Workshop("cleric", VillagerProfession.CLERIC, PoiTypes.CLERIC, Blocks.BREWING_STAND, Items.REDSTONE,
			new Materials(Blocks.POLISHED_DIORITE, Blocks.SMOOTH_QUARTZ, Blocks.BIRCH_LOG, Blocks.CHERRY_PLANKS, Blocks.QUARTZ_SLAB, Blocks.CHERRY_DOOR),
			(level, f) -> {
				f.set(level, -3, 0, 1, fullCauldron());
				f.set(level, 1, 0, 4, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3));
				f.set(level, 2, 0, 4, Blocks.DYED_CANDLE.pick(DyeColor.PURPLE).defaultBlockState().setValue(BlockStateProperties.CANDLES, 2));
			}),
		new Workshop("fisherman", VillagerProfession.FISHERMAN, PoiTypes.FISHERMAN, Blocks.BARREL, Items.COOKED_COD,
			new Materials(Blocks.SPRUCE_PLANKS, Blocks.OAK_PLANKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.OAK_SLAB, Blocks.OAK_DOOR),
			(level, f) -> {
				// A pond sunk in the floor, a campfire to smoke the catch, a barrel to pack it in.
				f.set(level, -3, -1, 1, Blocks.WATER);
				f.set(level, -3, -1, 2, Blocks.WATER);
				f.set(level, 0, 0, 4, Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT, false));
				f.set(level, 2, 0, 4, facing(Blocks.BARREL, Direction.UP));
			}),
		new Workshop("butcher", VillagerProfession.BUTCHER, PoiTypes.BUTCHER, Blocks.SMOKER, Items.COOKED_PORKCHOP,
			new Materials(Blocks.POLISHED_GRANITE, Blocks.MUD_BRICKS, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_PLANKS, Blocks.MUD_BRICK_SLAB, Blocks.DARK_OAK_DOOR),
			(level, f) -> {
				// Ice for a cold store, meat hooks on chains from the roof.
				f.set(level, -3, 0, 1, Blocks.PACKED_ICE);
				f.set(level, -2, 0, 4, Blocks.BLUE_ICE);
				for (int y = 1; y <= 3; y++) {
					f.set(level, 0, y, 4, Blocks.IRON_CHAIN);
				}
			}),
		new Workshop("farmer", VillagerProfession.FARMER, PoiTypes.FARMER, Blocks.COMPOSTER, Items.BREAD,
			new Materials(Blocks.ACACIA_PLANKS, Blocks.STRIPPED_OAK_LOG, Blocks.OAK_LOG, Blocks.ACACIA_PLANKS, Blocks.ACACIA_SLAB, Blocks.ACACIA_DOOR),
			(level, f) -> {
				// A bed of wheat by the west wall, hay, an oven.
				for (int z = 1; z <= 2; z++) {
					f.set(level, -3, -1, z, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
					f.set(level, -3, 0, z, Blocks.WHEAT.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
				}

				for (int x = -2; x <= -1; x++) {
					f.set(level, x, -1, 4, Blocks.FARMLAND.defaultBlockState().setValue(BlockStateProperties.MOISTURE, 7));
					f.set(level, x, 0, 4, Blocks.CARROTS.defaultBlockState().setValue(BlockStateProperties.AGE_7, 7));
				}

				f.set(level, 1, 0, 4, facing(Blocks.FURNACE, Direction.NORTH));
				f.set(level, 2, 0, 4, Blocks.HAY_BLOCK);
				f.set(level, 2, 1, 4, Blocks.HAY_BLOCK);
			}),
		new Workshop("fletcher", VillagerProfession.FLETCHER, PoiTypes.FLETCHER, Blocks.FLETCHING_TABLE, Items.ARROW,
			new Materials(Blocks.BIRCH_PLANKS, Blocks.SPRUCE_PLANKS, Blocks.STRIPPED_BIRCH_LOG, Blocks.SPRUCE_PLANKS, Blocks.BIRCH_SLAB, Blocks.BIRCH_DOOR),
			(level, f) -> {
				f.set(level, -3, 0, 1, Blocks.OAK_LOG);
				f.set(level, -3, 1, 1, Blocks.OAK_LOG);
				f.set(level, 0, 0, 4, Blocks.TARGET);
				f.set(level, 2, 0, 4, Blocks.HAY_BLOCK);
			}),
		new Workshop("leatherworker", VillagerProfession.LEATHERWORKER, PoiTypes.LEATHERWORKER, Blocks.CAULDRON, Items.LEATHER_CHESTPLATE,
			new Materials(Blocks.SPRUCE_PLANKS, Blocks.PACKED_MUD, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.SPRUCE_SLAB, Blocks.SPRUCE_DOOR),
			(level, f) -> {
				// A second cauldron for the dye, hides laid out on carpets.
				f.set(level, -3, 0, 1, Blocks.CAULDRON);
				f.set(level, -1, 0, 4, Blocks.CARPET.pick(DyeColor.BROWN));
				f.set(level, 0, 0, 4, Blocks.CARPET.pick(DyeColor.ORANGE));
				f.set(level, 1, 0, 4, Blocks.CARPET.pick(DyeColor.BROWN));
			}),
		new Workshop("mason", VillagerProfession.MASON, PoiTypes.MASON, Blocks.STONECUTTER, Items.BRICK,
			new Materials(Blocks.POLISHED_ANDESITE, Blocks.STONE_BRICKS, Blocks.SPRUCE_LOG, Blocks.DARK_OAK_PLANKS, Blocks.STONE_BRICK_SLAB, Blocks.SPRUCE_DOOR),
			(level, f) -> {
				// Cobblestone to cut, finished bricks and polished stone on show.
				f.set(level, -3, 0, 1, Blocks.COBBLESTONE);
				f.set(level, -3, 0, 2, Blocks.MOSSY_COBBLESTONE);
				f.set(level, 1, 0, 4, Blocks.BRICKS);
				f.set(level, 2, 0, 4, Blocks.CHISELED_STONE_BRICKS);
				f.set(level, -1, 0, 4, Blocks.STONE_BRICK_WALL);
				f.set(level, -2, 0, 4, Blocks.COBBLESTONE_WALL);
			}),
		new Workshop("shepherd", VillagerProfession.SHEPHERD, PoiTypes.SHEPHERD, Blocks.LOOM, Items.PAINTING,
			new Materials(Blocks.OAK_PLANKS, Blocks.BIRCH_PLANKS, Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS, Blocks.OAK_SLAB, Blocks.OAK_DOOR),
			(level, f) -> {
				// Bales of wool in many colours.
				f.set(level, -3, 0, 1, Blocks.WOOL.pick(DyeColor.WHITE));
				f.set(level, -3, 1, 1, Blocks.WOOL.pick(DyeColor.LIGHT_GRAY));
				f.set(level, -3, 0, 2, Blocks.WOOL.pick(DyeColor.RED));
				f.set(level, -3, 1, 2, Blocks.WOOL.pick(DyeColor.YELLOW));
				f.set(level, 1, 0, 4, Blocks.WOOL.pick(DyeColor.BLUE));
				f.set(level, 0, 0, 4, Blocks.CARPET.pick(DyeColor.LIME));
			})
	);

	/** A smith's forge: lava and water in cauldrons by the west wall, an anvil by the back wall. */
	private static void forge(ServerLevel level, Frame f) {
		f.set(level, -3, 0, 1, Blocks.LAVA_CAULDRON);
		f.set(level, -3, 0, 2, fullCauldron());
		f.set(level, 0, 0, 4, facing(Blocks.ANVIL, Direction.EAST));
	}

	private static BlockState fullCauldron() {
		return Blocks.WATER_CAULDRON.defaultBlockState().setValue(LayeredCauldronBlock.LEVEL, LayeredCauldronBlock.MAX_FILL_LEVEL);
	}

	private static BlockState floorGrindstone() {
		return Blocks.GRINDSTONE.defaultBlockState().setValue(GrindstoneBlock.FACE, AttachFace.FLOOR);
	}

	private static BlockState facing(Block block, Direction direction) {
		BlockState state = block.defaultBlockState();
		if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) && direction.getAxis().isHorizontal()) {
			return state.setValue(BlockStateProperties.HORIZONTAL_FACING, direction);
		}

		return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, direction) : state;
	}

	/** Builds the workshop; the ground under it is there already. */
	public static void build(ServerLevel level, Frame f, Workshop workshop) {
		Materials m = workshop.materials();
		for (int x = -4; x <= 4; x++) {
			for (int z = -1; z <= 5; z++) {
				f.set(level, x, -1, z, m.floor());
			}
		}

		// Walls: log posts at the corners, the sides and back of the wall material, a beam over the open front.
		for (int y = 0; y <= 3; y++) {
			for (int z = -1; z <= 5; z++) {
				boolean post = z == -1 || z == 5;
				f.set(level, -4, y, z, post ? m.pillar() : m.wall());
				f.set(level, 4, y, z, post ? m.pillar() : m.wall());
			}

			for (int x = -3; x <= 3; x++) {
				f.set(level, x, y, 5, m.wall());
			}
		}

		for (int x = -3; x <= 3; x++) {
			f.set(level, x, 3, -1, m.pillar().defaultBlockState().trySetValue(BlockStateProperties.AXIS, Direction.Axis.X));
		}

		// The roof, overhanging a block all round.
		BlockState eaves = m.counter().defaultBlockState().trySetValue(SlabBlock.TYPE, SlabType.BOTTOM);
		for (int x = -5; x <= 5; x++) {
			for (int z = -2; z <= 6; z++) {
				boolean edge = x == -5 || x == 5 || z == -2 || z == 6;
				f.set(level, x, 4, z, edge ? eaves : m.roof().defaultBlockState());
			}
		}

		// Windows in both side walls, the door in the east one.
		f.set(level, -4, 1, 2, Blocks.GLASS_PANE);
		f.set(level, -4, 1, 3, Blocks.GLASS_PANE);
		f.set(level, 4, 1, 1, Blocks.GLASS_PANE);
		BlockState door = m.door().defaultBlockState().setValue(DoorBlock.FACING, Direction.WEST);
		f.set(level, 4, 0, 3, door);
		f.set(level, 4, 1, 3, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

		// The counter: the workstation in the middle, slabs either side.
		for (int x = -3; x <= 3; x++) {
			if (x != 0) {
				f.set(level, x, 0, 0, m.counter().defaultBlockState().trySetValue(SlabBlock.TYPE, SlabType.TOP));
			}
		}

		f.set(level, 0, 0, 0, facing(workshop.workstation(), Direction.NORTH));
		if (workshop.workstation() == Blocks.GRINDSTONE) {
			f.set(level, 0, 0, 0, floorGrindstone().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
		}

		// Inside: the trade's stations, a chest, a bed, a lantern from the roof.
		workshop.stations().accept(level, f);
		f.set(level, 3, 0, 1, facing(Blocks.CHEST, Direction.WEST));
		BlockState bed = Blocks.BED.pick(DyeColor.GREEN).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
		f.set(level, -3, 0, 3, bed.setValue(BedBlock.PART, BedPart.FOOT));
		f.set(level, -3, 0, 4, bed.setValue(BedBlock.PART, BedPart.HEAD));
		f.set(level, 0, 3, 2, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));

		// The shop sign hangs under a lamp in the beam and lights it while the shop is open.
		Block shopSign = FairTradeContent.shopSign();
		f.set(level, SIGN.getX(), SIGN.getY() + 1, SIGN.getZ(), Blocks.REDSTONE_LAMP);
		if (shopSign != null) {
			f.set(level, SIGN.getX(), SIGN.getY(), SIGN.getZ(), shopSign.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
		}

		f.set(level, INFO.getX(), INFO.getY(), INFO.getZ(), Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 8));
	}
}
