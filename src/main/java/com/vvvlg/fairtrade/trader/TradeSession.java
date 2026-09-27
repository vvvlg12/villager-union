package com.vvvlg.fairtrade.trader;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.TraderAssessment;

import java.util.List;

/**
 * What the mod applied to the trade that is currently open with a merchant.
 * Lives only in memory; it ends when the merchant's trading player is cleared.
 *
 * @param xpMultiplier   multiplier of the villager experience earned by trades in this session
 * @param lawMultiplier  price change from the village laws: fatigue, or a content villager's discount
 * @param fatigue        how tired the villager was when the trade opened
 * @param confused       offers an exhausted villager mixed up for this trade (also saved on the villager)
 */
public record TradeSession(TraderAssessment assessment, double xpMultiplier, double lawMultiplier, FatigueMath.Level fatigue, List<Confusion> confused) {
	public static TradeSession of(TraderAssessment assessment, double xpMultiplier) {
		return new TradeSession(assessment, xpMultiplier, 1.0, FatigueMath.Level.RESTED, List.of());
	}

	public double multiplier() {
		return this.assessment.multiplier() * this.lawMultiplier;
	}

	public boolean refused() {
		return this.assessment.refused();
	}

	/**
	 * An offer shown as sold out for this trade only.
	 *
	 * @param index  position in the villager's offers
	 * @param uses   its real uses, restored when the trade ends
	 */
	public record Confusion(int index, int uses) {
		public static final Codec<Confusion> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.INT.fieldOf("index").forGetter(Confusion::index),
			Codec.INT.fieldOf("uses").forGetter(Confusion::uses)
		).apply(i, Confusion::new));
	}
}
