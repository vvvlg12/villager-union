package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.Blueprint;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.blueprint.BlueprintMaterials;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;
import com.vvvlg.fairtrade.command.Workshops;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.trader.TraderInspector;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/**
 * The demo's workshops, each built on its own next to a bell: a store (tier 3) whose villager finds every station of
 * its round for every good its profession sells (a diamond sword's as well as an iron one's), and the same as the
 * blueprint the mod ships for it. A workshop changed in the code fails here until its blueprint is saved again: the
 * test leaves the new one in config/fairtrade/blueprints, to be copied to data/fairtrade/fairtrade/blueprints from a
 * 26.2 run (26.2 can't read what 26.3 saves).
 */
public class WorkshopsTest implements FabricClientGameTest {
	private static final BlockPos FIRST = new BlockPos(0, 200, 600);
	private static final int SPACING = 24;

	/** What each profession sells in vanilla, the goods its rounds are told apart by. */
	private static final Map<String, List<Item>> GOODS = Map.ofEntries(
		Map.entry("weaponsmith", List.of(Items.IRON_AXE, Items.IRON_SWORD, Items.DIAMOND_AXE, Items.DIAMOND_SWORD, Items.BELL)),
		Map.entry("armorer", List.of(Items.IRON_CHESTPLATE, Items.CHAINMAIL_HELMET, Items.SHIELD, Items.DIAMOND_LEGGINGS, Items.BELL)),
		Map.entry("toolsmith", List.of(Items.STONE_AXE, Items.IRON_PICKAXE, Items.DIAMOND_HOE, Items.BELL)),
		Map.entry("librarian", List.of(Items.ENCHANTED_BOOK, Items.BOOKSHELF, Items.LANTERN, Items.GLASS, Items.CLOCK, Items.COMPASS, Items.CANDLE)),
		Map.entry("cartographer", List.of(Items.MAP, Items.FILLED_MAP, Items.ITEM_FRAME, Items.BANNER.pick(DyeColor.WHITE), Items.GLOBE_BANNER_PATTERN)),
		Map.entry("cleric", List.of(Items.REDSTONE, Items.LAPIS_LAZULI, Items.GLOWSTONE, Items.ENDER_PEARL, Items.EXPERIENCE_BOTTLE)),
		Map.entry("fisherman", List.of(Items.COOKED_COD, Items.COOKED_SALMON, Items.COD_BUCKET, Items.CAMPFIRE, Items.FISHING_ROD)),
		Map.entry("butcher", List.of(Items.RABBIT_STEW, Items.COOKED_PORKCHOP, Items.COOKED_CHICKEN)),
		Map.entry("farmer", List.of(Items.BREAD, Items.PUMPKIN_PIE, Items.APPLE, Items.COOKIE, Items.CAKE, Items.SUSPICIOUS_STEW, Items.GOLDEN_CARROT,
			Items.GLISTERING_MELON_SLICE)),
		Map.entry("fletcher", List.of(Items.ARROW, Items.FLINT, Items.BOW, Items.CROSSBOW, Items.TIPPED_ARROW)),
		Map.entry("leatherworker", List.of(Items.LEATHER_CHESTPLATE, Items.LEATHER_HORSE_ARMOR, Items.SADDLE)),
		Map.entry("mason", List.of(Items.BRICK, Items.CHISELED_STONE_BRICKS, Items.DRIPSTONE_BLOCK, Items.POLISHED_ANDESITE, Items.QUARTZ_PILLAR)),
		Map.entry("shepherd", List.of(Items.SHEARS, Items.PAINTING, Items.CARPET.pick(DyeColor.WHITE), Items.BED.pick(DyeColor.WHITE)))
	);

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			TestServerContext server = singleplayer.getServer();
			TradingScenariosTest.prepareWorld(server);
			server.runCommand("gamemode creative @a");
			List<String> problems = new ArrayList<>();
			List<String> stale = new ArrayList<>();
			for (int i = 0; i < Workshops.ALL.size(); i++) {
				Workshops.Workshop workshop = Workshops.ALL.get(i);
				BlockPos origin = FIRST.offset(i * SPACING, 0, 0);
				server.runCommand("tp @a " + (origin.getX() + 0.5) + " 205 " + (origin.getZ() - 10.5) + " 0 20");
				context.waitTicks(5);
				server.runOnServer(s -> {
					ServerLevel level = s.overworld();
					Workshops.build(level, new Workshops.Frame(origin, Rotation.NONE), workshop);
					level.setBlockAndUpdate(origin.offset(0, 0, -6), Blocks.BELL.defaultBlockState());
				});
				context.waitTicks(5);
				server.runOnServer(s -> problems.addAll(this.check(s.overworld(), workshop, origin)));
				server.runOnServer(s -> {
					String outdated = this.compare(s.overworld(), workshop, origin);
					if (outdated != null) {
						stale.add(outdated);
					}
				});
				if (i == 0 || workshop.id().equals("librarian")) {
					context.takeScreenshot("fairtrade_workshop_" + workshop.id());
				}
			}

