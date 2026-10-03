package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.config.ConfigManager;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * How many more times each offer can be traded before it sells out: a small number under the offer's arrow in the
 * trading screen, gold for the last one. Vanilla sends the uses to every client but shows only the sold-out cross.
 */
public final class TradeStock {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GOLD = 0xFFFFC040;
	private static final float SCALE = 0.75F;

	private TradeStock() {
	}

	/** Under the arrow of an offer row: {@code xo} is the screen's left edge, {@code decorHeight} the top of the row's items. */
	public static void draw(GuiGraphicsExtractor graphics, MerchantOffer offer, int xo, int decorHeight) {
		int left = offer.getMaxUses() - offer.getUses();
		if (left <= 0 || !ConfigManager.get().client.showStock) {
			return;
		}

		graphics.pose().pushMatrix();
		// Centred under the arrow (10 wide at xo + 60), in the gap above the next row.
		graphics.pose().translate(xo + 65, decorHeight + 12);
		graphics.pose().scale(SCALE, SCALE);
		graphics.centeredText(Minecraft.getInstance().font, String.valueOf(left), 0, 0, left == 1 ? GOLD : WHITE);
		graphics.pose().popMatrix();
	}
}
