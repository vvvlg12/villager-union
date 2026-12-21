package com.vvvlg.fairtrade.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

/**
 * A chess position, with the full rules: castling, taking en passant, promotion, check, mate and stalemate. It never
 * changes: {@link #play} gives the position after a move. Squares are 0 to 63, a1 = 0, h1 = 7, a8 = 56; a piece is a
 * number, positive for white and negative for black ({@link #PAWN} to {@link #KING}).
 * <p>
 * A move is one int: the square it is from, the square it is to times 64, and the piece a pawn becomes times 4096 (0 for
 * none). Pure: the Stalefish plays it on the server, the screen shows it on the client, and the tests count its moves.
 */
public final class ChessBoard {
	public static final int PAWN = 1;
	public static final int KNIGHT = 2;
	public static final int BISHOP = 3;
	public static final int ROOK = 4;
	public static final int QUEEN = 5;
	public static final int KING = 6;
	public static final String START = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

	private static final int WHITE_SHORT = 1;
	private static final int WHITE_LONG = 2;
	private static final int BLACK_SHORT = 4;
	private static final int BLACK_LONG = 8;
	private static final int[][] KNIGHT_STEPS = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
	private static final int[][] KING_STEPS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
	private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
	private static final int[][] LINES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
	private static final String LETTERS = " pnbrqk";

	/** How a game stands. */
	public enum Status {
		PLAYING, CHECKMATE, STALEMATE, FIFTY_MOVES, NO_MATERIAL;

		public boolean over() {
			return this != PLAYING;
		}
	}

	private final int[] squares;
	private final boolean whiteToMove;
	private final int castling;
	/** The square a pawn may take en passant onto, or -1. */
	private final int passant;
	private final int halfMoves;
	private final int fullMoves;

	private ChessBoard(int[] squares, boolean whiteToMove, int castling, int passant, int halfMoves, int fullMoves) {
		this.squares = squares;
		this.whiteToMove = whiteToMove;
		this.castling = castling;
		this.passant = passant;
		this.halfMoves = halfMoves;
		this.fullMoves = fullMoves;
	}

	public static ChessBoard start() {
		return fromFen(START);
	}

	// ---- Moves as numbers ------------------------------------------------------------------------------------------------

	public static int move(int from, int to, int promotion) {
		return from | to << 6 | promotion << 12;
	}

	public static int from(int move) {
		return move & 63;
	}

	public static int to(int move) {
		return move >> 6 & 63;
	}

	public static int promotion(int move) {
		return move >> 12 & 7;
	}

	public static int file(int square) {
		return square & 7;
	}

	public static int rank(int square) {
		return square >> 3;
	}

	public static String squareName(int square) {
		return "" + (char) ('a' + file(square)) + (char) ('1' + rank(square));
	}

	/** A move as "e2e4", or "e7e8q" for a promotion. */
	public static String uci(int move) {
		int promotion = promotion(move);
		return squareName(from(move)) + squareName(to(move)) + (promotion == 0 ? "" : String.valueOf(LETTERS.charAt(promotion)));
	}

	/** The legal move written as "e2e4" ("e7e8q" for a promotion) in this position, or -1. */
	public int parseUci(String text) {
		for (int move : this.legalMoves()) {
			if (uci(move).equals(text.trim().toLowerCase(Locale.ROOT))) {
				return move;
			}
		}

		return -1;
	}

	// ---- What is where ---------------------------------------------------------------------------------------------------

	public int at(int square) {
		return this.squares[square];
	}

	public boolean whiteToMove() {
		return this.whiteToMove;
	}

	public int halfMoves() {
		return this.halfMoves;
	}

	public int fullMoves() {
		return this.fullMoves;
	}

	/** The square of the king of a side, or -1 if it has none (only in odd test positions). */
	public int king(boolean white) {
		int king = white ? KING : -KING;
		for (int square = 0; square < 64; square++) {
			if (this.squares[square] == king) {
				return square;
			}
		}

		return -1;
	}

	/** Whether the side to move is in check. */
	public boolean inCheck() {
		int king = this.king(this.whiteToMove);
		return king >= 0 && this.attacked(king, !this.whiteToMove);
	}

