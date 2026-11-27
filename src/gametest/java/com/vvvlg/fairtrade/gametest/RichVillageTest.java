package com.vvvlg.fairtrade.gametest;

import static com.vvvlg.fairtrade.gametest.Arena.require;

import com.mojang.datafixers.util.Pair;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.content.ShowcaseBlock;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.shop.rule.VillageHouseCondition;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;

/**
 * The rich villages generate in real worlds: each biome's found on a few seeds, with the friend's houses among the
 * vanilla ones, every one of them hooked onto a street (no jigsaw block left), and their shops held under the tier each
 * house was built as. A screenshot of one house of each biome from above.
 */
public class RichVillageTest implements FabricClientGameTest {
	private static final List<String> BIOMES = List.of("plains", "desert", "savanna", "snowy", "taiga");
	private static final List<String> SEEDS = List.of("fairtrade", "villager union");
	/** Chunks round the start searched for a rich village. */
	private static final int SEARCH_CHUNKS = 160;
	private static final int VILLAGE_RADIUS = 112;
	private static final int CHUNK_RADIUS = SectionPos.blockToSectionCoord(VILLAGE_RADIUS) + 1;
	/** Showcases found in the shop houses (tier 2) of all the villages. */
	private static final AtomicInteger SHOWCASES = new AtomicInteger();
	/** Chests, barrels and furnaces found in the friend's houses of all the villages. */
	private static final AtomicInteger CONTAINERS = new AtomicInteger();
	/**
	 * Houses where the villager's connector (a jigsaw block) stands in the place of the workstation and turns into it:
	 * a jigsaw's final state is a block with no data, so that one barrel or smoker comes out empty. tools/HouseLoot
	 * names them in its report.
	 */
	private static final Map<String, Block> CONNECTOR_STATIONS = Map.of(
		"desert_fisherman_tier2", Blocks.BARREL,
		"plains_butcher_tier2", Blocks.SMOKER,
		"snowy_fisherman_tier1", Blocks.BARREL);

	/** One of the friend's houses as it stands in the world. */
	private record House(String template, BoundingBox box) {
	}

	private static ResourceKey<Structure> rich(String biome) {
		return ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(FairTrade.MOD_ID, "village_" + biome + "_rich"));
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> problems = new ArrayList<>();
		Map<String, Integer> housesByBiome = new LinkedHashMap<>();
		for (String seed : SEEDS) {
			try (TestSingleplayerContext singleplayer = context.worldBuilder()
				.setUseConsistentSettings(false)
				.adjustSettings(state -> state.setSeed(seed))
				.create()) {
				TestServerContext server = singleplayer.getServer();
				server.runCommand("gamerule advance_time false");
				server.runCommand("gamerule spawn_mobs false");
				server.runCommand("gamemode spectator @a");

				for (String biome : BIOMES) {
					ResourceKey<Structure> key = rich(biome);
					BlockPos village = server.computeOnServer(s -> {
						ServerLevel level = s.overworld();
						Holder<Structure> rich = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getOrThrow(key);
						Pair<BlockPos, Holder<Structure>> found = level.getChunkSource().getGenerator()
							.findNearestMapStructure(level, HolderSet.direct(rich), BlockPos.ZERO, SEARCH_CHUNKS, false);
						return found != null ? found.getFirst() : null;
					});
					if (village == null) {
						System.out.println("[rich village] seed '" + seed + "': no " + biome + " rich village within " + SEARCH_CHUNKS + " chunks");
						continue;
					}

					int x = village.getX();
					int z = village.getZ();
					server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", x - VILLAGE_RADIUS, z - VILLAGE_RADIUS, x + VILLAGE_RADIUS, z + VILLAGE_RADIUS));
					server.waitFor(s -> allLoaded(s.overworld(), village), 20 * 60 * 5);
					context.waitTicks(20);

					List<House> houses = server.computeOnServer(s -> friendHouses(s.overworld(), key, village));
					System.out.println("[rich village] seed '" + seed + "', " + biome + " at " + x + " " + z + ": " + houses.size() + " of the friend's houses");
					server.runOnServer(s -> {
						for (House house : houses) {
							problems.addAll(check(s.overworld(), house));
						}
					});

					if (!housesByBiome.containsKey(biome) && !houses.isEmpty()) {
						BoundingBox box = houses.getFirst().box();
						server.runCommand(String.format(Locale.ROOT, "tp @a %d %d %d 0 40", box.getCenter().getX(), box.maxY() + 12, box.minZ() - 14));
						singleplayer.getConnection().waitForChunksRender();
						context.waitTicks(20);
						context.takeScreenshot("fairtrade_rich_village_" + biome);
					}

					housesByBiome.merge(biome, houses.size(), Integer::sum);
					server.runCommand("forceload remove all");
					context.waitTicks(10);
				}
			}
		}

		for (String biome : BIOMES) {
			if (housesByBiome.getOrDefault(biome, 0) == 0) {
				problems.add(biome + ": " + (housesByBiome.containsKey(biome) ? "rich villages without the friend's houses" : "no rich village on any seed"));
			}
		}

		System.out.println("[rich village] " + SHOWCASES.get() + " showcases in the shop houses");
		if (SHOWCASES.get() == 0) {
			problems.add("no showcase in any shop house");
		}

		System.out.println("[rich village] " + CONTAINERS.get() + " chests, barrels and furnaces in the friend's houses");
		if (CONTAINERS.get() == 0) {
			problems.add("no chest, barrel or furnace in any of the friend's houses");
		}

