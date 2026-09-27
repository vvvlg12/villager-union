package com.vvvlg.fairtrade.gametest;

import com.vvvlg.fairtrade.command.VillageSurvey;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.trader.Workstations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Not a pass/fail test: generates real villages and measures how far their job sites are from the bell and
 * which tier they would get, so the defaults can be balanced on real data. Results go to the log and to
 * fairtrade-village-survey.txt in the run directory.
 */
public class VillageSurveyTest implements FabricClientGameTest {
	private static final int SURVEY_RADIUS = 112;
	private static final int CHUNK_RADIUS = SectionPos.blockToSectionCoord(SURVEY_RADIUS) + 1;
	private static final int GRID_STEP = 3000;
	private static final int GRID_HALF = 2;
	/**
	 * Villages in which a whole waking day is lived through, to see whether ordinary villagers go out: none unless
	 * asked for with -Pfairtrade.leisureVillages=N, it takes about ten minutes a village.
	 */
	private static final int LEISURE_VILLAGES = Integer.getInteger("fairtrade.leisureVillages", 0);
	/** 6:00 to 17:55: the whole waking day of vanilla's timeline, meeting at the bell included. */
	private static final int WAKING_DAY_TICKS = 11950;

	@Override
	public void runTest(ClientGameTestContext context) {
		List<String> report = new ArrayList<>();
		List<VillageSurvey.Site> allSites = new ArrayList<>();
		// profession -> condition -> [passed, total]
		Map<String, Map<String, int[]>> passRates = new TreeMap<>();

		try (TestSingleplayerContext singleplayer = context.worldBuilder()
			.setUseConsistentSettings(false)
			.adjustSettings(state -> state.setSeed("fairtrade"))
			.create()) {
			TestServerContext server = singleplayer.getServer();
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamerule spawn_mobs false");

			List<BlockPos> villages = new ArrayList<>();
			for (int gx = -GRID_HALF; gx <= GRID_HALF; gx++) {
				for (int gz = -GRID_HALF; gz <= GRID_HALF; gz++) {
					BlockPos origin = new BlockPos(gx * GRID_STEP, 64, gz * GRID_STEP);
					BlockPos found = server.computeOnServer(s -> s.overworld().findNearestMapStructure(StructureTags.VILLAGE, origin, 48, false));
					if (found != null && villages.stream().noneMatch(v -> v.distSqr(found) < 512 * 512)) {
						villages.add(found);
					}
				}
			}

			int livedDays = 0;
			for (BlockPos village : villages) {
				int x = village.getX();
				int z = village.getZ();
				server.runCommand(String.format(Locale.ROOT, "forceload add %d %d %d %d", x - SURVEY_RADIUS, z - SURVEY_RADIUS, x + SURVEY_RADIUS, z + SURVEY_RADIUS));
				server.waitFor(s -> allLoaded(s.overworld(), village), 20 * 60 * 5);
				context.waitTicks(20);

				List<VillageSurvey.Site> sites = server.computeOnServer(s -> {
					ServerLevel level = s.overworld();
					List<VillageSurvey.Site> found = VillageSurvey.survey(level, village, SURVEY_RADIUS, true);
					for (VillageSurvey.Site site : found) {
						collectPassRates(level, site, passRates);
					}

					return found;
				});
				BlockPos probe = sites.isEmpty() ? village : sites.getFirst().pos();
				String kind = server.computeOnServer(s -> villageKind(s.overworld(), probe));
				report.add("== Village at " + x + " " + z + " (" + kind + ")");
				if (sites.isEmpty()) {
					report.add("no job sites found");
				} else {
					report.addAll(VillageSurvey.summarize(sites, SURVEY_RADIUS));
					for (VillageSurvey.Site site : sites) {
						report.add(String.format(Locale.ROOT, "  %s %s bell=%.1f tier=%d points=%d",
							site.profession(), site.pos().toShortString(), site.bellDistance(), site.potentialTier(), site.points()));
					}
				}

				if (livedDays < LEISURE_VILLAGES && !sites.isEmpty()) {
					report.addAll(leisureDay(server, village));
					livedDays++;
				}

				allSites.addAll(sites);
				server.runCommand("forceload remove all");
				context.waitTicks(10);
			}
		}

		report.add("== All villages");
		report.addAll(allSites.isEmpty() ? List.of("no job sites found") : VillageSurvey.summarize(allSites, SURVEY_RADIUS));
		report.add("== Tiers by profession");
		Map<String, int[]> tiersByProfession = new TreeMap<>();
		for (VillageSurvey.Site site : allSites) {
			tiersByProfession.computeIfAbsent(site.profession(), p -> new int[4])[site.potentialTier()]++;
		}

		tiersByProfession.forEach((profession, tiers) ->
			report.add(String.format(Locale.ROOT, "  %-28s 0=%d 1=%d 2=%d 3=%d", profession, tiers[0], tiers[1], tiers[2], tiers[3])));
		report.add("== Scored conditions met in generated villages");
		passRates.forEach((profession, conditions) -> conditions.forEach((condition, counts) ->
			report.add(String.format(Locale.ROOT, "  %-28s %-50s %d/%d", profession, condition, counts[0], counts[1]))));

		report.forEach(line -> System.out.println("[village survey] " + line));
		Path out = FabricLoader.getInstance().getGameDir().resolve("fairtrade-village-survey.txt");
		try {
			Files.write(out, report, StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new RuntimeException("Could not write " + out, e);
		}
	}

	/**
	 * Lives through one waking day in the village at full speed and tells how many villagers went out (leisure),
	 * and where the ones that didn't live and work: an ordinary village shouldn't get bored.
	 */
	private static List<String> leisureDay(TestServerContext server, BlockPos village) {
		AABB area = new AABB(village).inflate(SURVEY_RADIUS, 64, SURVEY_RADIUS);
		// Force-loaded chunks simulate their entities (the forced ticket has the simulation flag): no player needed,
		// and none walking around makes the world generate more terrain meanwhile.
		server.runCommand("time set 0");
		server.runOnServer(s -> s.overworld().getEntitiesOfClass(Villager.class, area, v -> true).forEach(v -> v.removeAttached(Leisure.STATE)));
		server.runCommand("gamerule advance_time true");
		server.runCommand("tick sprint " + WAKING_DAY_TICKS);
		server.waitFor(s -> !s.tickRateManager().isSprinting(), 20 * 60 * 60);
		server.runCommand("gamerule advance_time false");
		return server.computeOnServer(s -> {
			ServerLevel level = s.overworld();
			List<Villager> villagers = level.getEntitiesOfClass(Villager.class, area, Leisure::appliesTo);
			List<String> lines = new ArrayList<>();
			int out = 0;
			for (Villager villager : villagers) {
				if (Leisure.wentOutToday(villager)) {
					out++;
					continue;
				}

				Optional<GlobalPos> bell = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
				lines.add(String.format(Locale.ROOT, "    stayed in: %s at %s, bell %s, job site %s, bed %s",
					villager.getVillagerData().profession().getRegisteredName(), villager.blockPosition().toShortString(),
					distance(villager, bell), distance(villager, villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)),
					distance(villager, villager.getBrain().getMemory(MemoryModuleType.HOME))));
			}

			List<Villager> all = level.getEntitiesOfClass(Villager.class, area, v -> true);
			lines.addFirst(String.format(Locale.ROOT, "  leisure: %d of %d working villagers went out in a day (%d villagers in all, %d babies, %d jobless)",
				out, villagers.size(), all.size(), all.stream().filter(Villager::isBaby).count(),
				all.stream().filter(v -> !v.isBaby() && v.getVillagerData().profession().is(VillagerProfession.NONE)).count()));
			// Right away too: a long survey may be cut short.
			lines.forEach(line -> System.out.println("[leisure survey] " + line));
			return lines;
		});
	}

