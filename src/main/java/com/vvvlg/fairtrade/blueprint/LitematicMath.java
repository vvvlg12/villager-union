package com.vvvlg.fairtrade.blueprint;

/**
 * The arithmetic of Litematica's .litematic files, kept apart so tests need no game. Blocks of a region are palette
 * indices packed tightly into a long array: each takes {@link #bits} bits, and one may run over into the next long.
 */
public final class LitematicMath {
	private LitematicMath() {
	}

	/** Bits per block for a palette of this size: enough for the largest index, never fewer than 2. */
	public static int bits(int paletteSize) {
		return Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, paletteSize - 1)));
	}

	/** How many longs hold this many blocks. */
	public static int longs(long blocks, int bits) {
		return (int) ((blocks * bits + 63) / 64);
	}

	/** The palette index of block number {@code index}. */
	public static int get(long[] data, int bits, long index) {
		long start = index * bits;
		int first = (int) (start >> 6);
		int last = (int) ((start + bits - 1) >> 6);
		int offset = (int) (start & 63);
		long mask = (1L << bits) - 1;
		if (first == last) {
			return (int) ((data[first] >>> offset) & mask);
		}

		return (int) (((data[first] >>> offset) | (data[last] << (64 - offset))) & mask);
	}

	/**
	 * The lowest coordinate a region covers along one axis. Litematica stores where the selection started and a size
	 * that is negative when it was dragged towards lower coordinates: then the start is the highest corner.
	 */
	public static int min(int position, int size) {
		return size < 0 ? position + size + 1 : position;
	}

	/** Block number of (x, y, z) in a region: x first, then z, then y, as Litematica stores them. */
	public static long index(int x, int y, int z, int sizeX, int sizeZ) {
		return ((long) y * sizeZ + z) * sizeX + x;
	}
}
