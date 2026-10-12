package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class PriceFloorTest {
	@Test
	void theFloorIsAShareOfTheBasePrice() {
		assertEquals(3, PriceFloor.floorPrice(10, 0.3));
		assertEquals(6, PriceFloor.floorPrice(10, 0.55));
		// Never below one item, and none at 0 (vanilla's).
		assertEquals(1, PriceFloor.floorPrice(1, 0.3));
		assertEquals(0, PriceFloor.floorPrice(10, 0.0));
		assertEquals(20, PriceFloor.floorPrice(20, 1.5));
	}

	@Test
	void aMistreatedVillagerHasTheHigherFloor() {
		assertEquals(0.3, PriceFloor.floor(false, 0.3, 0.55));
		assertEquals(0.55, PriceFloor.floor(true, 0.3, 0.55));
		// Set lower than the usual one, the usual one holds.
		assertEquals(0.3, PriceFloor.floor(true, 0.3, 0.1));
	}

	@Test
	void vanillaDiscountsAreWorkedOutAsVanillaDoes() {
		assertEquals(0, PriceFloor.heroDiscount(20, -1));
		assertEquals(6, PriceFloor.heroDiscount(20, 0));
		assertEquals(7, PriceFloor.heroDiscount(20, 1));
		// At least one.
		assertEquals(1, PriceFloor.heroDiscount(2, 0));
		assertEquals(10, PriceFloor.reputationDiscount(200, 0.05F));
		assertEquals(-3, PriceFloor.reputationDiscount(-50, 0.05F));
	}

	@Test
	void everyDiscountShowsAndTheFloorHolds() {
		// Cured (reputation 200 of it 100 for the cure, 0.2 a point), a hero, the best shop: 20 for 2.
		int vanilla = -PriceFloor.reputationDiscount(200, 0.2F) - PriceFloor.heroDiscount(20, 0);
		PriceFloor.Breakdown price = PriceFloor.breakdown(20, vanilla, 100, 0.2F, 0, -2, 0.3);
		assertEquals(-20, price.cured());
		assertEquals(-20, price.reputation());
		assertEquals(-6, price.hero());
		assertEquals(-2, price.markup());
		assertEquals(6, price.floor());
		// Down to -28 without the floor: put back up to 6.
		assertEquals(34, price.raised());
		assertEquals(6, price.price());
		assertEquals(price.markup() + price.raised(), price.diff() - vanilla);
	}

	@Test
	void aCellDoesNotPayEvenWithACure() {
		// Cured, a hero: locked up (+100% for the cell), the discounts still take it below nothing; the higher floor holds.
		int vanilla = -PriceFloor.reputationDiscount(200, 0.2F) - PriceFloor.heroDiscount(20, 0);
		PriceFloor.Breakdown locked = PriceFloor.breakdown(20, vanilla, 100, 0.2F, 0, 20, PriceFloor.floor(true, 0.3, 0.55));
		assertEquals(11, locked.price());
		assertEquals(17, locked.raised());
		// The same villager free, at the best shop: the usual floor.
		PriceFloor.Breakdown free = PriceFloor.breakdown(20, vanilla, 100, 0.2F, 0, -2, PriceFloor.floor(false, 0.3, 0.55));
		assertEquals(6, free.price());
	}

	@Test
	void noFloorIsVanillas() {
		PriceFloor.Breakdown price = PriceFloor.breakdown(20, -25, 0, 0.2F, -1, 0, 0.0);
		assertEquals(0, price.raised());
		assertEquals(-5, price.price());
		assertEquals(-25, price.reputation());
		assertEquals(0, price.cured());
	}

	@Test
	void aBadNameIsAMarkupNotACure() {
		PriceFloor.Breakdown price = PriceFloor.breakdown(10, 3, 0, 0.2F, -1, 0, 0.3);
		assertEquals(3, price.reputation());
		assertEquals(0, price.cured());
		assertEquals(13, price.price());
	}

	@Test
	void breakdownsGoToTheClientAndBack() {
		List<PriceFloor.Breakdown> prices = List.of(new PriceFloor.Breakdown(20, -20, -20, -6, -2, 6, 34), new PriceFloor.Breakdown(1, 0, 0, 0, 1, 1, 0));
		List<Integer> numbers = PriceFloor.pack(prices);
		assertEquals(2 * PriceFloor.Breakdown.SIZE, numbers.size());
		assertEquals(prices, PriceFloor.unpack(numbers));
		// A short tail is left out.
		assertEquals(prices.subList(0, 1), PriceFloor.unpack(numbers.subList(0, PriceFloor.Breakdown.SIZE + 3)));
	}
}
