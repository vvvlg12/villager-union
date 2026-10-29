package com.vvvlg.fairtrade.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;

import org.junit.jupiter.api.Test;

class BlueprintSelectionTest {
	@Test
	void sizeCountsBothCornersWhicheverWayTheyArePicked() {
		assertEquals(new Vec3i(1, 1, 1), BlueprintSelection.size(new BlockPos(5, 64, 5), new BlockPos(5, 64, 5)));
		assertEquals(new Vec3i(14, 9, 12), BlueprintSelection.size(new BlockPos(100, 60, -40), new BlockPos(113, 68, -29)));
		assertEquals(new Vec3i(14, 9, 12), BlueprintSelection.size(new BlockPos(113, 68, -29), new BlockPos(100, 60, -40)));
		assertEquals(new Vec3i(3, 2, 5), BlueprintSelection.size(new BlockPos(-1, -64, 2), new BlockPos(1, -63, -2)));
	}

	@Test
	void fitsUpToTheLimitEachWay() {
		assertTrue(BlueprintSelection.fits(new Vec3i(48, 48, 48), 48));
		assertTrue(BlueprintSelection.fits(new Vec3i(1, 30, 12), 48));
		assertFalse(BlueprintSelection.fits(new Vec3i(49, 10, 10), 48));
		assertFalse(BlueprintSelection.fits(new Vec3i(10, 49, 10), 48));
		assertFalse(BlueprintSelection.fits(new Vec3i(10, 10, 49), 48));
	}

	@Test
	void colorsAreReadAsHex() {
		assertEquals(0xFF55FF55, BlueprintSelection.color("#55FF55", 0));
		assertEquals(0xFFAB12CD, BlueprintSelection.color(" ab12cd ", 0));
		assertEquals(7, BlueprintSelection.color("green", 7));
		assertEquals(7, BlueprintSelection.color("#55FF5", 7));
		assertEquals(7, BlueprintSelection.color(null, 7));
	}
}
