package com.vvvlg.fairtrade.command;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.market.Markets;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * /fairtrade demo: a street of workshops around the player, to show the mod to friends. A store (tier 3) for each of
 * the 13 professions with every station of its trade ({@link Workshops}); their villagers are always at work, going
 * round their stations. In the middle of the street the bell, and south of it a little plaza: the market board, a
 * chest with every item of the mod, a villager locked in a 1x1 cell and one sitting in a boat. Every workshop and
 * station has a sign saying what it shows.
 */
public final class DemoBuilder {
	/** Half the size of the cleared area: 81 blocks along the street, 27 across, 12 of height. */
	public static final int HALF_X = 40;
	public static final int HALF_Z = 13;
	private static final int HEIGHT = 11;
	/** Marks the villagers and the boat the demo spawned, so building it again replaces them instead of adding more. */
	public static final String ENTITY_TAG = "fairtrade_demo";

	/** The workshops' workstations are this far north and south of the street's middle line. */
	private static final int ROW = 5;
	private static final int SPACING = 11;
	/** The north row, west to east, facing south across the street. */
	private static final List<String> NORTH_ROW = List.of("weaponsmith", "armorer", "toolsmith", "mason", "butcher", "leatherworker", "shepherd");
	/** The south row, facing north; its middle slot is the plaza. */
	private static final List<String> SOUTH_ROW = List.of("fletcher", "farmer", "librarian", "", "cartographer", "cleric", "fisherman");

	public static final BlockPos BOARD = new BlockPos(0, 0, 5);
	public static final BlockPos KIT = new BlockPos(-3, 0, 5);
	public static final BlockPos CELL = new BlockPos(3, 0, 8);
	public static final BlockPos BOAT = new BlockPos(-2, 0, 9);
	/** The library's workstation, and its shop sign hanging under a redstone lamp. */
	public static final BlockPos LIBRARY = new BlockPos(-11, 0, ROW);
	public static final BlockPos LIBRARY_SIGN = LIBRARY.offset(Workshops.SIGN);

	private DemoBuilder() {
	}

	/** Where a workshop stands in the demo, relative to the bell. */
	public record Placed(Workshops.Workshop workshop, Workshops.Frame frame) {
	}

	/** The villagers that were spawned: the workshops' first, in the order of {@link #workshops}, then the cell's and the boat's. */
	public record Result(List<Villager> villagers) {
	}

	/** Every workshop of the demo built at {@code origin}. */
	public static List<Placed> workshops(BlockPos origin) {
		List<Placed> placed = new ArrayList<>();
		for (int i = 0; i < NORTH_ROW.size(); i++) {
			placed.add(new Placed(workshop(NORTH_ROW.get(i)), new Workshops.Frame(origin.offset(slot(i), 0, -ROW), Rotation.CLOCKWISE_180)));
		}

		for (int i = 0; i < SOUTH_ROW.size(); i++) {
			if (!SOUTH_ROW.get(i).isEmpty()) {
				placed.add(new Placed(workshop(SOUTH_ROW.get(i)), new Workshops.Frame(origin.offset(slot(i), 0, ROW), Rotation.NONE)));
			}
		}

		return placed;
	}

	private static int slot(int i) {
		return (i - 3) * SPACING;
	}

	private static Workshops.Workshop workshop(String id) {
		return Workshops.ALL.stream().filter(workshop -> workshop.id().equals(id)).findFirst().orElseThrow();
	}

