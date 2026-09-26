package com.vvvlg.fairtrade.shop.rule;

import com.mojang.serialization.MapCodec;
import com.vvvlg.fairtrade.shop.ShopContext;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.network.chat.Component;

/**
 * The anchor is a job site of the right profession and is claimed by a villager.
 * That it is claimed by the trading villager itself is guaranteed by how the anchor is found
 * (the villager's own JOB_SITE memory).
 */
public record WorkstationCondition() implements ShopCondition {
	public static final String TYPE = "workstation";
	public static final WorkstationCondition INSTANCE = new WorkstationCondition();
	public static final MapCodec<WorkstationCondition> CODEC = MapCodec.unit(INSTANCE);

	@Override
	public String type() {
		return TYPE;
	}

	@Override
	public ConditionResult test(ShopContext context) {
		return switch (context.workstation()) {
			case CLAIMED -> ConditionResult.of(true);
			case UNCLAIMED -> new ConditionResult(false, ServerText.tr("fairtrade.detail.workstation.unclaimed"));
			case MISSING -> new ConditionResult(false, ServerText.tr("fairtrade.detail.workstation.missing"));
		};
	}

	@Override
	public Component describe() {
		return ServerText.tr("fairtrade.condition.workstation");
	}
}
