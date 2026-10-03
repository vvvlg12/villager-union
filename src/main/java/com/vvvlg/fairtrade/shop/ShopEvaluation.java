package com.vvvlg.fairtrade.shop;

import com.vvvlg.fairtrade.core.ShopScoring;
import com.vvvlg.fairtrade.shop.rule.ShopCondition;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/**
 * Result of evaluating the shop around one anchor.
 *
 * @param profession  profession whose rule was used
 * @param ruleId      id of the rule file that was applied
 * @param evaluatedAt game time of the evaluation, used for cache expiry
 */
public record ShopEvaluation(
	Identifier profession,
	Identifier ruleId,
	BlockPos anchor,
	List<Report> required,
	List<Report> scored,
	ShopScoring.Score score,
	long evaluatedAt
) {
	public ShopEvaluation {
		required = List.copyOf(required);
		scored = List.copyOf(scored);
	}

	public int tier() {
		return this.score.tier();
	}

	/**
	 * @param points      points this condition is worth (0 for required conditions)
	 * @param matches     positions that counted towards the condition
	 * @param requiredFor the tier this condition is a must for (see {@link com.vvvlg.fairtrade.shop.rule.ShopRule.ScoredCondition}), 0 if none
	 * @param fromTier    the tier its points start counting for, 0 for every tier
	 * @param grantsTier  the tier it makes the shop when met, 0 if none
	 */
	public record Report(ShopCondition condition, boolean passed, int points, @Nullable Component detail, List<BlockPos> matches, int requiredFor,
		int fromTier, int grantsTier) {
	}
}
