package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;

import org.junit.jupiter.api.Test;

class ChessEngineTest {
	@Test
	void itNeverMissesAMateInOne() {
		for (int seed = 0; seed < 5; seed++) {
			ChessBoard board = ChessBoard.fromFen("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1");
			ChessEngine.Choice choice = ChessEngine.choose(board, 2, 60, new Random(seed));
			assertEquals("a1a8", ChessBoard.uci(choice.move()));
			assertEquals(ChessBoard.Status.CHECKMATE, board.play(choice.move()).status());
		}
	}

	@Test
	void itTakesAHangingQueen() {
		ChessBoard board = ChessBoard.fromFen("4k3/8/8/3q4/8/8/3R4/4K3 w - - 0 1");
		assertEquals("d2d5", ChessBoard.uci(ChessEngine.choose(board, 1, 30, new Random(1)).move()));
	}

	@Test
	void itDoesNotGiveItsQueenAway() {
		// Black's queen can take a pawn guarded by a pawn; a fish that looks ahead won't.
		ChessBoard board = ChessBoard.fromFen("4k3/8/8/3q4/8/2P5/3P4/4K3 b - - 0 1");
		for (int seed = 0; seed < 5; seed++) {
			int move = ChessEngine.choose(board, 2, 30, new Random(seed)).move();
			assertTrue(!ChessBoard.uci(move).equals("d5d2"), "gave the queen for a pawn");
		}
	}

	@Test
	void itPlaysAWholeGameAgainstItself() {
		ChessBoard board = ChessBoard.start();
		Random random = new Random(3);
		int plies = 0;
		while (board.status() == ChessBoard.Status.PLAYING && plies < 120) {
			int move = ChessEngine.choose(board, 2, 40, random).move();
			assertTrue(board.legalMoves().contains(move));
			board = board.play(move);
			plies++;
		}

		assertTrue(plies > 10);
	}

	@Test
	void theEvaluationIsEvenAtTheStart() {
		assertEquals(0, ChessEngine.evaluate(ChessBoard.start()));
		assertTrue(ChessEngine.evaluate(ChessBoard.fromFen("4k3/8/8/8/8/8/8/3QK3 w - - 0 1")) > 800);
	}
}
