package com.vvvlg.fairtrade.client.fish;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.ChessBoard;
import com.vvvlg.fairtrade.core.ChessEngine;
import com.vvvlg.fairtrade.network.ChessMovePayload;
import com.vvvlg.fairtrade.network.ChessPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvents;

/**
 * A game of chess against the Stalefish. The player is white, at the bottom. A click picks a piece and shows where it
 * may go; a click there sends the move (a pawn that reaches the end becomes a queen). The server checks the move and
 * answers with the fish's; the fish's words and how it sees the game are on the right. The pieces are drawn here, pixel
 * by pixel from the masks below: nothing is copied from anywhere.
 */
public class ChessScreen extends Screen {
	private static final int CELL = 24;
	private static final int BOARD = CELL * 8;
	private static final int PANEL = 160;
	private static final long SLIDE_MS = 320;
	/** A move the server never answered is taken back after this long, so the board can't hang. */
	private static final long WAIT_MS = 5000;
	/** What a pawn may become, top to bottom in the chooser. */
	private static final int[] PROMOTIONS = {ChessBoard.QUEEN, ChessBoard.KNIGHT, ChessBoard.ROOK, ChessBoard.BISHOP};
	/** The fish of the screen closed last, and when: an update already on its way doesn't open it again. */
	private static net.minecraft.core.BlockPos closedFish;
	private static long closedAt;
	/** How long a face talks after a new line, and how often it blinks. */
	private static final long TALK_MS = 1400;
	private static final long BLINK_EVERY_MS = 3300;
	private static final int LIGHT = 0xFFE9DBB8;
	private static final int DARK = 0xFF8E6B4C;
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFAAAAAA;
	private static final int GOLD = 0xFFFFC94A;

	/** Each piece, 12 by 12, drawn twice as large; '#' is the piece, '.' nothing. */
	private static final String[][] MASKS = {
		{},
		{
			"............",
			"............",
			"............",
			".....##.....",
			"....####....",
			"....####....",
			".....##.....",
			"....####....",
			"....####....",
			"...######...",
			"..########..",
			"............"},
		{
			"............",
			".....##.....",
			"....####....",
			"...######...",
			"..###.####..",
			"..##..####..",
			".....####...",
			"....####....",
			"....####....",
			"...######...",
			"..########..",
			"............"},
		{
			".....##.....",
			"....####....",
			"...###.##...",
			"...##.###...",
			"...######...",
			"....####....",
			".....##.....",
			"....####....",
			".....##.....",
			"...######...",
			"..########..",
			"............"},
		{
			"............",
			"...#.##.#...",
			"...######...",
			"....####....",
			"....####....",
			"....####....",
			"....####....",
			"....####....",
			"...######...",
			"...######...",
			"..########..",
			"............"},
		{
			"............",
			"..#..##..#..",
			"..##.##.##..",
			"...######...",
			"...######...",
			"....####....",
			"....####....",
			"....####....",
			"...######...",
			"...######...",
			"..########..",
			"............"},
		{
			".....##.....",
			"....####....",
			".....##.....",
			"...######...",
			"..########..",
			"...######...",
			"....####....",
			"....####....",
			"....####....",
			"...######...",
			"..########..",
			"............"}};

	private ChessPayload data;
	private ChessBoard board;
	private int selected = -1;
	private List<Integer> targets = new ArrayList<>();
	/** Waiting for the fish's answer: no move may be sent till it comes. */
	private boolean waiting;
	private long waitingSince;
	/** A pawn's move to the last rank, waiting for the player to pick what it becomes; -1 with none. */
	private int promoteFrom = -1;
	private int promoteTo = -1;
	private Button resignButton;
	private Button drawButton;
	private Button againButton;
	/** The piece on its way: from, to, which piece, the one it takes, and when it set off. */
	private int slideFrom = -1;
	private int slideTo = -1;
	private int slidePiece;
	private int slideTaken;
	private long slideStart;
	/** When the fish, and the cat, last said something new: they talk for a moment after. */
	private long fishSpoke;
	private long catSpoke;

	public ChessScreen(ChessPayload data) {
		super(Component.translatable("fairtrade.chess.title"));
		this.data = data;
		this.board = board(data);
		this.fishSpoke = System.currentTimeMillis();
		this.catSpoke = this.fishSpoke;
	}

