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
	private static final int PANEL = 150;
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
	private Button resignButton;
	private Button againButton;

	public ChessScreen(ChessPayload data) {
		super(Component.translatable("fairtrade.chess.title"));
		this.data = data;
		this.board = board(data);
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
		this.data = payload;
		this.board = board(payload);
		this.selected = -1;
		this.targets = new ArrayList<>();
		this.waiting = false;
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
		this.resignButton = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.chess.resign"), button -> this.send(ChessMovePayload.RESIGN))
			.bounds(left, top + BOARD - 44, PANEL, 20).build());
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
		this.againButton.visible = over;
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
		return this.click(to);
	}

	/** A click on a square: picks a piece of the player's, or moves the one picked there. Whether a move was sent. */
	public boolean click(int square) {
		if (this.waiting || this.catPlays() || this.data.result() != ChessPayload.PLAYING || !this.board.whiteToMove()) {
			return false;
		}

		if (this.selected >= 0 && this.targets.contains(square)) {
			int promotion = Math.abs(this.board.at(this.selected)) == ChessBoard.PAWN && ChessBoard.rank(square) == 7 ? ChessBoard.QUEEN : 0;
			int move = ChessBoard.move(this.selected, square, promotion);
			if (this.board.legalMoves().contains(move)) {
				this.send(move);
				// Shown at once; the server's answer brings the fish's move (or puts it back if it was refused).
				this.board = this.board.play(move);
				this.waiting = true;
				this.selected = -1;
				this.targets = new ArrayList<>();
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
		graphics.centeredText(this.font, this.title, this.width / 2, top - 14, WHITE);
		graphics.fill(left - 3, top - 3, left + BOARD + 3, top + BOARD + 3, 0xFF3A2618);
		int last = this.data.lastMove();
		int king = this.board.inCheck() ? this.board.king(this.board.whiteToMove()) : -1;
		int hovered = this.squareAt(mouseX, mouseY);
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

			this.piece(graphics, this.board.at(square), x, y);
			if (this.targets.contains(square)) {
				int c = CELL / 2;
				int r = this.board.at(square) != 0 ? 10 : 3;
				graphics.fill(x + c - r, y + c - r, x + c + r, y + c + r, this.board.at(square) != 0 ? 0x55D23C2C : 0x8857B65A);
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
		graphics.text(this.font, Component.translatable("fairtrade.chess.fish"), x, top, GOLD);
		int y = top + 14;
		for (var line : this.font.split(this.data.line().copy().withStyle(Style.EMPTY.withItalic(true)), PANEL)) {
			graphics.text(this.font, line, x, y, WHITE);
			y += 10;
		}

		if (!this.data.cat().getString().isEmpty()) {
			y += 4;
			for (var line : this.font.split(this.data.cat(), PANEL)) {
				graphics.text(this.font, line, x, y, 0xFFFFB060);
				y += 10;
			}
		}

		y += 6;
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
			default -> Component.translatable(this.catPlays() ? "fairtrade.chess.cat" : this.waiting || !this.board.whiteToMove() ? "fairtrade.chess.thinking" : "fairtrade.chess.your_move");
		};
		int color = this.data.result() == ChessPayload.WON ? 0xFF55FF55 : this.data.result() == ChessPayload.LOST ? 0xFFFF5555 : WHITE;
		graphics.text(this.font, status, x, y, color);
		if (this.data.result() == ChessPayload.PLAYING && !this.catPlays()) {
			graphics.text(this.font, Component.translatable("fairtrade.chess.hint"), x, y + 12, GRAY);
		}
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
