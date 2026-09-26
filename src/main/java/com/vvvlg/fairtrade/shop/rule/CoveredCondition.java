package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.network.chat.Component;

/** Something above the trading spot blocks the sky. */
public record CoveredCondition() implements ShopCondition {
	public static final String TYPE = "covered";
	public static final CoveredCondition INSTANCE = new CoveredCondition();
	public static final MapCodec<CoveredCondition> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		return ConditionResult.of(!context.level().canSeeSky(context.anchor().above()));
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.covered");
	}
}
