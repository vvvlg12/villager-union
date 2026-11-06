package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class DemandMathTest {
	private static final DemandMath.Settings SETTINGS = new DemandMath.Settings(8, 2.0, 20.0, 3.0);

	private static DemandMath.Demand buy(DemandMath.Demand demand, long day, int times) {
		for (int i = 0; i < times; i++) {
			demand = DemandMath.bought(demand, day, SETTINGS);
		}

		return demand;
	}

	@Test
	void theFirstPurchasesOfADayAreFree() {
		DemandMath.Demand demand = buy(DemandMath.Demand.NONE, 10, 8);
		assertEquals(1.0, DemandMath.multiplier(demand, 10, SETTINGS), 1e-9);
		demand = buy(demand, 10, 1);
		assertEquals(1.02, DemandMath.multiplier(demand, 10, SETTINGS), 1e-9);
	}

	@Test
	void theSurgeHasACap() {
		DemandMath.Demand demand = buy(DemandMath.Demand.NONE, 10, 100);
		assertEquals(1.2, DemandMath.multiplier(demand, 10, SETTINGS), 1e-9);
	}

	@Test
	void aFullSurgeCoolsInThreeDays() {
		DemandMath.Demand demand = buy(DemandMath.Demand.NONE, 10, 100);
		assertTrue(DemandMath.multiplier(demand, 11, SETTINGS) > 1.0);
		assertTrue(DemandMath.multiplier(demand, 12, SETTINGS) > 1.0);
		assertEquals(1.0, DemandMath.multiplier(demand, 13, SETTINGS), 1e-9);
		assertTrue(DemandMath.stale(demand, 13, SETTINGS));
		assertFalse(DemandMath.stale(demand, 10, SETTINGS));
	}

	@Test
	void aNewDayCountsAgainButKeepsTheCooledSurge() {
		DemandMath.Demand demand = buy(DemandMath.Demand.NONE, 10, 18);
		assertEquals(1.2, DemandMath.multiplier(demand, 10, SETTINGS), 1e-9);
		// Next day: cooled by a third, and 8 more free purchases before it rises again.
		demand = buy(demand, 11, 8);
		assertEquals(1.0 + (20.0 - 20.0 / 3.0) / 100.0, DemandMath.multiplier(demand, 11, SETTINGS), 1e-9);
		demand = buy(demand, 11, 1);
		assertEquals(1.0 + (22.0 - 20.0 / 3.0) / 100.0, DemandMath.multiplier(demand, 11, SETTINGS), 1e-9);
	}
}