		require(problems.isEmpty(), "rich villages: " + String.join("; ", problems));
	}

	/** The pieces of the rich village built from the friend's templates (the mod's namespace). */
	private static List<House> friendHouses(ServerLevel level, ResourceKey<Structure> key, BlockPos village) {
		Structure rich = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValueOrThrow(key);
		StructureStart start = level.getChunk(village).getStartForStructure(rich);
		require(start != null && start.isValid(), "no rich village start in the chunk at " + village.toShortString());
		List<House> houses = new ArrayList<>();
		for (StructurePiece piece : start.getPieces()) {
			if (piece instanceof PoolElementStructurePiece pooled && pooled.getElement() instanceof SinglePoolElement single) {
				Identifier template = single.getTemplateLocation();
				if (template.getNamespace().equals(FairTrade.MOD_ID)) {
					houses.add(new House(template.toString(), piece.getBoundingBox()));
				}
			}
		}

		return houses;
	}

	/** What is wrong with one house: a jigsaw left over, or a shop above what the house was built as. */
	private static List<String> check(ServerLevel level, House house) {
		List<String> problems = new ArrayList<>();
		BoundingBox box = house.box();
		String name = house.template().substring(house.template().lastIndexOf('/') + 1);
		String trade = name.replaceAll("^[a-z]+_|_tier[12]$", "");
		boolean stationSeen = false;
		for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState state = level.getBlockState(pos);
			if (state.is(Blocks.JIGSAW)) {
				problems.add(house.template() + ": a jigsaw block left at " + pos.toShortString());
			}

			// A shop sign the world put up starts its round of updates on a random tick (it was never placed).
			if (state.getBlock() == FairTradeContent.shopSign() && !level.getBlockTicks().hasScheduledTick(pos, state.getBlock())) {
				state.randomTick(level, pos.immutable(), level.getRandom());
				if (!level.getBlockTicks().hasScheduledTick(pos, state.getBlock())) {
					problems.add(house.template() + ": a shop sign that never updates at " + pos.toShortString());
				}
			}

			// Nobody has opened anything yet: a chest or barrel still names the loot it will fill itself with, and a
			// furnace (which takes no loot table) has its fuel in it already.
			boolean lootless = false;
			if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) {
				CONTAINERS.incrementAndGet();
				lootless = !(level.getBlockEntity(pos) instanceof RandomizableContainer container) || container.getLootTable() == null;
			} else if (state.is(Blocks.FURNACE) || state.is(Blocks.SMOKER) || state.is(Blocks.BLAST_FURNACE)) {
				CONTAINERS.incrementAndGet();
				lootless = !(level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity furnace) || furnace.isEmpty();
			}

			if (lootless && state.is(CONNECTOR_STATIONS.getOrDefault(name, Blocks.AIR)) && !stationSeen) {
				// The one workstation of this house the villager's connector block turned into: see CONNECTOR_STATIONS.
				stationSeen = true;
			} else if (lootless) {
				problems.add(house.template() + ": a " + state.getBlock().getName().getString() + " with no loot at " + pos.toShortString());
			}

			// A shop house has its showcase by the door, in its own trade's look.
			if (state.getBlock() == FairTradeContent.showcase()) {
				SHOWCASES.incrementAndGet();
				if (!state.getValue(ShowcaseBlock.TRADE).getSerializedName().equals(trade)) {
					problems.add(house.template() + ": a showcase looking like " + state.getValue(ShowcaseBlock.TRADE).getSerializedName());
				}

				if (house.template().endsWith("_tier1")) {
					problems.add(house.template() + ": a stall house with a showcase");
				}
			}
		}

		int builtAs = house.template().endsWith("_tier1") ? 1 : 2;
		int radius = Math.max(box.getXSpan(), box.getZSpan());
		List<PoiRecord> stations = level.getPoiManager()
			.getInSquare(type -> true, box.getCenter(), radius, PoiManager.Occupancy.ANY)
			.filter(record -> box.isInside(record.getPos()))
			.toList();
		for (PoiRecord station : stations) {
			Workstations.professionFor(station.getPoiType()).ifPresent(profession -> {
				int ceiling = VillageHouseCondition.ceiling(level, station.getPos());
				ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, station.getPos(), profession, false);
				System.out.println("[rich village]   " + house.template() + " " + profession.getRegisteredName() + " at " + station.getPos().toShortString()
					+ ": tier " + shop.score().tier() + ", built as " + ceiling + ", points " + shop.score().points()
					+ shop.required().stream().filter(report -> !report.passed()).map(report -> ", lacks " + report.condition().describe().getString()).reduce("", String::concat));
				if (ceiling != builtAs) {
					problems.add(house.template() + ": built as " + ceiling + ", not " + builtAs);
				}

				if (shop.score().tier() > builtAs) {
					problems.add(house.template() + ": tier " + shop.score().tier() + " above the " + builtAs + " it is built as");
				}
			});
		}

		return problems;
	}

	private static boolean allLoaded(ServerLevel level, BlockPos center) {
		int cx = SectionPos.blockToSectionCoord(center.getX());
		int cz = SectionPos.blockToSectionCoord(center.getZ());
		for (int dx = -CHUNK_RADIUS + 1; dx < CHUNK_RADIUS; dx++) {
			for (int dz = -CHUNK_RADIUS + 1; dz < CHUNK_RADIUS; dz++) {
				if (!level.getChunkSource().hasChunk(cx + dx, cz + dz)) {
					return false;
				}
			}
		}

		return true;
	}
}