	/** Whether a side attacks a square. */
	public boolean attacked(int square, boolean byWhite) {
		int sign = byWhite ? 1 : -1;
		int file = file(square);
		int rank = rank(square);
		// A pawn attacks forward diagonally: a white one from a rank below.
		int pawnRank = rank - sign;
		for (int df = -1; df <= 1; df += 2) {
			if (this.piece(file + df, pawnRank) == sign * PAWN) {
				return true;
			}
		}

		for (int[] step : KNIGHT_STEPS) {
			if (this.piece(file + step[0], rank + step[1]) == sign * KNIGHT) {
				return true;
			}
		}

		for (int[] step : KING_STEPS) {
			if (this.piece(file + step[0], rank + step[1]) == sign * KING) {
				return true;
			}
		}

		return this.slides(file, rank, DIAGONALS, sign * BISHOP, sign * QUEEN) || this.slides(file, rank, LINES, sign * ROOK, sign * QUEEN);
	}

	private boolean slides(int file, int rank, int[][] directions, int piece, int queen) {
		for (int[] direction : directions) {
			int f = file + direction[0];
			int r = rank + direction[1];
			while (f >= 0 && f < 8 && r >= 0 && r < 8) {
				int found = this.squares[r * 8 + f];
				if (found != 0) {
					if (found == piece || found == queen) {
						return true;
					}

					break;
				}

				f += direction[0];
				r += direction[1];
			}
		}

		return false;
	}

	/** The piece on a file and rank, 0 off the board too. */
	private int piece(int file, int rank) {
		return file < 0 || file > 7 || rank < 0 || rank > 7 ? 0 : this.squares[rank * 8 + file];
	}

	// ---- Moves -----------------------------------------------------------------------------------------------------------

	/** The legal moves of the side to move. */
	public List<Integer> legalMoves() {
		List<Integer> legal = new ArrayList<>();
		for (int move : this.pseudoMoves(false)) {
			ChessBoard after = this.play(move);
			int king = after.king(this.whiteToMove);
			if (king < 0 || !after.attacked(king, !this.whiteToMove)) {
				legal.add(move);
			}
		}

		return legal;
	}

	/** The legal moves that take a piece or make a queen: what the engine looks at once its depth is spent. */
	public List<Integer> legalCaptures() {
		List<Integer> legal = new ArrayList<>();
		for (int move : this.pseudoMoves(true)) {
			ChessBoard after = this.play(move);
			int king = after.king(this.whiteToMove);
			if (king < 0 || !after.attacked(king, !this.whiteToMove)) {
				legal.add(move);
			}
		}

		return legal;
	}

	/** Whether a move takes a piece (en passant too). */
	public boolean captures(int move) {
		int to = to(move);
		return this.squares[to] != 0 || Math.abs(this.squares[from(move)]) == PAWN && to == this.passant && file(from(move)) != file(to);
	}

	/** Moves by the rules of each piece, the king maybe left in check; {@code loud}: only captures and promotions. */
	private List<Integer> pseudoMoves(boolean loud) {
		List<Integer> moves = new ArrayList<>(48);
		int sign = this.whiteToMove ? 1 : -1;
		for (int square = 0; square < 64; square++) {
			int piece = this.squares[square] * sign;
			if (piece <= 0) {
				continue;
			}

			int file = file(square);
			int rank = rank(square);
			switch (piece) {
				case PAWN -> this.pawnMoves(moves, square, file, rank, sign, loud);
				case KNIGHT -> this.steps(moves, square, file, rank, KNIGHT_STEPS, sign, loud);
				case BISHOP -> this.rays(moves, square, file, rank, DIAGONALS, sign, loud);
				case ROOK -> this.rays(moves, square, file, rank, LINES, sign, loud);
				case QUEEN -> {
					this.rays(moves, square, file, rank, DIAGONALS, sign, loud);
					this.rays(moves, square, file, rank, LINES, sign, loud);
				}
				case KING -> {
					this.steps(moves, square, file, rank, KING_STEPS, sign, loud);
					if (!loud) {
						this.castles(moves, square, sign);
					}
				}
				default -> {
				}
			}
		}

		return moves;
	}

	private void pawnMoves(List<Integer> moves, int square, int file, int rank, int sign, boolean loud) {
		int last = sign > 0 ? 7 : 0;
		int home = sign > 0 ? 1 : 6;
		int ahead = rank + sign;
		if (ahead < 0 || ahead > 7) {
			return;
		}

		int one = ahead * 8 + file;
		if (this.squares[one] == 0) {
			if (ahead == last) {
				promotions(moves, square, one);
			} else if (!loud) {
				moves.add(move(square, one, 0));
				int two = (rank + 2 * sign) * 8 + file;
				if (rank == home && this.squares[two] == 0) {
					moves.add(move(square, two, 0));
				}
			}
		}

		for (int df = -1; df <= 1; df += 2) {
			int f = file + df;
			if (f < 0 || f > 7) {
				continue;
			}

			int target = ahead * 8 + f;
			if (this.squares[target] * sign < 0) {
				if (ahead == last) {
					promotions(moves, square, target);
				} else {
					moves.add(move(square, target, 0));
				}
			} else if (target == this.passant) {
				moves.add(move(square, target, 0));
			}
		}
	}

