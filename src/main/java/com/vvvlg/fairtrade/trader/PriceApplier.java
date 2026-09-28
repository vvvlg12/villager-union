package com.vvvlg.fairtrade.trader;

import com.vvvlg.fairtrade.core.PriceMath;

import java.util.function.IntToDoubleFunction;

import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * Adds the trader-state change on top of vanilla's special price (reputation, Hero of the Village, ...)
 * and removes it again. Only the first cost is affected, like every vanilla price modifier.
 */
public final class PriceApplier {
	private PriceApplier() {
	}

	/** @param multiplier  price multiplier of the offer at each index */
	public static void apply(MerchantOffers offers, IntToDoubleFunction multiplier) {
		for (int i = 0; i < offers.size(); i++) {
			MerchantOffer offer = offers.get(i);
			int delta = PriceMath.delta(offer.getBaseCostA().getCount(), multiplier.applyAsDouble(i));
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
