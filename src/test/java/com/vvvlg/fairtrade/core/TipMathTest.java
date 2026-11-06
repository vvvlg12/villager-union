package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TipMathTest {
	@Test
	void everySecondEmeraldSoftensAPoint() {
		TipMath.Outcome first = TipMath.tip(TipMath.Tip.NONE, 10, 4, 2, 0.0, 0.5);
		assertTrue(first.accepted());
		assertEquals(0, first.points());
		TipMath.Outcome second = TipMath.tip(first.tip(), 10, 4, 2, 0.0, 0.5);
		assertEquals(1, second.points());
		assertEquals(0, second.tip().carry());
	}

	@Test
	void theCarryKeepsAcrossDays() {
		TipMath.Outcome first = TipMath.tip(TipMath.Tip.NONE, 10, 4, 2, 0.0, 0.5);
		TipMath.Outcome nextDay = TipMath.tip(first.tip(), 11, 4, 2, 0.0, 0.5);
		assertEquals(1, nextDay.points());
	}

	@Test
	void aVillagerTakesOnlySoManyADay() {
		TipMath.Tip tip = TipMath.Tip.NONE;
		for (int i = 0; i < 4; i++) {
			TipMath.Outcome outcome = TipMath.tip(tip, 10, 4, 2, 0.0, 0.5);
			assertTrue(outcome.accepted());
			tip = outcome.tip();
		}

		TipMath.Outcome fifth = TipMath.tip(tip, 10, 4, 2, 0.0, 0.5);
		assertFalse(fifth.accepted());
		assertEquals(tip, fifth.tip());
		assertTrue(TipMath.tip(tip, 11, 4, 2, 0.0, 0.5).accepted());
	}

	@Test
	void theDiscountIsRolledOnceADayForTheNextDay() {
		TipMath.Outcome lucky = TipMath.tip(TipMath.Tip.NONE, 10, 4, 2, 0.35, 0.2);
		assertTrue(lucky.lucky());
		assertTrue(lucky.tip().discounted(11));
		assertFalse(lucky.tip().discounted(10));
		// A later emerald the same day rolls nothing, lucky or not: it doesn't take the discount back either.
		TipMath.Outcome again = TipMath.tip(lucky.tip(), 10, 4, 2, 0.35, 0.0);
		assertFalse(again.lucky());
		assertTrue(again.tip().discounted(11));
		TipMath.Outcome unlucky = TipMath.tip(TipMath.Tip.NONE, 10, 4, 2, 0.35, 0.9);
		assertFalse(unlucky.lucky());
		assertFalse(unlucky.tip().discounted(11));
	}

	@Test
	void oldTipsGoStale() {
		TipMath.Tip tip = TipMath.tip(TipMath.Tip.NONE, 10, 4, 1, 0.0, 0.5).tip();
		assertFalse(tip.stale(11));
		assertTrue(tip.stale(14));
		assertFalse(TipMath.tip(TipMath.Tip.NONE, 10, 4, 2, 0.0, 0.5).tip().stale(14));
	}

	@Test
	void aLuckyTipDoesNotTakeAwayTodaysDiscount() {
		// Yesterday's lucky tip: a discount today. Today's first tip, lucky or not, leaves it today.
		TipMath.Tip yesterday = new TipMath.Tip(9, 1, 1, 10);
		TipMath.Outcome today = TipMath.tip(yesterday, 10, 4, 2, 1.0, 0.0);
		assertTrue(today.accepted());
		assertFalse(today.lucky());
		assertTrue(today.tip().discounted(10));
		// The day after, with no discount to come, a lucky tip wins one again.
		assertTrue(TipMath.tip(today.tip(), 11, 4, 2, 1.0, 0.0).lucky());
	}
}
