package com.vvvlg.fairtrade.client.fish;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.ChessBoard;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;

/**
 * The pieces on a chess table, in 3D: each piece a few boxes (a base, a body, a head of its own), white's from a cream
 * colour and black's from a dark one, all on the table's palette (its white swatch, tinted). A square is an eighth of
 * the block; white sits to the south before the table is turned. The piece of the last move slides from its square to
 * the new one, lifted a little on the way, and the two squares are lit. Shared by every game version: it only writes
 * vertices.
 */
public final class ChessTable3D {
	public static final Identifier TEXTURE = FairTrade.id("textures/block/chess_table.png");
	/** The middle of the palette's white swatch (see tools/ChessTableModel.java). */
	private static final float U = 2.0F / 16.0F;
	private static final float V = 2.0F / 16.0F;
	/** The top of the table, where the pieces stand, in sixteenths. */
	private static final float TOP = 12.0F;
	/** How long a piece slides, in ticks. */
	public static final double SLIDE_TICKS = 7.0;
	private static final int WHITE = 0xFFF2EBD9;
	private static final int BLACK = 0xFF2F2723;
	private static final int LIT_LIGHT = 0xFFEAD98A;
	private static final int LIT_DARK = 0xFFB9984E;

	private ChessTable3D() {
	}

	/** How many degrees the table turns its model (white to the south) to put white on its facing side. */
	public static float turn(Direction facing) {
		return switch (facing) {
			case WEST -> 90.0F;
			case NORTH -> 180.0F;
			case EAST -> 270.0F;
			default -> 0.0F;
		};
	}

	/**
	 * Writes the board's pieces and lit squares. {@code slid}: how far the last move's piece is on its way, 0 to 1
	 * (1: there).
	 */
	public static void draw(PoseStack.Pose pose, VertexConsumer out, ChessBoard board, int lastMove, double slid, int light) {
		int to = lastMove >= 0 ? ChessBoard.to(lastMove) : -1;
		int from = lastMove >= 0 ? ChessBoard.from(lastMove) : -1;
		if (lastMove >= 0) {
			lit(pose, out, from, light);
			lit(pose, out, to, light);
		}

		for (int square = 0; square < 64; square++) {
			int piece = board.at(square);
			if (piece == 0) {
				continue;
			}

			float x = (ChessBoard.file(square) + 0.5F) * 2.0F;
			float z = (7 - ChessBoard.rank(square) + 0.5F) * 2.0F;
			float y = TOP;
			if (square == to && slid < 1.0) {
				double e = slid * slid * (3.0 - 2.0 * slid);
				float fx = (ChessBoard.file(from) + 0.5F) * 2.0F;
				float fz = (7 - ChessBoard.rank(from) + 0.5F) * 2.0F;
				x = (float) (fx + (x - fx) * e);
				z = (float) (fz + (z - fz) * e);
				y += (float) (Math.sin(Math.PI * slid) * 1.6);
			}

			piece(pose, out, piece, x, y, z, light);
		}
	}

	/** A square lit for the last move: a thin plate just over the board, the square's colour turned golden. */
	private static void lit(PoseStack.Pose pose, VertexConsumer out, int square, int light) {
		float x = ChessBoard.file(square) * 2.0F;
		float z = (7 - ChessBoard.rank(square)) * 2.0F;
		boolean dark = (ChessBoard.file(square) + ChessBoard.rank(square)) % 2 == 0;
		box(pose, out, x, TOP, z, x + 2.0F, TOP + 0.06F, z + 2.0F, dark ? LIT_DARK : LIT_LIGHT, light);
	}