	private static ChessBoard board(ChessPayload data) {
		ChessBoard parsed = ChessBoard.parse(data.fen());
		return parsed != null ? parsed : ChessBoard.start();
	}

	/** Whether this screen shows the game at that fish. */
	public boolean shows(ChessPayload payload) {
		return payload.fish().equals(this.data.fish());
	}

	/** The game as the server sends it, after a move. */
	public void update(ChessPayload payload) {
		boolean moved = payload.lastMove() != this.data.lastMove() || !payload.fen().equals(this.data.fen());
		ChessBoard next = board(payload);
		// A move that follows from what is on the screen slides there; the player's own move already slid when clicked.
		int last = payload.lastMove();
		if (last >= 0 && !next.fen().equals(this.board.fen()) && this.board.legalMoves().contains(last) && this.board.play(last).fen().equals(next.fen())) {
			this.slide(this.board, last);
		}

		if (!payload.line().getString().equals(this.data.line().getString())) {
			this.fishSpoke = System.currentTimeMillis();
		}

		if (!payload.cat().getString().equals(this.data.cat().getString())) {
			this.catSpoke = System.currentTimeMillis();
		}

		this.data = payload;
		this.board = next;
		this.selected = -1;
		this.targets = new ArrayList<>();
		this.waiting = false;
		this.promoteFrom = -1;
		this.promoteTo = -1;
		if (moved) {
			Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WOOD_PLACE, 1.1F, 0.6F));
		}

		this.updateButtons();
	}

	public ChessBoard board() {
		return this.board;
	}

	public ChessPayload data() {
		return this.data;
	}

	/** A ginger cat plays the player's side: the board takes no clicks then. */
	public boolean catPlays() {
		return !this.data.cat().getString().isEmpty() && this.data.result() == ChessPayload.PLAYING;
	}

	@Override
	protected void init() {
		int left = this.boardLeft() + BOARD + 14;
		int top = this.boardTop();
		int half = (PANEL - 4) / 2;
		this.drawButton = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.chess.offer_draw"), button -> this.send(ChessMovePayload.OFFER_DRAW))
			.bounds(left, top + BOARD - 44, half, 20).build());
		this.resignButton = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.chess.resign"), button -> this.send(ChessMovePayload.RESIGN))
			.bounds(left + PANEL - half, top + BOARD - 44, half, 20).build());
		this.againButton = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.chess.again"), button -> this.send(ChessMovePayload.NEW_GAME))
			.bounds(left, top + BOARD - 44, PANEL, 20).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.chess.close"), button -> this.onClose())
			.bounds(left, top + BOARD - 20, PANEL, 20).build());
		this.updateButtons();
	}

	private void updateButtons() {
		if (this.resignButton == null) {
			return;
		}

		boolean over = this.data.result() != ChessPayload.PLAYING;
		this.resignButton.visible = !over;
		this.drawButton.visible = !over;
		this.againButton.visible = over && this.data.result() != ChessPayload.GONE;
	}

	private int boardLeft() {
		return (this.width - BOARD - 14 - PANEL) / 2;
	}

	private int boardTop() {
		return Math.max(20, (this.height - BOARD) / 2 - 4);
	}

	private void send(int move) {
		if (ClientPlatform.INSTANCE.canSend(ChessMovePayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new ChessMovePayload(this.data.fish(), move));
		}
	}

	/** Plays a move as clicks do: picks the piece on {@code from}, then the square {@code to}. Public for tests. */
	public boolean play(int from, int to) {
		this.click(from);
		boolean sent = this.click(to);
		if (!sent && this.promoteTo >= 0) {
			// The queen stands on the square itself in the chooser.
			sent = this.click(to);
		}

		return sent;
	}

	/** Whether the chooser of what a pawn becomes is up; for tests. */
	public boolean promoting() {
		return this.promoteTo >= 0;
	}

	/** A click on a square: picks a piece of the player's, or moves the one picked there. Whether a move was sent. */
	public boolean click(int square) {
		if (this.waiting || this.catPlays() || this.data.result() != ChessPayload.PLAYING || !this.board.whiteToMove()) {
			return false;
		}

		if (this.promoteTo >= 0) {
			// The chooser is up: a piece in it makes the move, any other square puts the pawn back.
			int piece = this.promotionAt(square);
			int from = this.promoteFrom;
			int to = this.promoteTo;
			this.promoteFrom = -1;
			this.promoteTo = -1;
			this.selected = -1;
			this.targets = new ArrayList<>();
			return piece > 0 && this.sendMove(ChessBoard.move(from, to, piece));
		}

		if (this.selected >= 0 && this.targets.contains(square)) {
			if (Math.abs(this.board.at(this.selected)) == ChessBoard.PAWN && ChessBoard.rank(square) == 7) {
				this.promoteFrom = this.selected;
				this.promoteTo = square;
				return false;
			}

			if (this.sendMove(ChessBoard.move(this.selected, square, 0))) {
				return true;
			}
		}

		this.selected = -1;
		this.targets = new ArrayList<>();
		if (this.board.at(square) > 0) {
			this.selected = square;
			for (int move : this.board.legalMoves()) {
				if (ChessBoard.from(move) == square) {
					this.targets.add(ChessBoard.to(move));
				}
			}
		}

		return false;
	}

	/** Sends a move if the rules allow it and shows it at once; the server's answer brings the fish's (or puts it back). */
	private boolean sendMove(int move) {
		if (!this.board.legalMoves().contains(move)) {
			return false;
		}

		this.send(move);
		this.slide(this.board, move);
		this.board = this.board.play(move);
		this.waiting = true;
		this.waitingSince = System.currentTimeMillis();
		this.selected = -1;
		this.targets = new ArrayList<>();
		return true;
	}

	/** The piece the chooser offers on a square; 0 off it. */
	private int promotionAt(int square) {
		if (square < 0 || ChessBoard.file(square) != ChessBoard.file(this.promoteTo)) {
			return 0;
		}

		int i = 7 - ChessBoard.rank(square);
		return i < PROMOTIONS.length ? PROMOTIONS[i] : 0;
	}

	/** The fish of this screen hears it is closed, so its updates stop till the player opens it again. */
	@Override
	public void removed() {
		this.send(ChessMovePayload.CLOSED);
		closedFish = this.data.fish();
		closedAt = System.currentTimeMillis();
		super.removed();
	}

	/** The screen of that fish was closed a moment ago: an update that crossed the closing doesn't open it again. */
	public static boolean justClosed(net.minecraft.core.BlockPos fish) {
		return fish.equals(closedFish) && System.currentTimeMillis() - closedAt < 400;
	}

	/** Starts a piece sliding: the move as played from {@code before}. */
	private void slide(ChessBoard before, int move) {
		this.slideFrom = ChessBoard.from(move);
		this.slideTo = ChessBoard.to(move);
		this.slidePiece = before.at(this.slideFrom);
		this.slideTaken = before.at(this.slideTo);
		this.slideStart = System.currentTimeMillis();
	}

	/** How far the sliding piece is, 0 to 1; 1 with none on its way. */
	private double slid() {
		if (this.slideFrom < 0) {
			return 1.0;
		}

		double t = (System.currentTimeMillis() - this.slideStart) / (double) SLIDE_MS;
		if (t >= 1.0) {
			this.slideFrom = -1;
			return 1.0;
		}

		return t;
	}

	/** Whether a piece is still sliding; for tests. */
	public boolean sliding() {
		return this.slid() < 1.0;
	}

	private int squareAt(double x, double y) {
		int file = (int) Math.floor((x - this.boardLeft()) / CELL);
		int row = (int) Math.floor((y - this.boardTop()) / CELL);
		return file < 0 || file > 7 || row < 0 || row > 7 ? -1 : (7 - row) * 8 + file;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
			int square = this.squareAt(event.x(), event.y());
			if (square >= 0) {
				this.click(square);
				return true;
			}
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int left = this.boardLeft();
		int top = this.boardTop();
		if (this.waiting && System.currentTimeMillis() - this.waitingSince > WAIT_MS) {
			// No answer came: the board goes back to the game as the server last sent it.
			this.waiting = false;
			this.board = board(this.data);
		}

		graphics.centeredText(this.font, this.title, this.width / 2, top - 14, WHITE);
		graphics.fill(left - 3, top - 3, left + BOARD + 3, top + BOARD + 3, 0xFF3A2618);
		int last = this.data.lastMove();
		int king = this.board.inCheck() ? this.board.king(this.board.whiteToMove()) : -1;
		int hovered = this.squareAt(mouseX, mouseY);
		double slid = this.slid();
		for (int square = 0; square < 64; square++) {
			int x = left + ChessBoard.file(square) * CELL;
			int y = top + (7 - ChessBoard.rank(square)) * CELL;
			boolean light = (ChessBoard.file(square) + ChessBoard.rank(square)) % 2 == 1;
			graphics.fill(x, y, x + CELL, y + CELL, light ? LIGHT : DARK);
			if (last >= 0 && (square == ChessBoard.from(last) || square == ChessBoard.to(last))) {
				graphics.fill(x, y, x + CELL, y + CELL, 0x66F2D15A);
			}

			if (square == king) {
				graphics.fill(x, y, x + CELL, y + CELL, 0x99D23C2C);
			}

			if (square == this.selected) {
				graphics.fill(x, y, x + CELL, y + CELL, 0x8857B65A);
			} else if (square == hovered && this.board.at(square) > 0 && !this.waiting && !this.catPlays()) {
				graphics.fill(x, y, x + CELL, y + CELL, 0x33FFFFFF);
			}

			if (slid < 1.0 && square == this.slideTo) {
				// The piece taken stays till the one taking it is nearly there.
				if (slid < 0.7) {
					this.piece(graphics, this.slideTaken, x, y);
				}
			} else {
				this.piece(graphics, this.board.at(square), x, y);
			}

			if (this.targets.contains(square)) {
				int c = CELL / 2;
				int r = this.board.at(square) != 0 ? 10 : 3;
				graphics.fill(x + c - r, y + c - r, x + c + r, y + c + r, this.board.at(square) != 0 ? 0x55D23C2C : 0x8857B65A);
			}
		}

		if (slid < 1.0) {
			// Eased along the way, lifted a little in the middle, as a hand moves a piece.
			double e = slid * slid * (3.0 - 2.0 * slid);
			int fx = left + ChessBoard.file(this.slideFrom) * CELL;
			int fy = top + (7 - ChessBoard.rank(this.slideFrom)) * CELL;
			int tx = left + ChessBoard.file(this.slideTo) * CELL;
			int ty = top + (7 - ChessBoard.rank(this.slideTo)) * CELL;
			int lift = (int) Math.round(Math.sin(Math.PI * slid) * 4.0);
			this.piece(graphics, this.slidePiece, (int) Math.round(fx + (tx - fx) * e), (int) Math.round(fy + (ty - fy) * e) - lift);
		}

		if (this.promoteTo >= 0) {
			// What the pawn may become, down from the square it goes to.
			graphics.fill(left, top, left + BOARD, top + BOARD, 0x88000000);
			int file = ChessBoard.file(this.promoteTo);
			for (int i = 0; i < PROMOTIONS.length; i++) {
				int x = left + file * CELL;
				int y = top + i * CELL;
				graphics.fill(x, y, x + CELL, y + CELL, hovered == (7 - i) * 8 + file ? 0xFFFFF4CC : LIGHT);
				this.piece(graphics, PROMOTIONS[i], x, y);
			}
		}

		// The files and ranks along the board's edge.
		for (int i = 0; i < 8; i++) {
			graphics.text(this.font, String.valueOf((char) ('a' + i)), left + i * CELL + CELL / 2 - 2, top + BOARD + 5, GRAY, false);
			graphics.text(this.font, String.valueOf((char) ('1' + i)), left - 11, top + (7 - i) * CELL + CELL / 2 - 4, GRAY, false);
		}

		this.panel(graphics, left + BOARD + 14, top);
	}

	/** The fish's side: its name, what it says, how it sees the game, whose move it is. */
	private void panel(GuiGraphicsExtractor graphics, int x, int top) {
		long now = System.currentTimeMillis();
		int face = Portraits.SIZE * Portraits.SCALE;
		int textX = x + face + 6;
		int textWidth = PANEL - face - 6;
		Portraits.fish(graphics, x, top, talking(now, this.fishSpoke), blinking(now, 0));
		graphics.text(this.font, Component.translatable("fairtrade.chess.fish"), textX, top + 1, GOLD);
		int y = top + 13;
		for (var line : this.font.split(this.data.line().copy().withStyle(Style.EMPTY.withItalic(true)), textWidth)) {
			graphics.text(this.font, line, textX, y, WHITE);
			y += 10;
		}

		y = Math.max(y, top + face) + 6;
		if (!this.data.cat().getString().isEmpty()) {
			int catTop = y;
			Portraits.cat(graphics, x, catTop, talking(now, this.catSpoke), blinking(now, 1700));
			for (var line : this.font.split(this.data.cat(), textWidth)) {
				graphics.text(this.font, line, textX, y + 1, 0xFFFFB060);
				y += 10;
			}

			y = Math.max(y, catTop + face) + 6;
		}

		int eval = this.data.eval();
		String number = Math.abs(eval) >= ChessEngine.MATE - 100 ? (eval > 0 ? "+M" : "-M") : String.format(Locale.ROOT, "%+.1f", eval / 100.0);
		graphics.text(this.font, Component.translatable("fairtrade.chess.eval", number), x, y, GRAY);
		y += 12;
		// The bar: white's share of the game as the fish sees it.
		double share = 0.5 + Math.max(-0.5, Math.min(0.5, eval / 1200.0));
		graphics.fill(x, y, x + PANEL, y + 6, 0xFF2A2420);
		graphics.fill(x, y, x + (int) Math.round(PANEL * share), y + 6, 0xFFF4EEDC);
		y += 14;
		Component status = switch (this.data.result()) {
			case ChessPayload.WON -> Component.translatable(this.data.cat().getString().isEmpty() ? "fairtrade.chess.won" : "fairtrade.chess.cat_won");
			case ChessPayload.LOST -> Component.translatable("fairtrade.chess.lost");
			case ChessPayload.DRAWN -> Component.translatable("fairtrade.chess.drawn");
			case ChessPayload.GONE -> Component.translatable("fairtrade.chess.gone");
			default -> Component.translatable(this.catPlays() ? "fairtrade.chess.cat" : this.waiting || !this.board.whiteToMove() ? "fairtrade.chess.thinking" : "fairtrade.chess.your_move");
		};
		int color = this.data.result() == ChessPayload.WON ? 0xFF55FF55 : this.data.result() == ChessPayload.LOST ? 0xFFFF5555 : WHITE;
		graphics.text(this.font, status, x, y, color);
		if (this.data.result() == ChessPayload.PLAYING && !this.catPlays()) {
			graphics.text(this.font, Component.translatable("fairtrade.chess.hint"), x, y + 12, GRAY);
		}
	}

	/** A face talks for a moment after a new line: its mouth opens and shuts. */
	private static boolean talking(long now, long spoke) {
		return now - spoke < TALK_MS && (now - spoke) / 130 % 2 == 0;
	}

	/** A face blinks now and then; {@code offset} keeps two faces from blinking together. */
	private static boolean blinking(long now, long offset) {
		return (now + offset) % BLINK_EVERY_MS < 140;
	}

	/** Draws a piece from its mask: its outline a pixel wider all round, then the piece. */
	private void piece(GuiGraphicsExtractor graphics, int piece, int x, int y) {
		if (piece == 0) {
			return;
		}

		String[] mask = MASKS[Math.abs(piece)];
		boolean white = piece > 0;
		int body = white ? 0xFFF7F1E1 : 0xFF2B2420;
		int edge = white ? 0xFF3B2A1E : 0xFFD9C9A8;
		for (int pass = 0; pass < 2; pass++) {
			for (int row = 0; row < mask.length; row++) {
				String line = mask[row];
				int start = -1;
				for (int col = 0; col <= line.length(); col++) {
					boolean set = col < line.length() && line.charAt(col) == '#';
					if (set && start < 0) {
						start = col;
					} else if (!set && start >= 0) {
						int x0 = x + start * 2;
						int x1 = x + col * 2;
						int y0 = y + row * 2;
						if (pass == 0) {
							graphics.fill(x0 - 1, y0 - 1, x1 + 1, y0 + 3, edge);
						} else {
							graphics.fill(x0, y0, x1, y0 + 2, body);
						}

						start = -1;
					}
				}
			}
		}
	}
}
