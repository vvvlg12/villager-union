package com.vvvlg.fairtrade.blueprint;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Random;

import org.junit.jupiter.api.Test;

class LitematicMathTest {
	/** Packs values the plain way, bit by bit, as Litematica documents it: bit n of the stream is bit n % 64 of long n / 64. */
	static long[] pack(int[] values, int bits) {
		long[] data = new long[LitematicMath.longs(values.length, bits)];
		for (int i = 0; i < values.length; i++) {
			for (int bit = 0; bit < bits; bit++) {
				if ((values[i] >> bit & 1) != 0) {
					long n = (long) i * bits + bit;
					data[(int) (n / 64)] |= 1L << (n % 64);
				}
			}
		}

		return data;
	}

	@Test
	void bitsPerBlock() {
		assertEquals(2, LitematicMath.bits(1));
		assertEquals(2, LitematicMath.bits(2));
		assertEquals(2, LitematicMath.bits(4));
		assertEquals(3, LitematicMath.bits(5));
		assertEquals(4, LitematicMath.bits(16));
		assertEquals(5, LitematicMath.bits(17));
	}

	@Test
	void valuesAcrossLongsReadBack() {
		// 3, 5 and 7 bits don't divide 64: some values start in one long and end in the next.
		Random random = new Random(7);
		for (int bits : new int[] {2, 3, 5, 7, 12}) {
			int[] values = new int[500];
			for (int i = 0; i < values.length; i++) {
				values[i] = random.nextInt(1 << bits);
			}

			long[] data = pack(values, bits);
			for (int i = 0; i < values.length; i++) {
				assertEquals(values[i], LitematicMath.get(data, bits, i), "value " + i + " with " + bits + " bits");
			}
		}
	}

	@Test
	void negativeSizesStartAtTheOtherCorner() {
		assertEquals(10, LitematicMath.min(10, 5));
		assertEquals(6, LitematicMath.min(10, -5));
		assertEquals(0, LitematicMath.min(0, 1));
		assertEquals(0, LitematicMath.min(0, -1));
	}

	@Test
	void blocksGoXThenZThenY() {
		assertEquals(0, LitematicMath.index(0, 0, 0, 4, 3));
		assertEquals(1, LitematicMath.index(1, 0, 0, 4, 3));
		assertEquals(4, LitematicMath.index(0, 0, 1, 4, 3));
		assertEquals(12, LitematicMath.index(0, 1, 0, 4, 3));
	}
}
