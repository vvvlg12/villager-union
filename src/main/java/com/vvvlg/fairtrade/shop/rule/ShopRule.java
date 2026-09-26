package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

/**
 * Shop rule of one profession, loaded from data/&lt;namespace&gt;/fairtrade/shop_rules/&lt;profession&gt;.json.
 *
 * @param required conditions that must all hold for tier 1
 * @param scored   conditions worth points; enough points give tier 2 and 3
 */
public record ShopRule(List<ShopCondition> required, List<ScoredCondition> scored, Thresholds thresholds) {
	public static final Codec<ShopRule> CODEC = RecordCodecBuilder.create(i -> i.group(
		ConditionTypes.CODEC.listOf().optionalFieldOf("required", List.of()).forGetter(ShopRule::required),
		ScoredCondition.CODEC.listOf().optionalFieldOf("scored", List.of()).forGetter(ShopRule::scored),
		Thresholds.CODEC.optionalFieldOf("tier_thresholds", Thresholds.DEFAULT).forGetter(ShopRule::thresholds)
	).apply(i, ShopRule::new));

	/** Used when no datapack provides a rule, not even _default: workstation near a bell. */
	public static final ShopRule FALLBACK = new ShopRule(
		List.of(WorkstationCondition.INSTANCE, new PoiNearbyCondition(PoiNearbyCondition.MEETING, PoiNearbyCondition.DEFAULT_RADIUS)),
		List.of(),
		Thresholds.DEFAULT
	);

	public ShopRule {
		required = List.copyOf(required);
		scored = List.copyOf(scored);
	}

	public int maxPoints() {
		int total = 0;
		for (ScoredCondition entry : this.scored) {
			total += entry.points();
		}

		return total;
	}

	/** Horizontal radius of the block scan needed to evaluate every condition of this rule. */
	public int scanRadius() {
		int radius = 0;
		for (ShopCondition condition : this.required) {
			radius = Math.max(radius, condition.scanRadius());
		}

		for (ScoredCondition entry : this.scored) {
			radius = Math.max(radius, entry.condition().scanRadius());
		}

		return radius;
	}

	/** Vertical half-height of the block scan needed to evaluate every condition of this rule. */
	public int scanHeight() {
		int height = 0;
		for (ShopCondition condition : this.required) {
			height = Math.max(height, condition.scanHeight());
		}

		for (ScoredCondition entry : this.scored) {
			height = Math.max(height, entry.condition().scanHeight());
		}

		return height;
	}

	public record ScoredCondition(ShopCondition condition, int points) {
		// "points" sits next to the condition's own fields: {"type": "covered", "points": 1}
		public static final Codec<ScoredCondition> CODEC = RecordCodecBuilder.create(i -> i.group(
			ConditionTypes.MAP_CODEC.forGetter(ScoredCondition::condition),
			Codec.intRange(0, 100).optionalFieldOf("points", 1).forGetter(ScoredCondition::points)
		).apply(i, ScoredCondition::new));
	}

	/** Points needed for tier 2 and tier 3. */
	public record Thresholds(int tier2, int tier3) {
		/** Measured on 25 generated villages: with 4, about 9 in 10 village shops are tier 1. */
		public static final Thresholds DEFAULT = new Thresholds(4, 6);

		public static final Codec<Thresholds> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.intRange(0, 1000).optionalFieldOf("2", DEFAULT.tier2).forGetter(Thresholds::tier2),
			Codec.intRange(0, 1000).optionalFieldOf("3", DEFAULT.tier3).forGetter(Thresholds::tier3)
		).apply(i, Thresholds::new));
	}
}