	/**
	 * What the demo would destroy: blocks that aren't air or plants in the space it clears, block entities (chests,
	 * furnaces, ...) down to its foundation, and hanging items or armor stands. Natural ground under the demo is fine.
	 */
	public static int obstructions(ServerLevel level, BlockPos origin) {
		int count = 0;
		for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-HALF_X, -2, -HALF_Z), origin.offset(HALF_X, HEIGHT, HALF_Z))) {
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

	/** The space the demo takes. */
	public static AABB area(BlockPos origin) {
		return AABB.encapsulatingFullBlocks(origin.offset(-HALF_X, -2, -HALF_Z), origin.offset(HALF_X, HEIGHT, HALF_Z));
	}

	/** Builds the demo with {@code origin} at the bell in the middle of the street. */
	public static Result build(ServerLevel level, BlockPos origin) {
		clear(level, origin);
		place(level, origin, BlockPos.ZERO, Blocks.BELL.defaultBlockState());
		place(level, origin, BOARD, board(Direction.NORTH));
		kitChest(level, origin);

		List<Villager> villagers = new ArrayList<>();
		for (Placed placed : workshops(origin)) {
			Workshops.build(level, placed.frame(), placed.workshop());
			roundSign(level, placed.frame(), placed.workshop().id());
			Villager villager = villager(level, placed.frame().pos(Workshops.COUNTER), placed.workshop().profession(), placed.frame().origin(),
				placed.workshop().poi());
			// Something to make while you watch (Crafting.showOff), even for one that only rolled what it buys.
			if (villager.getOffers().stream().allMatch(Markets::isPurchase)) {
				villager.getOffers().add(new MerchantOffer(new ItemCost(Items.EMERALD, 3), new ItemStack(placed.workshop().goods()), 4, 5, 0.05F));
			}

			villagers.add(villager);
		}

		villagers.stream().filter(v -> v.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)).findFirst()
			.ifPresent(librarian -> librarian.getOffers().add(mendingOffer(level)));

		// A cleric locked in a glass cell next to its brewing stand: it can't get out, so it charges double.
		place(level, origin, CELL, Blocks.BREWING_STAND.defaultBlockState());
		for (int y = 0; y <= 1; y++) {
			place(level, origin, CELL.offset(-1, y, 1), Blocks.GLASS.defaultBlockState());
			place(level, origin, CELL.offset(1, y, 1), Blocks.GLASS.defaultBlockState());
			place(level, origin, CELL.offset(0, y, 2), Blocks.GLASS.defaultBlockState());
		}

		place(level, origin, CELL.offset(0, 1, 0), Blocks.GLASS.defaultBlockState());
		place(level, origin, CELL.offset(0, 2, 1), Blocks.GLASS.defaultBlockState());
		villagers.add(villager(level, origin.offset(CELL.offset(0, 0, 1)), VillagerProfession.CLERIC, origin.offset(CELL), PoiTypes.CLERIC));

		// A fletcher sitting in a boat, its fletching table next to it: it won't trade from there.
		place(level, origin, BOAT.offset(0, 0, 2), Blocks.FLETCHING_TABLE.defaultBlockState());
		Villager fletcher = villager(level, origin.offset(BOAT), VillagerProfession.FLETCHER, origin.offset(BOAT.offset(0, 0, 2)), PoiTypes.FLETCHER);
		Boat boat = EntityTypes.OAK_BOAT.create(level, EntitySpawnReason.COMMAND);
		if (boat != null) {
			boat.snapTo(fletcher.getX(), fletcher.getY(), fletcher.getZ());
			boat.addTag(ENTITY_TAG);
			level.addFreshEntity(boat);
			fletcher.startRiding(boat, true, true);
		}

		villagers.add(fletcher);

		infoSign(level, origin.offset(KIT.offset(0, 0, -1)), 8, "kit");
		infoSign(level, origin.offset(BOARD.offset(1, 0, -1)), 8, "board");
		infoSign(level, origin.offset(CELL.offset(0, 0, -2)), 8, "cell");
		infoSign(level, origin.offset(BOAT.offset(0, 0, -2)), 8, "boat");
		return new Result(villagers);
	}

	/** Grass everywhere, a stone brick street, and nothing above. */
	private static void clear(ServerLevel level, BlockPos origin) {
		for (int x = -HALF_X; x <= HALF_X; x++) {
			for (int z = -HALF_Z; z <= HALF_Z; z++) {
				boolean street = Math.abs(z) <= ROW - 1 || Math.abs(x) <= 4 && z > 0;
				BlockState floor = street ? Blocks.STONE_BRICKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
				level.setBlock(origin.offset(x, -2, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(origin.offset(x, -1, z), floor, Block.UPDATE_CLIENTS);
				for (int y = 0; y <= HEIGHT; y++) {
					level.setBlock(origin.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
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
		kit.add(new ItemStack(Items.EMERALD, 64));
		kit.add(new ItemStack(Items.LECTERN, 2));
		kit.add(new ItemStack(Items.BOOKSHELF, 12));
		kit.add(new ItemStack(Items.LANTERN, 4));
		kit.add(new ItemStack(Items.BELL));
		for (int slot = 0; slot < kit.size(); slot++) {
			chest.setItem(slot, kit.get(slot));
		}
	}

	/** A workshop's sign in the street: the profession and its round, three lines from the lang file (fairtrade.demo.round.&lt;profession&gt;.1-3). */
	private static void roundSign(ServerLevel level, Workshops.Frame frame, String profession) {
		BlockPos pos = frame.pos(Workshops.INFO);
		level.setBlockAndUpdate(pos, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, 8).rotate(frame.rotation()));
		if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
			List<Component> lines = new ArrayList<>();
			lines.add(Component.translatable("entity.minecraft.villager." + profession));
			for (int line = 1; line <= 3; line++) {
				lines.add(ServerText.tr("fairtrade.demo.round." + profession + "." + line));
			}

			VersionBridge.setFrontText(sign, lines, DyeColor.BLACK, true);
			sign.setWaxed(true);
		}
	}

	/** A standing sign with four lines from the lang file (fairtrade.demo.&lt;name&gt;.1-4). */
	private static void infoSign(ServerLevel level, BlockPos pos, int rotation, String name) {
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
