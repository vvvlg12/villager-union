package com.vvvlg.fairtrade.network;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class SignatureTest {
	private static final List<Integer> SCRIBBLE = List.of(Signature.point(1, 1, true), Signature.point(20, 10, false), Signature.point(30, 5, true));

	@Test
	void aSignatureIsStrokesOnTheLine() {
		assertTrue(Signature.valid(SCRIBBLE));
		assertEquals(20, Signature.x(SCRIBBLE.get(1)));
		assertEquals(10, Signature.y(SCRIBBLE.get(1)));
		assertTrue(Signature.startsStroke(SCRIBBLE.get(2)));
		assertFalse(Signature.startsStroke(SCRIBBLE.get(1)));
	}

	@Test
	void rubbishFromAClientIsNoSignature() {
		assertFalse(Signature.valid(List.of()));
		// Not starting a stroke.
		assertFalse(Signature.valid(List.of(Signature.point(1, 1, false))));
		// Off the line.
		assertFalse(Signature.valid(List.of(Signature.point(Signature.WIDTH, 1, true))));
		assertFalse(Signature.valid(List.of(Signature.point(1, Signature.HEIGHT, true))));
		// Bits that mean nothing.
		assertFalse(Signature.valid(List.of(Signature.point(1, 1, true) | 1 << 20)));
		assertFalse(Signature.valid(List.of(-1)));
		// Too long.
		List<Integer> tooLong = new ArrayList<>();
		tooLong.add(Signature.point(0, 0, true));
		for (int i = 0; i < Signature.MAX_POINTS; i++) {
			tooLong.add(Signature.point(i % Signature.WIDTH, 3, false));
		}

		assertFalse(Signature.valid(tooLong));
	}

	@Test
	void keptOnAnItem() {
		assertArrayEquals(new int[] {SCRIBBLE.get(0), SCRIBBLE.get(1), SCRIBBLE.get(2)}, Signature.stored(SCRIBBLE));
		assertEquals(SCRIBBLE, Signature.read(Signature.stored(SCRIBBLE)));
		// A tampered item's signature reads as none.
		assertEquals(List.of(), Signature.read(new int[] {-1, 5}));
		assertEquals(0, Signature.stored(List.of(7)).length);
	}
}
