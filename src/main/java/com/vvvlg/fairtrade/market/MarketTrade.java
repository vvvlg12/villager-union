package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.trader.TradeSession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;

/**
 * The market side of the trade that is open with a villager: the price change of each offer that buys goods, and
 * the offers shown as sold out because the warehouse is full. Lives only in memory, with the trade.
 */
public final class MarketTrade {
	private final BlockPos bell;
	private final Map<Integer, Double> prices = new HashMap<>();
	private final List<TradeSession.Confusion> blocked = new ArrayList<>();

	MarketTrade(BlockPos bell) {
		this.bell = bell;
	}

	/** The bell whose warehouse the goods go to. */
	public BlockPos bell() {
		return this.bell;
	}

	/** Price multiplier of the offer at this index from the stock of its good; 1 for the rest. */
	public double price(int index) {
		return this.prices.getOrDefault(index, 1.0);
	}

	void setPrice(int index, double price) {
		this.prices.put(index, price);
	}

	/** Offers shown as sold out for this trade because the warehouse is full, with their real uses. */
	public List<TradeSession.Confusion> blocked() {
		return List.copyOf(this.blocked);
	}

	boolean isBlocked(int index) {
		return this.blocked.stream().anyMatch(confusion -> confusion.index() == index);
	}

	void block(int index, int uses) {
		this.prices.remove(index);
		this.blocked.add(new TradeSession.Confusion(index, uses));
	}
}