	private static void promotions(List<Integer> moves, int from, int to) {
		for (int piece = QUEEN; piece >= KNIGHT; piece--) {
			moves.add(move(from, to, piece));
		}
	}

	private void steps(List<Integer> moves, int square, int file, int rank, int[][] steps, int sign, boolean loud) {
		for (int[] step : steps) {
			int f = file + step[0];
			int r = rank + step[1];
			if (f < 0 || f > 7 || r < 0 || r > 7) {
				continue;
			}

			int target = this.squares[r * 8 + f] * sign;
			if (target < 0 || target == 0 && !loud) {
				moves.add(move(square, r * 8 + f, 0));
			}
		}
	}

	private void rays(List<Integer> moves, int square, int file, int rank, int[][] directions, int sign, boolean loud) {
		for (int[] direction : directions) {
			int f = file + direction[0];
			int r = rank + direction[1];
			while (f >= 0 && f < 8 && r >= 0 && r < 8) {
				int target = this.squares[r * 8 + f] * sign;
				if (target > 0) {
					break;
				}

				if (target < 0 || !loud) {
					moves.add(move(square, r * 8 + f, 0));
				}

				if (target < 0) {
					break;
				}

				f += direction[0];
				r += direction[1];
			}
		}
	}

	private void castles(List<Integer> moves, int square, int sign) {
		boolean white = sign > 0;
		int home = white ? 4 : 60;
		if (square != home || this.attacked(home, !white)) {
			return;
		}

		int shortRight = white ? WHITE_SHORT : BLACK_SHORT;
		int longRight = white ? WHITE_LONG : BLACK_LONG;
		if ((this.castling & shortRight) != 0 && this.squares[home + 3] == sign * ROOK && this.squares[home + 1] == 0 && this.squares[home + 2] == 0
			&& !this.attacked(home + 1, !white) && !this.attacked(home + 2, !white)) {
			moves.add(move(home, home + 2, 0));
		}

		if ((this.castling & longRight) != 0 && this.squares[home - 4] == sign * ROOK && this.squares[home - 1] == 0 && this.squares[home - 2] == 0
			&& this.squares[home - 3] == 0 && !this.attacked(home - 1, !white) && !this.attacked(home - 2, !white)) {
			moves.add(move(home, home - 2, 0));
		}
	}

	/** The position after a move (one of {@link #legalMoves}; another gives nonsense). */
	public ChessBoard play(int move) {
		int[] next = Arrays.copyOf(this.squares, 64);
		int from = from(move);
		int to = to(move);
		int piece = next[from];
		int sign = piece > 0 ? 1 : -1;
		int kind = Math.abs(piece);
		boolean capture = next[to] != 0;
		if (kind == PAWN && to == this.passant && file(from) != file(to) && next[to] == 0) {
			// En passant: the pawn taken is beside, on the rank the mover left.
			next[to - 8 * sign] = 0;
			capture = true;
		}

		next[to] = promotion(move) != 0 ? sign * promotion(move) : piece;
		next[from] = 0;
		if (kind == KING && Math.abs(to - from) == 2) {
			// Castling: the rook jumps over the king.
			int rookFrom = to > from ? from + 3 : from - 4;
			int rookTo = to > from ? from + 1 : from - 1;
			next[rookTo] = next[rookFrom];
			next[rookFrom] = 0;
		}

		int rights = this.castling & lost(from) & lost(to);
		int passant = kind == PAWN && Math.abs(to - from) == 16 ? (from + to) / 2 : -1;
		int half = kind == PAWN || capture ? 0 : this.halfMoves + 1;
		return new ChessBoard(next, !this.whiteToMove, rights, passant, half, this.whiteToMove ? this.fullMoves : this.fullMoves + 1);
	}

	/** The castling rights left when a piece leaves or lands on a square (a king's or a rook's home). */
	private static int lost(int square) {
		return switch (square) {
			case 0 -> ~WHITE_LONG;
			case 7 -> ~WHITE_SHORT;
			case 4 -> ~(WHITE_SHORT | WHITE_LONG);
			case 56 -> ~BLACK_LONG;
			case 63 -> ~BLACK_SHORT;
			case 60 -> ~(BLACK_SHORT | BLACK_LONG);
			default -> ~0;
		};
	}