			require(problems.isEmpty(), "workshops falling short: " + String.join("; ", problems));
			server.runOnServer(s -> this.variations(s.overworld()));
			require(stale.isEmpty(), "the shipped blueprints are not the workshops of the code (copy config/fairtrade/blueprints/*_workshop.nbt "
				+ "from a 26.2 run to data/fairtrade/fairtrade/blueprints): " + String.join("; ", stale));
		}
	}

	/** Tier 3, and every step of every round found: what is wrong with the workshop, if anything. */
	private List<String> check(ServerLevel level, Workshops.Workshop workshop, BlockPos origin) {
		List<String> problems = new ArrayList<>();
		BlockPos counter = origin.offset(Workshops.COUNTER);
		Villager villager = Arena.spawnVillager(level, counter.getX() + 0.5, counter.getY(), counter.getZ() + 0.5, workshop.profession(), origin,
			workshop.poi(), true);
		villager.getBrain().setMemory(MemoryModuleType.MEETING_POINT, GlobalPos.of(level.dimension(), origin.offset(0, 0, -6)));
		// Its AI is off, so it doesn't settle on the floor by itself; the pathfinder only plans from the ground.
		villager.setOnGround(true);
		ShopEvaluation shop = TraderInspector.inspect(villager, level, ConfigManager.get(), true).shop();
		int tier = shop != null ? shop.tier() : 0;
		if (tier != 3) {
			problems.add(workshop.id() + " is tier " + tier + ", missing " + missing(shop));
		}

		for (Item item : GOODS.get(workshop.id())) {
			List<String> missing = WorkRoutine.missing(level, villager, item);
			if (!missing.isEmpty()) {
				problems.add(workshop.id() + " making " + item + " finds no " + missing);
			}
		}

		// Gone without dying: its workstation is freed by hand for the next one.
		level.getPoiManager().release(origin);
		villager.discard();
		return problems;
	}

	/**
	 * Stations as players build them: the butcher's chains hanging from the ceiling only, the weaponsmith's lava a
	 * pool sunk in the floor and its anvil out in the yard 8 blocks away. Each still found; with the anvil gone, the
	 * anvil is what the round misses.
	 */
	private void variations(ServerLevel level) {
		BlockPos butcher = this.origin("butcher");
		level.setBlockAndUpdate(butcher.offset(0, 1, 4), Blocks.AIR.defaultBlockState());
		require(this.missingFor(level, butcher, Items.COOKED_PORKCHOP).isEmpty(),
			"the butcher finds no place under chains hanging from the ceiling: " + this.missingFor(level, butcher, Items.COOKED_PORKCHOP));

		BlockPos smith = this.origin("weaponsmith");
		level.setBlockAndUpdate(smith.offset(-3, 0, 1), Blocks.AIR.defaultBlockState());
		level.setBlockAndUpdate(smith.offset(-3, -1, 1), Blocks.LAVA.defaultBlockState());
		level.setBlockAndUpdate(smith.offset(0, 0, 4), Blocks.AIR.defaultBlockState());
		for (int x = -1; x <= 1; x++) {
			for (int z = -9; z <= -7; z++) {
				level.setBlockAndUpdate(smith.offset(x, -1, z), Blocks.COBBLESTONE.defaultBlockState());
			}
		}

		// The yard: open ground in front of the workshop, a way there round its counter through the door.
		for (int x = -1; x <= 6; x++) {
			for (int z = -9; z <= 3; z++) {
				if (x >= 5 || z <= -2) {
					level.setBlockAndUpdate(smith.offset(x, -1, z), Blocks.COBBLESTONE.defaultBlockState());
				}
			}
		}

		require(this.missingFor(level, smith, Items.IRON_SWORD).equals(List.of("anvil", "anvil")), "with the anvil gone the weaponsmith misses "
			+ this.missingFor(level, smith, Items.IRON_SWORD));
		level.setBlockAndUpdate(smith.offset(0, 0, -8), Blocks.ANVIL.defaultBlockState());
		require(this.missingFor(level, smith, Items.IRON_SWORD).isEmpty(),
			"the weaponsmith with a lava pool and an anvil in the yard misses " + this.missingFor(level, smith, Items.IRON_SWORD));
	}

	private BlockPos origin(String id) {
		for (int i = 0; i < Workshops.ALL.size(); i++) {
			if (Workshops.ALL.get(i).id().equals(id)) {
				return FIRST.offset(i * SPACING, 0, 0);
			}
		}

		throw new AssertionError("no workshop " + id);
	}

	private List<String> missingFor(ServerLevel level, BlockPos origin, Item item) {
		Workshops.Workshop workshop = Workshops.ALL.stream().filter(w -> origin.equals(this.origin(w.id()))).findFirst().orElseThrow();
		BlockPos counter = origin.offset(Workshops.COUNTER);
		Villager villager = Arena.spawnVillager(level, counter.getX() + 0.5, counter.getY(), counter.getZ() + 0.5, workshop.profession(), origin,
			workshop.poi(), true);
		villager.setOnGround(true);
		List<String> missing = WorkRoutine.missing(level, villager, item);
		// Gone without dying: its workstation is freed by hand for the next one.
		level.getPoiManager().release(origin);
		villager.discard();
		return missing;
	}

	/**
	 * Saves the workshop as a blueprint and compares it with the one the mod ships; null if they are the same (the
	 * saved one is then removed again).
	 */
	private String compare(ServerLevel level, Workshops.Workshop workshop, BlockPos origin) {
		String name = workshop.id() + "_workshop";
		Blueprint saved;
		try {
			saved = BlueprintManager.INSTANCE.save(level, origin.offset(Workshops.MIN), origin.offset(Workshops.MAX), name, "Village Guilds");
		} catch (IOException e) {
			throw new AssertionError("could not save " + name, e);
		}

		// Every block of it is in the materials list: a filled cauldron too, which has no item of its own.
		BlueprintShape shape = saved.shape();
		for (int y = 0; y < shape.height(); y++) {
			for (int z = 0; z < shape.depth(); z++) {
				for (int x = 0; x < shape.width(); x++) {
					BlockState state = shape.get(x, y, z);
					boolean secondHalf = state != null && (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
						&& state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
						|| state.hasProperty(BlockStateProperties.BED_PART) && state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD);
					require(state == null || state.isAir() || secondHalf || !BlueprintMaterials.items(state).isEmpty(),
						name + ": " + state + " is in no materials list");
				}
			}
		}

		if (workshop.id().endsWith("smith") || workshop.id().equals("armorer")) {
			Map<Item, Integer> materials = BlueprintMaterials.of(shape).stream()
				.collect(Collectors.toMap(BlueprintMaterials.Material::item, BlueprintMaterials.Material::count, Integer::sum));
			require(materials.getOrDefault(Items.CAULDRON, 0) == 2 && materials.containsKey(Items.LAVA_BUCKET) && materials.containsKey(Items.WATER_BUCKET),
				name + ": the forge's cauldrons and buckets are not in its materials: " + materials);
		}

		Optional<Blueprint> shipped = BlueprintManager.INSTANCE.find(FairTrade.id(name));
		String difference = shipped.isEmpty() ? "not shipped" : difference(saved.shape(), shipped.get().shape());
		if (difference != null) {
			return name + ": " + difference;
		}

		try {
			Path folder = BlueprintManager.ownFolder();
			Files.deleteIfExists(folder.resolve(name + ".nbt"));
			Files.deleteIfExists(folder.resolve(name + ".json"));
		} catch (IOException e) {
			throw new AssertionError("could not remove " + name, e);
		}

		BlueprintManager.INSTANCE.reloadOwn();
		return null;
	}

	private static String difference(BlueprintShape built, BlueprintShape shipped) {
		if (!built.size().equals(shipped.size())) {
			return "size " + built.size() + " against " + shipped.size();
		}

		for (int y = 0; y < built.height(); y++) {
			for (int z = 0; z < built.depth(); z++) {
				for (int x = 0; x < built.width(); x++) {
					BlockState a = built.get(x, y, z);
					BlockState b = shipped.get(x, y, z);
					boolean bothEmpty = (a == null || a.isAir()) && (b == null || b.isAir());
					if (!bothEmpty && a != b) {
						return "at " + x + "," + y + "," + z + " the code builds " + a + ", the blueprint has " + b;
					}
				}
			}
		}

		return null;
	}

	private static String missing(ShopEvaluation shop) {
		if (shop == null) {
			return "a shop";
		}

		List<ShopEvaluation.Report> reports = new ArrayList<>(shop.required());
		reports.addAll(shop.scored());
		return reports.stream().filter(report -> !report.passed())
			.map(report -> report.condition().describe().getString() + (report.requiredFor() > 0 ? " (must)" : ""))
			.collect(Collectors.joining(", "));
	}
}
