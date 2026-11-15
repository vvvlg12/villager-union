package com.vvvlg.fairtrade.jobsite;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.rule.ShopCondition;
import com.vvvlg.fairtrade.shop.rule.ShopRule;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.Comparator;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiRecord;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Some shop rules count other professions' workstations as decoration: a barrel as a librarian's storage (a
 * fisherman's workstation), a lectern as a cartographer's map stand. A jobless villager would take those and change
 * the shop. So a workstation that a working villager's shop counts as decoration isn't free to take; the ledger
 * can still send a chosen villager there.
 */
public final class DecorProtection {
	/** Farther than any block_count condition reaches (radius 6, height 4). */
	private static final int SEARCH_RADIUS = 8;

	private DecorProtection() {
	}

	/** The workstation of the working villager whose shop counts the workstation at pos as decoration, if any. */
	public static Optional<BlockPos> decorOf(ServerLevel level, BlockPos pos) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.shops.protectDecor) {
			return Optional.empty();
		}

		BlockState state = level.getBlockState(pos);
		return level.getPoiManager()
			.getInRange(type -> type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE), pos, SEARCH_RADIUS, PoiManager.Occupancy.IS_OCCUPIED)
			.filter(shop -> !shop.getPos().equals(pos) && counts(shop.getPoiType(), shop.getPos(), pos, state))
			.map(PoiRecord::getPos)
			.min(Comparator.comparingDouble(shop -> shop.distSqr(pos)));
	}

	/** How many other workstations this shop counts as decoration: those villagers leave alone. */
	public static int protectedIn(ServerLevel level, ShopEvaluation shop) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.shops.protectDecor) {
			return 0;
		}

		Optional<Holder<PoiType>> own = PoiTypes.forState(level.getBlockState(shop.anchor()));
		return (int) Stream.concat(shop.required().stream(), shop.scored().stream())
			.flatMap(report -> report.matches().stream())
			.filter(pos -> !pos.equals(shop.anchor()))
			.distinct()
			.filter(pos -> {
				BlockState state = level.getBlockState(pos);
				return JobSites.isWorkstation(state) && !(own.isPresent() && sameSite(own.get(), state));
			})
			.count();
	}

	/**
	 * Whether the block is itself a workstation of the shop's kind (a second lectern by a librarian's): a place of work
	 * for another villager of the profession, not decoration.
	 */
	private static boolean sameSite(Holder<PoiType> shopType, BlockState state) {
		return PoiTypes.forState(state).filter(type -> type.value() == shopType.value()).isPresent();
	}

	private static boolean counts(Holder<PoiType> shopType, BlockPos anchor, BlockPos pos, BlockState state) {
		if (sameSite(shopType, state)) {
			return false;
		}

		Optional<ShopRule> rule = Workstations.professionFor(shopType)
			.map(profession -> ShopRuleManager.INSTANCE.ruleFor(ShopRuleManager.professionId(profession)).rule());
		if (rule.isEmpty()) {
			return false;
		}

		int dx = pos.getX() - anchor.getX();
		int dy = pos.getY() - anchor.getY();
		int dz = pos.getZ() - anchor.getZ();
		return Stream.concat(rule.get().required().stream(), rule.get().scored().stream().map(ShopRule.ScoredCondition::condition))
			.anyMatch((ShopCondition condition) -> condition.counts(dx, dy, dz, state));
	}
}
