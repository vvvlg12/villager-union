package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * The Stalefish's own little chess engine: it looks a few moves ahead (the depth), then goes on with captures only until
 * the position is quiet, and weighs material and where the pieces stand. A dried fish is no grandmaster: among its moves
 * no more than {@code sloppiness} worse than its best it picks one at random, so it can be beaten.
 */
public final class ChessEngine {
	/** A mate, less the plies it takes (a quicker mate is worth more). */
	public static final int MATE = 100_000;
	private static final int[] VALUE = {0, 100, 320, 330, 500, 900, 0};
	private static final int QUIET_DEPTH = 6;

	// Where a piece likes to stand, white's view from a1 (index 0) to h8 (63); black's is mirrored.
	private static final int[] PAWN_TABLE = {
		0, 0, 0, 0, 0, 0, 0, 0,
		5, 10, 10, -20, -20, 10, 10, 5,
		5, -5, -10, 0, 0, -10, -5, 5,
		0, 0, 0, 20, 20, 0, 0, 0,
		5, 5, 10, 25, 25, 10, 5, 5,
		10, 10, 20, 30, 30, 20, 10, 10,
		50, 50, 50, 50, 50, 50, 50, 50,
		0, 0, 0, 0, 0, 0, 0, 0};
	private static final int[] KNIGHT_TABLE = {
		-50, -40, -30, -30, -30, -30, -40, -50,
		-40, -20, 0, 5, 5, 0, -20, -40,
		-30, 5, 10, 15, 15, 10, 5, -30,
		-30, 0, 15, 20, 20, 15, 0, -30,
		-30, 5, 15, 20, 20, 15, 5, -30,
		-30, 0, 10, 15, 15, 10, 0, -30,
		-40, -20, 0, 0, 0, 0, -20, -40,
		-50, -40, -30, -30, -30, -30, -40, -50};
	private static final int[] BISHOP_TABLE = {
		-20, -10, -10, -10, -10, -10, -10, -20,
		-10, 5, 0, 0, 0, 0, 5, -10,
		-10, 10, 10, 10, 10, 10, 10, -10,
		-10, 0, 10, 10, 10, 10, 0, -10,
		-10, 5, 5, 10, 10, 5, 5, -10,
		-10, 0, 5, 10, 10, 5, 0, -10,
		-10, 0, 0, 0, 0, 0, 0, -10,
		-20, -10, -10, -10, -10, -10, -10, -20};
	private static final int[] ROOK_TABLE = {
		0, 0, 0, 5, 5, 0, 0, 0,
		-5, 0, 0, 0, 0, 0, 0, -5,
		-5, 0, 0, 0, 0, 0, 0, -5,
		-5, 0, 0, 0, 0, 0, 0, -5,
		-5, 0, 0, 0, 0, 0, 0, -5,
		-5, 0, 0, 0, 0, 0, 0, -5,
		5, 10, 10, 10, 10, 10, 10, 5,
		0, 0, 0, 0, 0, 0, 0, 0};
	private static final int[] QUEEN_TABLE = {
		-20, -10, -10, -5, -5, -10, -10, -20,
		-10, 0, 5, 0, 0, 0, 0, -10,
		-10, 5, 5, 5, 5, 5, 0, -10,
		0, 0, 5, 5, 5, 5, 0, -5,
		-5, 0, 5, 5, 5, 5, 0, -5,
		-10, 0, 5, 5, 5, 5, 0, -10,
		-10, 0, 0, 0, 0, 0, 0, -10,
		-20, -10, -10, -5, -5, -10, -10, -20};
	private static final int[] KING_TABLE = {
		20, 30, 10, 0, 0, 10, 30, 20,
		20, 20, 0, 0, 0, 0, 20, 20,
		-10, -20, -20, -20, -20, -20, -20, -10,
		-20, -30, -30, -40, -40, -30, -30, -20,
		-30, -40, -40, -50, -50, -40, -40, -30,
		-30, -40, -40, -50, -50, -40, -40, -30,
		-30, -40, -40, -50, -50, -40, -40, -30,
		-30, -40, -40, -50, -50, -40, -40, -30};
	private static final int[][] TABLES = {null, PAWN_TABLE, KNIGHT_TABLE, BISHOP_TABLE, ROOK_TABLE, QUEEN_TABLE, KING_TABLE};

