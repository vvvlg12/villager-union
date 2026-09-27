package com.vvvlg.fairtrade.shop.rule;

import com.vvvlg.fairtrade.shop.ShopContext;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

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

	/**
	 * Whether this block, at this offset from the anchor, would count towards the condition (a barrel next to a
	 * lectern as storage). Used to keep villagers off workstations that decorate another villager's shop.
	 */
	default boolean counts(int dx, int dy, int dz, BlockState state) {
		return false;
	}
}
