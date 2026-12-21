import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

/**
 * Builds the chess table: a wooden table on four legs with a chessboard for a top, white's side to the south of the
 * model (the block state turns it to where white sits). Writes the block model, the item model, the block state, the
 * item definition, the board's picture (32 by 32, a square every 4 pixels) and the palette the table and the pieces
 * on it are drawn from (16 by 16, sixteen 4 by 4 swatches). Run from the project: {@code java tools/ChessTableModel.java}.
 * All of it is drawn here, nothing is copied from anywhere. The board's colours are those of the chess screen.
 */
public class ChessTableModel {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	static final int LIGHT = 0xFFE9DBB8;
	static final int DARK = 0xFF8E6B4C;

	/** The palette; the pieces take WHITE and tint it. Its order is the client's too (ChessTable3D). */
	enum Swatch {
		WHITE(0xFFFFFFFF), WOOD(0xFF7A5434), WOOD_DARK(0xFF4A301E), WOOD_LIGHT(0xFF9A6E46), EDGE(0xFF3A2618);

		final int argb;

		Swatch(int argb) {
			this.argb = argb;
		}

		String uv() {
			int x = this.ordinal() % 4 * 4;
			int y = this.ordinal() / 4 * 4;
			return "[" + x + ", " + y + ", " + (x + 4) + ", " + (y + 4) + "]";
		}
	}

	private static String box(double x0, double y0, double z0, double x1, double y1, double z1, Swatch side, boolean board) {
		StringBuilder out = new StringBuilder("\t\t{ \"from\": [").append(n(x0)).append(", ").append(n(y0)).append(", ").append(n(z0))
			.append("], \"to\": [").append(n(x1)).append(", ").append(n(y1)).append(", ").append(n(z1)).append("], \"faces\": {");
		String[] faces = {"north", "east", "south", "west", "up", "down"};
		for (int i = 0; i < faces.length; i++) {
			out.append(i == 0 ? " " : ", ").append('"').append(faces[i]).append("\": { ");
			if (board && faces[i].equals("up")) {
				out.append("\"uv\": [").append(n(x0)).append(", ").append(n(z0)).append(", ").append(n(x1)).append(", ").append(n(z1)).append("], \"texture\": \"#board\"");
			} else {
				out.append("\"uv\": ").append(side.uv()).append(", \"texture\": \"#m\"");
			}

			if (faces[i].equals("down")) {
				out.append(", \"cullface\": \"down\"");
			}

			out.append(" }");
		}

		return out.append(" } }").toString();
	}

	private static String n(double v) {
		return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
	}

	private static String model(boolean item) {
		StringBuilder out = new StringBuilder("{\n\t\"textures\": { \"m\": \"fairtrade:block/chess_table\", \"board\": \"fairtrade:block/chess_table_top\", \"particle\": \"fairtrade:block/chess_table\" },\n");
		if (item) {
			out.append("\t\"display\": {\n"
				+ "\t\t\"gui\": { \"rotation\": [30, 225, 0], \"scale\": [0.625, 0.625, 0.625] },\n"
				+ "\t\t\"ground\": { \"translation\": [0, 3, 0], \"scale\": [0.25, 0.25, 0.25] },\n"
				+ "\t\t\"fixed\": { \"scale\": [0.5, 0.5, 0.5] },\n"
				+ "\t\t\"thirdperson_righthand\": { \"rotation\": [75, 45, 0], \"translation\": [0, 2.5, 0], \"scale\": [0.375, 0.375, 0.375] },\n"
				+ "\t\t\"firstperson_righthand\": { \"rotation\": [0, 45, 0], \"scale\": [0.4, 0.4, 0.4] }\n"
				+ "\t},\n");
		}

		out.append("\t\"elements\": [\n");
		// The top: the board on it, a dark rim round its edge, an apron under it, and four legs.
		out.append(box(0, 10, 0, 16, 12, 16, Swatch.EDGE, true)).append(",\n");
		out.append(box(1, 8.5, 1, 15, 10, 15, Swatch.WOOD, false)).append(",\n");
		double[][] legs = {{1.5, 1.5}, {12.5, 1.5}, {1.5, 12.5}, {12.5, 12.5}};
		for (int i = 0; i < legs.length; i++) {
			out.append(box(legs[i][0], 0, legs[i][1], legs[i][0] + 2, 8.5, legs[i][1] + 2, Swatch.WOOD_DARK, false)).append(i + 1 < legs.length ? ",\n" : "\n");
		}

		return out.append("\t]\n}\n").toString();
	}

	public static void main(String[] args) throws IOException {
		BufferedImage palette = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (Swatch swatch : Swatch.values()) {
			for (int y = 0; y < 4; y++) {
				for (int x = 0; x < 4; x++) {
					// A little grain in the wood: every other row a shade darker.
					int argb = swatch.argb;
					if (swatch != Swatch.WHITE && y % 2 == 1) {
						argb = shade(argb, 0.9);
					}

					palette.setRGB(swatch.ordinal() % 4 * 4 + x, swatch.ordinal() / 4 * 4 + y, argb);
				}
			}
		}

		ImageIO.write(palette, "png", ASSETS.resolve("textures/block/chess_table.png").toFile());
		// The board: rank 8 at the top of the picture (north), a1 dark at the bottom left; a thin dark rim round it.
		BufferedImage board = new BufferedImage(32, 32, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 32; y++) {
			for (int x = 0; x < 32; x++) {
				int file = x / 4;
				int rank = 7 - y / 4;
				int argb = (file + rank) % 2 == 0 ? DARK : LIGHT;
				// A soft speck here and there, as on a wooden board.
				if ((x * 7 + y * 13) % 11 == 0) {
					argb = shade(argb, 0.95);
				}

				board.setRGB(x, y, argb);
			}
		}

		ImageIO.write(board, "png", ASSETS.resolve("textures/block/chess_table_top.png").toFile());
		Files.writeString(ASSETS.resolve("models/block/chess_table.json"), model(false));
		Files.writeString(ASSETS.resolve("models/item/chess_table.json"), model(true));
		String[] names = {"south", "west", "north", "east"};
		StringBuilder state = new StringBuilder("{\n\t\"variants\": {\n");
		for (int i = 0; i < 4; i++) {
			state.append("\t\t\"facing=").append(names[i]).append("\": { \"model\": \"fairtrade:block/chess_table\"").append(i == 0 ? "" : ", \"y\": " + i * 90)
				.append(" }").append(i < 3 ? ",\n" : "\n");
		}

		Files.writeString(ASSETS.resolve("blockstates/chess_table.json"), state.append("\t}\n}\n").toString());
		Files.writeString(ASSETS.resolve("items/chess_table.json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/chess_table\" }\n}\n");
		System.out.println("Wrote the chess table.");
	}

	private static int shade(int argb, double f) {
		int r = (int) ((argb >> 16 & 0xFF) * f);
		int g = (int) ((argb >> 8 & 0xFF) * f);
		int b = (int) ((argb & 0xFF) * f);
		return argb & 0xFF000000 | r << 16 | g << 8 | b;
	}
}
