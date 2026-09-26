package com.vvvlg.fairtrade.shop.rule;

import com.vvvlg.fairtrade.shop.ShopContext;

import net.minecraft.network.chat.Component;

/** One requirement of a shop rule. New types are registered in {@link ConditionTypes}. */
public interface ShopCondition {
	/** Type id as written in the "type" field of the rule JSON. */
	String type();

	ConditionResult test(ShopContext context);

	/** Short human-readable description for inspection output. */
	Component describe();

	/** Horizontal radius of the shared block scan this condition reads, 0 if it doesn't use it. */
	default int scanRadius() {
		return 0;
	}

	/** Vertical half-height of the shared block scan this condition reads. */
	default int scanHeight() {
		return 0;
	}
}
