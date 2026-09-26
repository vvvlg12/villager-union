package com.vvvlg.fairtrade.trader;

import org.jspecify.annotations.Nullable;

/** Added to every AbstractVillager by mixin: holds the session of the currently open trade. */
public interface FairTradeMerchant {
	@Nullable TradeSession fairtrade$getSession();

	void fairtrade$setSession(@Nullable TradeSession session);
}
