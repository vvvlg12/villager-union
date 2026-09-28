package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.core.MarketMath.Level;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

class MarketMathTest {
	/** The config defaults. */
	private static final MarketMath DEFAULTS = new MarketMath(1.0, 3.0, 5.0, 0.8, 2.0, 0.9, 3);

	@Test
	void theVillageUsesMoreWithMoreVillagers() {
		assertEquals(1, DEFAULTS.tradesPerDay(0));
		assertEquals(1, DEFAULTS.tradesPerDay(3));
		assertEquals(2, DEFAULTS.tradesPerDay(4));
		assertEquals(10, DEFAULTS.tradesPerDay(30));
		// Sticks: 32 a trade, a village of 8 uses three trades' worth a day.
		assertEquals(96, DEFAULTS.dailyUse(32, 8));
		assertEquals(1, DEFAULTS.dailyUse(0, 0));
	}

	@Test
	void levelsByDaysOfStock() {
		assertEquals(Level.DEFICIT, DEFAULTS.level(0.0));
		assertEquals(Level.DEFICIT, DEFAULTS.level(0.99));
		assertEquals(Level.NORMAL, DEFAULTS.level(1.0));
		assertEquals(Level.NORMAL, DEFAULTS.level(2.99));
		assertEquals(Level.SURPLUS, DEFAULTS.level(3.0));
		assertEquals(Level.SURPLUS, DEFAULTS.level(4.99));
		assertEquals(Level.FULL, DEFAULTS.level(5.0));
		assertEquals(Level.FULL, DEFAULTS.level(40.0));
	}

	@Test
	void pricesFollowTheStock() {
		assertEquals(0.8, DEFAULTS.price(0.5, false), 1.0E-9);
		assertEquals(1.0, DEFAULTS.price(2.0, false), 1.0E-9);
		assertEquals(1.0, DEFAULTS.price(3.0, false), 1.0E-9);
		assertEquals(1.5, DEFAULTS.price(4.0, false), 1.0E-9);
		assertEquals(2.0, DEFAULTS.price(9.0, false), 1.0E-9);
		// A need of the day comes on top.
		assertEquals(0.72, DEFAULTS.price(0.5, true), 1.0E-9);
		assertEquals(0.9, DEFAULTS.price(2.0, true), 1.0E-9);
	}

	@Test
	void aNewGoodStartsAtTheVanillaPrice() {
		int dailyUse = DEFAULTS.dailyUse(32, 8);
		int stock = DEFAULTS.startingStock(dailyUse);
		assertEquals(192, stock);
		assertEquals(Level.NORMAL, DEFAULTS.level(MarketMath.days(stock, dailyUse)));
	}

	@Test
	void theStockRunsOut() {
		assertEquals(100, MarketMath.consume(100, 30, 0));
		assertEquals(40, MarketMath.consume(100, 30, 2));
		assertEquals(0, MarketMath.consume(100, 30, 4));
		assertEquals(0, MarketMath.consume(100, 30, Long.MAX_VALUE));
		assertEquals(0, MarketMath.consume(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE));
	}

	@Test
	void wholeDaysForTheMessage() {
		assertEquals(5, MarketMath.wholeDays(480, 96));
		assertEquals(4, MarketMath.wholeDays(479, 96));
		assertEquals(0, MarketMath.wholeDays(5, 0));
	}

	@Test
	void needsAreWhatRunsOutFirst() {
		Map<String, Double> days = Map.of("wheat", 0.5, "sticks", 4.0, "paper", 1.5, "coal", 2.5);
		List<String> goods = List.of("coal", "paper", "sticks", "wheat");
		assertEquals(List.of("wheat", "paper"), DEFAULTS.needs(goods, days::get, 7L, 2));
		// Sold plenty of wheat yesterday: today the village wants something else.
		Map<String, Double> after = Map.of("wheat", 4.5, "sticks", 3.5, "paper", 1.0, "coal", 2.5);
		assertEquals(List.of("paper", "coal"), DEFAULTS.needs(goods, after::get, 8L, 2));
		// Nothing in surplus is ever needed.
		assertEquals(List.of("paper"), DEFAULTS.needs(List.of("paper", "sticks"), after::get, 8L, 2));
		assertEquals(List.of(), DEFAULTS.needs(goods, days::get, 7L, 0));
	}

	@Test
	void aTieIsBrokenByTheDay() {
		List<String> goods = List.of("a", "b", "c", "d", "e", "f", "g", "h");
		// Everything out of stock: the day decides, the same way for the whole day.
		List<String> first = DEFAULTS.needs(goods, good -> 0.0, 1L, 2);
		assertEquals(first, DEFAULTS.needs(goods, good -> 0.0, 1L, 2));
		boolean changes = false;
		for (long day = 2; day < 10 && !changes; day++) {
			changes = !first.equals(DEFAULTS.needs(goods, good -> 0.0, day, 2));
		}

		assertTrue(changes, "the needs never change from day to day");
	}
}
