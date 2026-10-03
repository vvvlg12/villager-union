package com.vvvlg.fairtrade.command;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.ShopScoring;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.shop.rule.WorkstationCondition;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Debug tool for balancing: for every job site around the source, the distance to the nearest bell and the
 * shop tier it would have once claimed. Used to pick the default bell radius and tier thresholds on real
 * generated villages.
 */
public final class VillageSurvey {
	public static final int DEFAULT_RADIUS = 128;
	/** Bells are searched a bit further out than job sites so edge sites still find their bell. */
	private static final int BELL_MARGIN = 96;

	private VillageSurvey() {
	}

	/**
	 * @param claimed       a villager has claimed this job site
	 * @param potentialTier tier the shop has, or would have once a villager claims it
	 */
	public record Site(BlockPos pos, String profession, double bellDistance, boolean claimed, int potentialTier, int points) {
	}

	static int run(CommandSourceStack source, int radius) {
		// Player-built villages have no structure, so the command looks at every job site around.
		List<Site> sites = survey(source.getLevel(), BlockPos.containing(source.getPosition()), radius, false);
		if (sites.isEmpty()) {
			source.sendFailure(Component.literal("No job sites within " + radius + " blocks"));
			return 0;
		}

		for (String line : summarize(sites, radius)) {
			source.sendSuccess(() -> Component.literal(line), false);
			FairTrade.LOGGER.info("[village survey] {}", line);
		}

		for (Site site : sites) {
			FairTrade.LOGGER.info("[village survey] {} {} bell={} claimed={} tier={} points={}",
				site.profession(), site.pos().toShortString(), fmt(site.bellDistance()), site.claimed(), site.potentialTier(), site.points());
		}

		return sites.size();
	}

	/**
	 * @param villageStructuresOnly keep only job sites inside a piece of a generated village, dropping barrels,
	 *                              cauldrons and the like that belong to other structures
	 */
	public static List<Site> survey(ServerLevel level, BlockPos center, int radius, boolean villageStructuresOnly) {
		PoiManager poiManager = level.getPoiManager();
		List<PoiRecord> jobSites = poiManager
			.getInRange(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), center, radius, PoiManager.Occupancy.ANY)
			.filter(record -> !villageStructuresOnly || level.structureManager().getStructureWithPieceAt(record.getPos(), StructureTags.VILLAGE).isValid())
			.toList();
		List<BlockPos> bells = poiManager
			.getInRange(type -> type.is(PoiTypes.MEETING), center, radius + BELL_MARGIN, PoiManager.Occupancy.ANY)
			.map(PoiRecord::getPos)
			.toList();

		List<Site> sites = new ArrayList<>();
		for (PoiRecord record : jobSites) {
			Optional<Holder<VillagerProfession>> profession = Workstations.professionFor(record.getPoiType());
			if (profession.isEmpty()) {
				continue;
			}

			BlockPos pos = record.getPos();
			double bellDistance = bells.stream().mapToDouble(bell -> Math.sqrt(bell.distSqr(pos))).min().orElse(Double.POSITIVE_INFINITY);
			ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, pos, profession.get(), true);
			// Judge the building, not whether a villager happened to walk in yet.
			boolean requiredExceptClaim = shop.required().stream()
				.allMatch(report -> report.passed() || report.condition() instanceof WorkstationCondition);
			ShopScoring.Score score = shop.score();
			int potentialTier = ShopScoring.score(requiredExceptClaim, score.points(), score.tier2Points(), score.maxPoints(), score.maxTier2Points(),
				score.tier2Threshold(), score.tier3Threshold(), score.lockedTier(), score.grantedTier()).tier();
			sites.add(new Site(pos, profession.get().getRegisteredName(), bellDistance, record.isOccupied(), potentialTier, score.points()));
		}

		sites.sort(Comparator.comparingDouble(Site::bellDistance));
		return sites;
	}

	public static List<String> summarize(List<Site> sites, int radius) {
		List<String> lines = new ArrayList<>();
		double[] distances = sites.stream().mapToDouble(Site::bellDistance).filter(Double::isFinite).sorted().toArray();
		int[] tiers = new int[4];
		long claimed = 0;
		for (Site site : sites) {
			tiers[site.potentialTier()]++;
			if (site.claimed()) {
				claimed++;
			}
		}

		lines.add("Village survey, radius " + radius + ": " + sites.size() + " job sites (" + claimed + " claimed)");
		if (distances.length > 0) {
			lines.add(String.format(Locale.ROOT, "Bell distance: min %s, median %s, p90 %s, max %s",
				fmt(distances[0]), fmt(distances[distances.length / 2]), fmt(distances[(int) Math.floor((distances.length - 1) * 0.9)]), fmt(distances[distances.length - 1])));
			lines.add("Beyond 48: " + countAbove(distances, 48) + ", beyond 64: " + countAbove(distances, 64) + ", beyond 80: " + countAbove(distances, 80));
		}

		int noBell = sites.size() - distances.length;
		if (noBell > 0) {
			lines.add("No bell found for " + noBell + " sites");
		}

		lines.add("Tiers once claimed: 0=" + tiers[0] + " 1=" + tiers[1] + " 2=" + tiers[2] + " 3=" + tiers[3]);
		return lines;
	}

	private static long countAbove(double[] values, double limit) {
		long count = 0;
		for (double value : values) {
			if (value > limit) {
				count++;
			}
		}

		return count;
	}

	private static String fmt(double value) {
		return Double.isFinite(value) ? String.format(Locale.ROOT, "%.1f", value) : "-";
	}
}
