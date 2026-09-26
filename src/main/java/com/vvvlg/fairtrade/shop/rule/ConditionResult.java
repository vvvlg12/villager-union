package com.vvvlg.fairtrade.shop.rule;

import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * @param passed whether the condition holds
 * @param detail what was actually found, e.g. "3 of 6"; null when there is nothing to add
 */
public record ConditionResult(boolean passed, @Nullable Component detail) {
	public static ConditionResult of(boolean passed) {
		return new ConditionResult(passed, null);
	}
}
