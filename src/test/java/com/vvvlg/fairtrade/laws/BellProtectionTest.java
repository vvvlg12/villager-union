package com.vvvlg.fairtrade.laws;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BellAttachType;

import org.junit.jupiter.api.Test;

/** Only the block a bell hangs on is spared with it (0.4.2), not all six round it. */
class BellProtectionTest {
	@Test
	void aBellOnTheFloorStandsOnTheBlockBelow() {
		assertEquals(List.of(Direction.DOWN), BellProtection.supportSides(BellAttachType.FLOOR, Direction.NORTH));
	}

	@Test
	void aBellFromTheCeilingHangsOnTheBlockAbove() {
		assertEquals(List.of(Direction.UP), BellProtection.supportSides(BellAttachType.CEILING, Direction.EAST));
	}

	@Test
	void aBellOnAWallHangsOnTheWayItFaces() {
		assertEquals(List.of(Direction.WEST), BellProtection.supportSides(BellAttachType.SINGLE_WALL, Direction.WEST));
		assertEquals(List.of(Direction.SOUTH, Direction.NORTH), BellProtection.supportSides(BellAttachType.DOUBLE_WALL, Direction.SOUTH));
	}
}
