package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WitnessesTest {
	@Test
	void aKillingCountsInFullOnlyIfSeen() {
		assertEquals(5, Witnesses.killingPoints(5, true, 0.5));
		assertEquals(3, Witnesses.killingPoints(5, false, 0.5));
		assertEquals(2, Witnesses.killingPoints(4, false, 0.5));
		// Noticed always: never nothing for a killing that counts at all.
		assertEquals(1, Witnesses.killingPoints(5, false, 0.0));
		assertEquals(0, Witnesses.killingPoints(0, false, 0.5));
	}
}
