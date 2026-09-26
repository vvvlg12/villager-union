package com.vvvlg.fairtrade.shop.rule;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * @param passed  whether the condition holds
 * @param detail  what was actually found, e.g. "3 of 6"; null when there is nothing to add
 * @param matches positions that counted towards the condition, shown by the ledger's highlight
 */
public record ConditionResult(boolean passed, @Nullable Component detail, List<BlockPos> matches) {
	public ConditionResult {
		matches = List.copyOf(matches);
	}

	public ConditionResult(boolean passed, @Nullable Component detail) {
		this(passed, detail, List.of());
	}

	public static ConditionResult of(boolean passed) {
		return new ConditionResult(passed, null);
	}
}