	private ChessEngine() {
	}

	/** The engine's answer: its move (-1 with none) and how it sees the position after it, in pawns' hundredths for itself. */
	public record Choice(int move, int score) {
	}

	/**
	 * The move the side to move plays.
	 *
	 * @param depth      plies looked ahead, 1 to 4
	 * @param sloppiness the most hundredths of a pawn a move may be worse than the best and still be picked
	 */
	public static Choice choose(ChessBoard board, int depth, int sloppiness, Random random) {
		List<Integer> moves = ordered(board, board.legalMoves());
		if (moves.isEmpty()) {
			return new Choice(-1, board.inCheck() ? -MATE : 0);
		}

		int[] scores = new int[moves.size()];
		int best = -Integer.MAX_VALUE;
		for (int i = 0; i < moves.size(); i++) {
			scores[i] = -search(board.play(moves.get(i)), Math.max(1, depth) - 1, -MATE - 1, MATE + 1, 1);
			best = Math.max(best, scores[i]);
		}

		// A mate in sight is never let go of; else any move near enough to the best.
		int margin = best >= MATE - 100 ? 0 : Math.max(0, sloppiness);
		List<Integer> near = new ArrayList<>();
		for (int i = 0; i < moves.size(); i++) {
			if (scores[i] >= best - margin) {
				near.add(i);
			}
		}

		int pick = near.get(random.nextInt(near.size()));
		return new Choice(moves.get(pick), scores[pick]);
	}

	private static int search(ChessBoard board, int depth, int alpha, int beta, int ply) {
		if (depth <= 0) {
			return quiet(board, alpha, beta, QUIET_DEPTH);
		}

		List<Integer> moves = board.legalMoves();
		if (moves.isEmpty()) {
			return board.inCheck() ? -MATE + ply : 0;
		}

		if (board.halfMoves() >= 100) {
			return 0;
		}

		for (int move : ordered(board, moves)) {
			int score = -search(board.play(move), depth - 1, -beta, -alpha, ply + 1);
			if (score >= beta) {
				return score;
			}

			alpha = Math.max(alpha, score);
		}

		return alpha;
	}

	/** Captures only, until none is worth it: a piece left hanging at the end of the depth is seen. */
	private static int quiet(ChessBoard board, int alpha, int beta, int left) {
		int standing = evaluate(board);
		if (standing >= beta || left <= 0) {
			return standing;
		}

		alpha = Math.max(alpha, standing);
		for (int move : ordered(board, board.legalCaptures())) {
			int score = -quiet(board.play(move), -beta, -alpha, left - 1);
			if (score >= beta) {
				return score;
			}

			alpha = Math.max(alpha, score);
		}

		return alpha;
	}

	/** Captures of big pieces by small ones first, promotions too, the rest after. */
	private static List<Integer> ordered(ChessBoard board, List<Integer> moves) {
		List<Integer> sorted = new ArrayList<>(moves);
		sorted.sort(Comparator.comparingInt(move -> -guess(board, move)));
		return sorted;
	}

	private static int guess(ChessBoard board, int move) {
		int taken = Math.abs(board.at(ChessBoard.to(move)));
		int mover = Math.abs(board.at(ChessBoard.from(move)));
		int score = board.captures(move) ? 10 * VALUE[taken == 0 ? ChessBoard.PAWN : taken] - VALUE[mover] + 10_000 : 0;
		return score + VALUE[ChessBoard.promotion(move)] * 10;
	}

	/** The position for the side to move, in hundredths of a pawn: material, and where the pieces stand. */
	public static int evaluate(ChessBoard board) {
		int score = 0;
		for (int square = 0; square < 64; square++) {
			int piece = board.at(square);
			if (piece == 0) {
				continue;
			}

			int kind = Math.abs(piece);
			int index = piece > 0 ? square : (7 - ChessBoard.rank(square)) * 8 + ChessBoard.file(square);
			int value = VALUE[kind] + TABLES[kind][index];
			score += piece > 0 ? value : -value;
		}

		return board.whiteToMove() ? score : -score;
	}
}
