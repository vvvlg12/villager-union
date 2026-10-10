package com.vvvlg.fairtrade.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.core.WorkSchedule;

import org.junit.jupiter.api.Test;

class OrderMathTest {
	@Test
	void anOrderCostsHalfNowAndHalfLater() {
		OrderMath.Quote quote = OrderMath.quote(48, 0, 0, -1, 1.0, 0.3);
		assertEquals(24, quote.deposit());
		assertEquals(24, quote.remainder());
		assertEquals(48, quote.price());
		OrderMath.Quote odd = OrderMath.quote(49, 0, 0, -1, 1.0, 0.3);
		assertEquals(24, odd.deposit());
		assertEquals(25, odd.remainder());
	}

	@Test
	void theOrdersPriceHasTheDiscountsAndTheFloor() {
		// The best store: -10%.
		assertEquals(43, OrderMath.quote(48, 0, 0, -1, 0.9, 0.3).price());
		// A hero: 30% off.
		assertEquals(34, OrderMath.quote(48, 0, 0, 0, 1.0, 0.3).price());
		// Cured, a hero, the best store: the floor holds at 30%.
		OrderMath.Quote cheap = OrderMath.quote(48, 600, 500, 0, 0.9, 0.3);
		assertEquals(15, cheap.price());
		assertTrue(cheap.breakdown().raised() > 0);
		assertTrue(cheap.breakdown().cured() < 0);
		// Locked up and cured: the higher floor.
		assertEquals(27, OrderMath.quote(48, 600, 500, 0, 1.0, 0.55).price());
		// No floor: vanilla's discounts all the way, but never for nothing.
		assertEquals(1, OrderMath.quote(48, 2000, 0, 4, 0.5, 0.0).price());
	}

	@Test
	void aStackAtMostEachTime() {
		OrderMath.Quote dear = OrderMath.quote(200, 0, 0, -1, 1.0, 0.3);
		assertEquals(64, dear.deposit());
		assertEquals(64, dear.remainder());
	}

	@Test
	void daysAreWhole() {
		assertEquals(3, OrderMath.days(3.0));
		assertEquals(3, OrderMath.days(2.2));
		assertEquals(1, OrderMath.days(0.01));
	}

	@Test
	void breaksComeAfterEachRoundAndOutOfWorkHours() {
		assertTrue(OrderMath.onBreak(100L, 200L, WorkSchedule.Slot.WORK));
		assertFalse(OrderMath.onBreak(200L, 200L, WorkSchedule.Slot.WORK));
		assertTrue(OrderMath.onBreak(500L, 0L, WorkSchedule.Slot.IDLE));
		assertTrue(OrderMath.onBreak(500L, 0L, WorkSchedule.Slot.MEET));
		// Asleep is no break.
		assertFalse(OrderMath.onBreak(500L, 0L, WorkSchedule.Slot.REST));

		assertTrue(OrderMath.breakAfter(5980, 6000, 6000, 21000));
		assertFalse(OrderMath.breakAfter(6000, 6020, 6000, 21000));
		// The last round: done, no break.
		assertFalse(OrderMath.breakAfter(20990, 21010, 6000, 21000));
		assertFalse(OrderMath.breakAfter(0, 20, 0, 21000));
	}

	@Test
	void onABreakOnlyTheFirstLevelsOffers() {
		assertEquals(2, OrderMath.offersOnBreak(10));
		assertEquals(1, OrderMath.offersOnBreak(1));
		assertEquals(0, OrderMath.offersOnBreak(0));
	}

	@Test
	void aMasterIsAnnouncedOnce() {
		assertTrue(OrderMath.mastered(4, 5));
		assertFalse(OrderMath.mastered(5, 5));
		assertFalse(OrderMath.mastered(3, 4));
		// First seen as a master (a world loaded): nothing to say.
		assertFalse(OrderMath.mastered(0, 5));
	}
}
