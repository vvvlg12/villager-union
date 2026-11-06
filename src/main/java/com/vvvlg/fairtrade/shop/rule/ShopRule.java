package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.ShopScoring;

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

	/** Points that count towards tier 2 (everything but the store's own conditions). */
	public int maxTier2Points() {
		int total = 0;
		for (ScoredCondition entry : this.scored) {
			if (entry.countsForTier2()) {
				total += entry.points();
			}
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

	/**
	 * @param requiredFor the tier this condition is a must for, whatever the points (a store needs its profession's
	 *                    signature items); 0 if it only gives points
	 * @param fromTier    the points count from this tier on: 3 for what makes a building a store (walls, floor...),
	 *                    so an ordinary house doesn't get tier 2 out of them; 0 for every tier
	 * @param grantsTier  met, the shop is at least this tier whatever its points (a tier-marked rich village house is a
	 *                    shop); 0 if it only gives points
	 */
	public record ScoredCondition(ShopCondition condition, int points, int requiredFor, int fromTier, int grantsTier) {
		// "points", "required_for", "from_tier" and "grants_tier" sit next to the condition's own fields: {"type": "covered", "points": 1}
		public static final Codec<ScoredCondition> CODEC = RecordCodecBuilder.create(i -> i.group(
			ConditionTypes.MAP_CODEC.forGetter(ScoredCondition::condition),
			Codec.intRange(0, 100).optionalFieldOf("points", 1).forGetter(ScoredCondition::points),
			Codec.intRange(0, ShopScoring.MAX_TIER).optionalFieldOf("required_for", 0).forGetter(ScoredCondition::requiredFor),
			Codec.intRange(0, ShopScoring.MAX_TIER).optionalFieldOf("from_tier", 0).forGetter(ScoredCondition::fromTier),
			Codec.intRange(0, ShopScoring.MAX_TIER).optionalFieldOf("grants_tier", 0).forGetter(ScoredCondition::grantsTier)
		).apply(i, ScoredCondition::new));

		public ScoredCondition(ShopCondition condition, int points) {
			this(condition, points, 0, 0, 0);
		}

		/** Whether these points help towards tier 2 too. */
		public boolean countsForTier2() {
			return this.fromTier <= 2;
		}
	}

	/** Points needed for tier 2 and tier 3. */
	public record Thresholds(int tier2, int tier3) {
		/**
		 * Measured on 25 generated villages: with 4, about 9 in 10 village shops are tier 1 by points alone (their houses
		 * now earn their tier by points unless they are tier-marked rich houses).
		 */
		public static final Thresholds DEFAULT = new Thresholds(4, 6);

		public static final Codec<Thresholds> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.intRange(0, 1000).optionalFieldOf("2", DEFAULT.tier2).forGetter(Thresholds::tier2),
			Codec.intRange(0, 1000).optionalFieldOf("3", DEFAULT.tier3).forGetter(Thresholds::tier3)
		).apply(i, Thresholds::new));
	}
}
