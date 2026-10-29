package com.vvvlg.fairtrade.shop;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.ShopScoring;
import com.vvvlg.fairtrade.shop.rule.ConditionResult;
import com.vvvlg.fairtrade.shop.rule.ShopCondition;
import com.vvvlg.fairtrade.shop.rule.ShopRule;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;
import com.vvvlg.fairtrade.shop.rule.VillageHouseCondition;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/** Applies the profession's shop rule to the surroundings of an anchor. */
public final class ShopEvaluator {
	private ShopEvaluator() {
	}

	public static ShopEvaluation evaluate(ServerLevel level, BlockPos anchor, Holder<VillagerProfession> profession) {
		Identifier professionId = ShopRuleManager.professionId(profession);
		ShopRuleManager.Resolved resolved = ShopRuleManager.INSTANCE.ruleFor(professionId);
		ShopRule rule = resolved.rule();
		ShopContext context = new ShopContext(level, anchor, profession, rule.scanRadius(), rule.scanHeight());

		boolean requiredMet = true;
		List<ShopEvaluation.Report> required = new ArrayList<>(rule.required().size());
		for (ShopCondition condition : rule.required()) {
			ConditionResult result = condition.test(context);
			requiredMet &= result.passed();
			required.add(new ShopEvaluation.Report(condition, result.passed(), 0, result.detail(), result.matches(), 0, 0, 0));
		}

		int points = 0;
		int tier2Points = 0;
		int lockedTier = 0;
		int grantedTier = 0;
		List<ShopEvaluation.Report> scored = new ArrayList<>(rule.scored().size());
		for (ShopRule.ScoredCondition entry : rule.scored()) {
			ConditionResult result = entry.condition().test(context);
			if (result.passed()) {
				points += entry.points();
				tier2Points += entry.countsForTier2() ? entry.points() : 0;
				grantedTier = Math.max(grantedTier, entry.grantsTier());
			} else if (entry.requiredFor() > 0) {
				lockedTier = lockedTier == 0 ? entry.requiredFor() : Math.min(lockedTier, entry.requiredFor());
			}

			scored.add(new ShopEvaluation.Report(entry.condition(), result.passed(), entry.points(), result.detail(), result.matches(),
				entry.requiredFor(), entry.fromTier(), entry.grantsTier()));
		}

		int ceiling = ConfigManager.get().shops.villageHouseCeiling ? VillageHouseCondition.ceiling(level, anchor) : 0;
		ShopScoring.Score score = ShopScoring.score(requiredMet, points, tier2Points, rule.maxPoints(), rule.maxTier2Points(),
			rule.thresholds().tier2(), rule.thresholds().tier3(), lockedTier, grantedTier, ceiling);
		return new ShopEvaluation(professionId, resolved.id(), anchor.immutable(), required, scored, score, level.getGameTime());
	}
}
