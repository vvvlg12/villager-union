package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ChessBoardTest {
	/** Counts the move paths of a depth: the standard check that a move generator follows every rule. */
	private static long perft(ChessBoard board, int depth) {
		if (depth == 0) {
			return 1;
		}

		long nodes = 0;
		for (int move : board.legalMoves()) {
			nodes += depth == 1 ? 1 : perft(board.play(move), depth - 1);
		}

		return nodes;
	}

	@Test
	void theStartingPosition() {
		ChessBoard board = ChessBoard.start();
		assertEquals(20, perft(board, 1));
		assertEquals(400, perft(board, 2));
		assertEquals(8902, perft(board, 3));
		assertEquals(197281, perft(board, 4));
	}

	@Test
	void castlingPinsAndPromotions() {
		// "Kiwipete": castling both ways, pins, en passant and promotions all at once.
		ChessBoard board = ChessBoard.fromFen("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1");
		assertEquals(48, perft(board, 1));
		assertEquals(2039, perft(board, 2));
		assertEquals(97862, perft(board, 3));
	}

	@Test
	void anEndgameWithEnPassantChecks() {
		ChessBoard board = ChessBoard.fromFen("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1");
		assertEquals(14, perft(board, 1));
		assertEquals(191, perft(board, 2));
		assertEquals(2812, perft(board, 3));
		assertEquals(43238, perft(board, 4));
	}

	@Test
	void promotionsIntoCheck() {
		ChessBoard board = ChessBoard.fromFen("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1");
		assertEquals(6, perft(board, 1));
		assertEquals(264, perft(board, 2));
		assertEquals(9467, perft(board, 3));
		ChessBoard other = ChessBoard.fromFen("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8");
		assertEquals(44, perft(other, 1));
		assertEquals(1486, perft(other, 2));
		assertEquals(62379, perft(other, 3));
	}

	@Test
	void foolsMateIsMate() {
		ChessBoard board = ChessBoard.start();
		for (String move : new String[] {"f2f3", "e7e5", "g2g4", "d8h4"}) {
			int parsed = board.parseUci(move);
			assertTrue(parsed >= 0, move);
			board = board.play(parsed);
		}

		assertTrue(board.inCheck());
		assertEquals(ChessBoard.Status.CHECKMATE, board.status());
	}

	@Test
	void stalemateAndBareKingsAreDraws() {
		assertEquals(ChessBoard.Status.STALEMATE, ChessBoard.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1").status());
		assertEquals(ChessBoard.Status.NO_MATERIAL, ChessBoard.fromFen("7k/8/6K1/8/8/8/8/2B5 b - - 0 1").status());
		assertEquals(ChessBoard.Status.FIFTY_MOVES, ChessBoard.fromFen("7k/8/6K1/8/8/8/8/2R5 b - - 100 80").status());
		assertEquals(ChessBoard.Status.PLAYING, ChessBoard.start().status());
	}

	@Test
	void castlingMovesTheRookAndLosesTheRight() {
		ChessBoard board = ChessBoard.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
		ChessBoard after = board.play(board.parseUci("e1g1"));
		assertEquals(ChessBoard.KING, after.at(6));
		assertEquals(ChessBoard.ROOK, after.at(5));
		assertEquals(0, after.at(7));
		assertEquals("r3k2r/8/8/8/8/8/8/R4RK1 b kq -", after.key());
		// Through an attacked square: no castling.
		ChessBoard attacked = ChessBoard.fromFen("r3k2r/8/8/8/8/8/5r2/R3K2R w KQkq - 0 1");
		assertEquals(-1, attacked.parseUci("e1g1"));
	}

	@Test
	void enPassantTakesThePawnBeside() {
		ChessBoard board = ChessBoard.fromFen("4k3/8/8/3pP3/8/8/8/4K3 w - d6 0 1");
		ChessBoard after = board.play(board.parseUci("e5d6"));
		assertEquals(ChessBoard.PAWN, after.at(43));
		assertEquals(0, after.at(35));
	}

	@Test
	void fenSurvivesARoundTrip() {
		String fen = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1";
		assertEquals(fen, ChessBoard.fromFen(fen).fen());
		assertEquals(ChessBoard.START, ChessBoard.start().fen());
		assertNull(ChessBoard.parse("nonsense"));
		assertNull(ChessBoard.parse("8/8/8 w - - 0 1"));
		assertNotNull(ChessBoard.parse("8/8/8/8/8/8/8/K6k w - - 0 1"));
		assertEquals("e7e8q", ChessBoard.uci(ChessBoard.move(52, 60, ChessBoard.QUEEN)));
		assertFalse(ChessBoard.start().inCheck());
	}
}
