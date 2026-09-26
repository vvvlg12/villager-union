package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class PriceMathTest {
	@Test
	void noChangeAtOne() {
		assertEquals(0, PriceMath.delta(10, 1.0));
		assertEquals(0, PriceMath.delta(64, 1.0));
	}

	@Test
	void penaltiesUseBasePrice() {
		assertEquals(10, PriceMath.delta(10, 2.0));
		assertEquals(5, PriceMath.delta(10, 1.5));
		assertEquals(20, PriceMath.delta(10, 3.0));
		assertEquals(3, PriceMath.delta(10, 1.25)); // 2.5 rounds half up
	}

	@Test
	void smallBasePrices() {
		assertEquals(0, PriceMath.delta(1, 1.25)); // 0.25 -> 0
		assertEquals(1, PriceMath.delta(1, 1.5)); // 0.5 -> 1
		assertEquals(1, PriceMath.delta(1, 2.0));
		assertEquals(0, PriceMath.delta(1, 0.9)); // -0.1 -> 0
	}

	@Test
	void discountsAreSymmetric() {
		assertEquals(-1, PriceMath.delta(10, 0.95)); // -0.5 rounds away from zero
		assertEquals(-1, PriceMath.delta(10, 0.9));
		assertEquals(-2, PriceMath.delta(20, 0.9));
		assertEquals(-3, PriceMath.delta(64, 0.95)); // -3.2
	}

	@Test
	void floatingPointNoiseDoesNotFlipRounding() {
		// 1.15 - 1.0 is 0.1499999..., 10 * that must still round to 2
		assertEquals(2, PriceMath.delta(10, 1.15));
		assertEquals(-2, PriceMath.delta(10, 0.85));
	}

	@Test
	void invalidInputsDoNothing() {
		assertEquals(0, PriceMath.delta(0, 2.0));
		assertEquals(0, PriceMath.delta(-5, 2.0));
		assertEquals(0, PriceMath.delta(10, 0.0));
		assertEquals(0, PriceMath.delta(10, -1.0));
		assertEquals(0, PriceMath.delta(10, Double.NaN));
		assertEquals(0, PriceMath.delta(10, Double.POSITIVE_INFINITY));
	}

	@Test
	void percentText() {
		assertEquals("+25%", PriceMath.percentText(1.25));
		assertEquals("+100%", PriceMath.percentText(2.0));
		assertEquals("-5%", PriceMath.percentText(0.95));
		assertEquals("0%", PriceMath.percentText(1.0));
	}
}