	private static String distance(Villager villager, Optional<GlobalPos> pos) {
		return pos.map(p -> String.format(Locale.ROOT, "%.0f", Math.sqrt(villager.position().distanceToSqr(Vec3.atCenterOf(p.pos()))))).orElse("none");
	}

	private static void collectPassRates(ServerLevel level, VillageSurvey.Site site, Map<String, Map<String, int[]>> passRates) {
		var poiType = level.getPoiManager().getType(site.pos());
		if (poiType.isEmpty()) {
			return;
		}

		Workstations.professionFor(poiType.get()).ifPresent(profession -> {
			ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, site.pos(), profession, false);
			for (ShopEvaluation.Report scored : shop.scored()) {
				int[] counts = passRates.computeIfAbsent(site.profession(), p -> new TreeMap<>())
					.computeIfAbsent(scored.condition().describe().getString(), c -> new int[2]);
				counts[1]++;
				if (scored.passed()) {
					counts[0]++;
				}
			}
		});
	}

	/** Village structure id and surface biome, probed at a job site that belongs to the village. */
	private static String villageKind(ServerLevel level, BlockPos probe) {
		StructureStart start = level.structureManager().getStructureWithPieceAt(probe, StructureTags.VILLAGE);
		String structure = start.isValid()
			? String.valueOf(level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getKey(start.getStructure()))
			: "unknown structure";
		int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, probe.getX(), probe.getZ());
		return structure + ", " + level.getBiome(probe.atY(surface)).getRegisteredName();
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
