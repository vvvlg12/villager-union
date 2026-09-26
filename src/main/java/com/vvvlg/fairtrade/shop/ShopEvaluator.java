package com.vvvlg.fairtrade.shop;

import com.vvvlg.fairtrade.core.ShopScoring;
import com.vvvlg.fairtrade.shop.rule.ConditionResult;
import com.vvvlg.fairtrade.shop.rule.ShopCondition;
import com.vvvlg.fairtrade.shop.rule.ShopRule;
import com.vvvlg.fairtrade.shop.rule.ShopRuleManager;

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
			required.add(new ShopEvaluation.Report(condition, result.passed(), 0, result.detail(), result.matches()));
		}

		int points = 0;
		List<ShopEvaluation.Report> scored = new ArrayList<>(rule.scored().size());
		for (ShopRule.ScoredCondition entry : rule.scored()) {
			ConditionResult result = entry.condition().test(context);
			if (result.passed()) {
				points += entry.points();
			}

			scored.add(new ShopEvaluation.Report(entry.condition(), result.passed(), entry.points(), result.detail(), result.matches()));
		}

		ShopScoring.Score score = ShopScoring.score(requiredMet, points, rule.maxPoints(), rule.thresholds().tier2(), rule.thresholds().tier3());
		return new ShopEvaluation(professionId, resolved.id(), anchor.immutable(), required, scored, score, level.getGameTime());
	}
}
