package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.core.PriceMath;

import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Adds the trader-state change on top of vanilla's special price (reputation, Hero of the Village, ...)
 * and removes it again. Only the first cost is affected, like every vanilla price modifier.
 */
public final class PriceApplier {
	private PriceApplier() {
	}

	public static void apply(MerchantOffers offers, double multiplier) {
		for (MerchantOffer offer : offers) {
			int delta = PriceMath.delta(offer.getBaseCostA().getCount(), multiplier);
			if (delta != 0) {
				offer.addToSpecialPriceDiff(delta);
			}
		}
	}

	/**
	 * Vanilla 26.3 never clears special prices when trading ends and saves them to NBT, so the mod does it
	 * itself. Vanilla recomputes its own part at the start of every trade, so clearing it is harmless.
	 */
	public static void reset(MerchantOffers offers) {
		for (MerchantOffer offer : offers) {
			offer.resetSpecialPriceDiff();
		}
	}
}