	/** A piece standing with its foot's middle at x, y, z (sixteenths). */
	private static void piece(PoseStack.Pose pose, VertexConsumer out, int piece, float x, float y, float z, int light) {
		int c = piece > 0 ? WHITE : BLACK;
		// Black's knights look south, white's north: at each other.
		float ahead = piece > 0 ? -1.0F : 1.0F;
		column(pose, out, x, y, z, 1.5F, 0.35F, c, light);
		float h = y + 0.35F;
		switch (Math.abs(piece)) {
			case ChessBoard.PAWN -> {
				column(pose, out, x, h, z, 0.8F, 0.8F, c, light);
				column(pose, out, x, h + 0.8F, z, 1.0F, 0.7F, c, light);
			}
			case ChessBoard.KNIGHT -> {
				column(pose, out, x, h, z, 1.1F, 1.3F, c, light);
				// The head reaches forward over the body, the ears up behind.
				box(pose, out, x - 0.45F, h + 1.1F, z - 0.55F + ahead * 0.35F, x + 0.45F, h + 1.9F, z + 0.55F + ahead * 0.35F, c, light);
				box(pose, out, x - 0.35F, h + 1.25F, z + ahead * 0.9F - 0.3F, x + 0.35F, h + 1.65F, z + ahead * 0.9F + 0.3F, c, light);
				box(pose, out, x - 0.2F, h + 1.9F, z - ahead * 0.25F - 0.15F, x + 0.2F, h + 2.25F, z - ahead * 0.25F + 0.15F, c, light);
			}
			case ChessBoard.BISHOP -> {
				column(pose, out, x, h, z, 0.8F, 1.5F, c, light);
				column(pose, out, x, h + 1.5F, z, 1.0F, 0.8F, c, light);
				column(pose, out, x, h + 2.3F, z, 0.4F, 0.4F, c, light);
			}
			case ChessBoard.ROOK -> {
				column(pose, out, x, h, z, 1.1F, 1.5F, c, light);
				column(pose, out, x, h + 1.5F, z, 1.4F, 0.4F, c, light);
				// The battlements: four little teeth at the corners.
				float t = 0.7F - 0.2F;
				for (int i = 0; i < 4; i++) {
					float dx = i % 2 == 0 ? -t : t;
					float dz = i < 2 ? -t : t;
					box(pose, out, x + dx - 0.2F, h + 1.9F, z + dz - 0.2F, x + dx + 0.2F, h + 2.25F, z + dz + 0.2F, c, light);
				}
			}
			case ChessBoard.QUEEN -> {
				column(pose, out, x, h, z, 1.0F, 2.0F, c, light);
				column(pose, out, x, h + 2.0F, z, 1.4F, 0.35F, c, light);
				column(pose, out, x, h + 2.35F, z, 0.9F, 0.3F, c, light);
				column(pose, out, x, h + 2.65F, z, 0.4F, 0.35F, c, light);
			}
			case ChessBoard.KING -> {
				column(pose, out, x, h, z, 1.0F, 2.2F, c, light);
				column(pose, out, x, h + 2.2F, z, 1.3F, 0.35F, c, light);
				// The cross on top.
				box(pose, out, x - 0.15F, h + 2.55F, z - 0.15F, x + 0.15F, h + 3.45F, z + 0.15F, c, light);
				box(pose, out, x - 0.45F, h + 2.95F, z - 0.15F, x + 0.45F, h + 3.2F, z + 0.15F, c, light);
			}
			default -> {
			}
		}
	}

	/** A square column, {@code w} wide and {@code h} high, standing on x, y, z. */
	private static void column(PoseStack.Pose pose, VertexConsumer out, float x, float y, float z, float w, float h, int color, int light) {
		box(pose, out, x - w / 2, y, z - w / 2, x + w / 2, y + h, z + w / 2, color, light);
	}

	/** A box, in sixteenths. */
	private static void box(PoseStack.Pose pose, VertexConsumer out, float x0, float y0, float z0, float x1, float y1, float z1, int color, int light) {
		float a = x0 / 16.0F;
		float b = y0 / 16.0F;
		float c = z0 / 16.0F;
		float d = x1 / 16.0F;
		float e = y1 / 16.0F;
		float f = z1 / 16.0F;
		// Up, down, north, south, west, east; each corner listed counterclockwise seen from outside.
		quad(pose, out, color, light, 0, 1, 0, a, e, c, a, e, f, d, e, f, d, e, c);
		quad(pose, out, color, light, 0, -1, 0, a, b, c, d, b, c, d, b, f, a, b, f);
		quad(pose, out, color, light, 0, 0, -1, a, b, c, a, e, c, d, e, c, d, b, c);
		quad(pose, out, color, light, 0, 0, 1, a, b, f, d, b, f, d, e, f, a, e, f);
		quad(pose, out, color, light, -1, 0, 0, a, b, c, a, b, f, a, e, f, a, e, c);
		quad(pose, out, color, light, 1, 0, 0, d, b, c, d, e, c, d, e, f, d, b, f);
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer out, int color, int light, float nx, float ny, float nz,
		float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
		vertex(pose, out, color, light, nx, ny, nz, x0, y0, z0);
		vertex(pose, out, color, light, nx, ny, nz, x1, y1, z1);
		vertex(pose, out, color, light, nx, ny, nz, x2, y2, z2);
		vertex(pose, out, color, light, nx, ny, nz, x3, y3, z3);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer out, int color, int light, float nx, float ny, float nz, float x, float y, float z) {
		out.addVertex(pose, x, y, z).setColor(color).setUv(U, V).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
	}
}
