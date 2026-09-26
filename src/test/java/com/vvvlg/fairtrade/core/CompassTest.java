package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CompassTest {
	@Test
	void mainDirectionsUseMinecraftAxes() {
		assertEquals(Compass.NORTH, Compass.of(0, -10));
		assertEquals(Compass.EAST, Compass.of(10, 0));
		assertEquals(Compass.SOUTH, Compass.of(0, 10));
		assertEquals(Compass.WEST, Compass.of(-10, 0));
	}

	@Test
	void diagonals() {
		assertEquals(Compass.NORTH_EAST, Compass.of(10, -10));
		assertEquals(Compass.SOUTH_EAST, Compass.of(10, 10));
		assertEquals(Compass.SOUTH_WEST, Compass.of(-10, 10));
		assertEquals(Compass.NORTH_WEST, Compass.of(-10, -10));
	}

	@Test
	void sectorsAre45DegreesWide() {
		// 20 degrees east of north is still north, 25 degrees is north-east.
		assertEquals(Compass.NORTH, Compass.of(Math.sin(Math.toRadians(20)), -Math.cos(Math.toRadians(20))));
		assertEquals(Compass.NORTH_EAST, Compass.of(Math.sin(Math.toRadians(25)), -Math.cos(Math.toRadians(25))));
		// Just west of north wraps around to north, not north-west.
		assertEquals(Compass.NORTH, Compass.of(-0.1, -10));
	}

	@Test
	void samePositionDoesNotBreak() {
		assertEquals(Compass.SOUTH, Compass.of(0, 0));
	}
}