	/** How the game stands in this position (repetition is the game's to count, see {@link #key}). */
	public Status status() {
		if (this.legalMoves().isEmpty()) {
			return this.inCheck() ? Status.CHECKMATE : Status.STALEMATE;
		}

		if (this.halfMoves >= 100) {
			return Status.FIFTY_MOVES;
		}

		return this.noMaterial() ? Status.NO_MATERIAL : Status.PLAYING;
	}

	/** Neither side can mate: kings alone, or a king and one bishop or knight against a king. */
	private boolean noMaterial() {
		int minors = 0;
		for (int piece : this.squares) {
			int kind = Math.abs(piece);
			if (kind == PAWN || kind == ROOK || kind == QUEEN) {
				return false;
			}

			if (kind == BISHOP || kind == KNIGHT) {
				minors++;
			}
		}

		return minors <= 1;
	}

	// ---- Text ------------------------------------------------------------------------------------------------------------

	/** The position as FEN, or null if the text is no position. */
	public static @Nullable ChessBoard parse(String fen) {
		try {
			return fromFen(fen);
		} catch (RuntimeException e) {
			return null;
		}
	}

	public static ChessBoard fromFen(String fen) {
		String[] parts = fen.trim().split("\\s+");
		int[] squares = new int[64];
		String[] ranks = parts[0].split("/");
		if (ranks.length != 8) {
			throw new IllegalArgumentException("not 8 ranks: " + fen);
		}

		for (int i = 0; i < 8; i++) {
			int rank = 7 - i;
			int file = 0;
			for (char c : ranks[i].toCharArray()) {
				if (Character.isDigit(c)) {
					file += c - '0';
				} else {
					int kind = LETTERS.indexOf(Character.toLowerCase(c));
					if (kind <= 0 || file > 7) {
						throw new IllegalArgumentException("bad piece " + c + ": " + fen);
					}

					squares[rank * 8 + file++] = Character.isUpperCase(c) ? kind : -kind;
				}
			}

			if (file != 8) {
				throw new IllegalArgumentException("a rank of " + file + " squares: " + fen);
			}
		}

		boolean white = parts.length < 2 || parts[1].equals("w");
		int castling = 0;
		if (parts.length > 2) {
			castling |= parts[2].contains("K") ? WHITE_SHORT : 0;
			castling |= parts[2].contains("Q") ? WHITE_LONG : 0;
			castling |= parts[2].contains("k") ? BLACK_SHORT : 0;
			castling |= parts[2].contains("q") ? BLACK_LONG : 0;
		}

		int passant = parts.length > 3 && !parts[3].equals("-") ? (parts[3].charAt(1) - '1') * 8 + parts[3].charAt(0) - 'a' : -1;
		int half = parts.length > 4 ? Integer.parseInt(parts[4]) : 0;
		int full = parts.length > 5 ? Integer.parseInt(parts[5]) : 1;
		return new ChessBoard(squares, white, castling, passant, half, Math.max(1, full));
	}

	public String fen() {
		return this.key() + " " + this.halfMoves + " " + this.fullMoves;
	}

	/** The position without the move counters: the same key, the same position, for counting repetitions. */
	public String key() {
		StringBuilder text = new StringBuilder();
		for (int rank = 7; rank >= 0; rank--) {
			int empty = 0;
			for (int file = 0; file < 8; file++) {
				int piece = this.squares[rank * 8 + file];
				if (piece == 0) {
					empty++;
					continue;
				}

				if (empty > 0) {
					text.append(empty);
					empty = 0;
				}

				char letter = LETTERS.charAt(Math.abs(piece));
				text.append(piece > 0 ? Character.toUpperCase(letter) : letter);
			}

			if (empty > 0) {
				text.append(empty);
			}

			if (rank > 0) {
				text.append('/');
			}
		}

		text.append(this.whiteToMove ? " w " : " b ");
		String rights = ((this.castling & WHITE_SHORT) != 0 ? "K" : "") + ((this.castling & WHITE_LONG) != 0 ? "Q" : "")
			+ ((this.castling & BLACK_SHORT) != 0 ? "k" : "") + ((this.castling & BLACK_LONG) != 0 ? "q" : "");
		text.append(rights.isEmpty() ? "-" : rights).append(' ');
		text.append(this.passant < 0 ? "-" : squareName(this.passant));
		return text.toString();
	}

	@Override
	public String toString() {
		return this.fen();
	}
}
