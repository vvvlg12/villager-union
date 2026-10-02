package com.vvvlg.fairtrade.order;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class QualityTest {
	@Test
	void aRestedMasterRollsTheUsualOdds() {
		assertEquals(Quality.MASTERWORK, Quality.roll(0.05, 0.0, 0));
		assertEquals(Quality.EXCELLENT, Quality.roll(0.15, 0.0, 0));
		assertEquals(Quality.EXCELLENT, Quality.roll(0.39, 0.0, 0));
		assertEquals(Quality.GOOD, Quality.roll(0.40, 0.0, 0));
		assertEquals(Quality.GOOD, Quality.roll(0.99, 0.0, 0));
	}

	@Test
	void aWornOutMasterMakesNoMasterworks() {
		assertEquals(Quality.EXCELLENT, Quality.roll(0.0, 1.0, 0));
		assertEquals(Quality.EXCELLENT, Quality.roll(0.14, 1.0, 0));
		assertEquals(Quality.GOOD, Quality.roll(0.15, 1.0, 0));
		// Half the time tired: half the masterworks.
		assertEquals(Quality.MASTERWORK, Quality.roll(0.04, 0.5, 0));
		assertEquals(Quality.EXCELLENT, Quality.roll(0.06, 0.5, 0));
	}

	@Test
	void eachFlawTakesItDownAStep() {
		assertEquals(Quality.EXCELLENT, Quality.roll(0.05, 0.0, 1));
		assertEquals(Quality.GOOD, Quality.roll(0.05, 0.0, 2));
		assertEquals(Quality.GOOD, Quality.roll(0.15, 0.0, 3));
	}

	@Test
	void strainIsTheShareOfTiredWork() {
		OrderState fresh = OrderState.taken(1, new java.util.UUID(0, 0), 24, 24, 100);
		assertEquals(0.0, fresh.strained());
		OrderState worked = fresh.worked(20, 2).worked(20, 0).worked(20, 1).worked(20, 1);
		assertEquals(0.5, worked.strained(), 1e-9);
		assertEquals(20, worked.ticksLeft());
	}
}
