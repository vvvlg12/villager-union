import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Generates the 16x16 placeholder textures. Run from the project root:
 *   java tools/GenerateTextures.java
 */
public class GenerateTextures {
	private static final String ROOT = "src/main/resources/assets/fairtrade/textures/";

	private static final Map<Character, String[]> GLYPHS = Map.of(
		'O', new String[] {"111", "101", "101", "101", "111"},
		'N', new String[] {"101", "111", "111", "111", "101"},
		'F', new String[] {"111", "100", "110", "100", "100"}
	);

	public static void main(String[] args) throws IOException {
		write(planks(), "block/shop_sign_side.png");
		write(board("ON", 0xFF3DDC5A, 5), "block/shop_sign_open.png");
		write(board("OFF", 0xFFE0413A, 3), "block/shop_sign_closed.png");
		write(ledger(), "item/ledger.png");
		write(marketBoard(), "block/market_board_front.png");
		write(laborContract(), "item/labor_contract.png");
	}

	private static BufferedImage planks() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		Random random = new Random(1);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				int base = y % 4 == 3 ? 0x6E5530 : 0x9C7F4E;
				image.setRGB(x, y, 0xFF000000 | shade(base, random.nextInt(13) - 6));
			}
		}

		return image;
	}

	/** Wooden frame with a dark panel; the model shows rows 1-9 and columns 1-14 on the board's faces. */
	private static BufferedImage board(String text, int color, int left) {
		BufferedImage image = planks();
		for (int y = 1; y <= 9; y++) {
			for (int x = 1; x <= 14; x++) {
				boolean frame = y == 1 || y == 9 || x == 1 || x == 14;
				image.setRGB(x, y, frame ? 0xFF5A4326 : 0xFF2A2622);
			}
		}

		int x = left;
		for (char c : text.toCharArray()) {
			String[] glyph = GLYPHS.get(c);
			for (int row = 0; row < 5; row++) {
				for (int col = 0; col < 3; col++) {
					if (glyph[row].charAt(col) == '1') {
						image.setRGB(x + col, 3 + row, color);
					}
				}
			}

			x += 4;
		}

		return image;
	}

	private static BufferedImage ledger() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 1; y <= 14; y++) {
			for (int x = 2; x <= 13; x++) {
				int argb;
				if (x >= 12) {
					argb = y % 2 == 0 ? 0xFFE8E0C8 : 0xFFD6CCB0; // page edges
				} else if (x == 2 || y == 1 || y == 14) {
					argb = 0xFF4A2A14; // cover edge
				} else {
					argb = 0xFF6B3F1F; // cover
				}

				image.setRGB(x, y, argb);
			}
		}

		// Emerald on the cover.
		int[][] gem = {{6, 5}, {7, 5}, {5, 6}, {6, 6}, {7, 6}, {8, 6}, {5, 7}, {6, 7}, {7, 7}, {8, 7}, {5, 8}, {6, 8}, {7, 8}, {8, 8}, {6, 9}, {7, 9}};
		for (int[] p : gem) {
			image.setRGB(p[0], p[1], 0xFF17DD62);
		}

		image.setRGB(6, 6, 0xFFB4FFD0);
		image.setRGB(8, 8, 0xFF0B8A3A);
		image.setRGB(7, 9, 0xFF0B8A3A);
		return image;
	}

	/** Notice board: dark frame, cork-colored panel, paper notes pinned with emeralds. The model shows rows 0-11. */
	private static BufferedImage marketBoard() {
		BufferedImage image = planks();
		Random random = new Random(2);
		for (int y = 0; y <= 11; y++) {
			for (int x = 0; x <= 15; x++) {
				boolean frame = y == 0 || y == 11 || x == 0 || x == 15;
				image.setRGB(x, y, frame ? 0xFF5A4326 : 0xFF000000 | shade(0xB08A5A, random.nextInt(11) - 5));
			}
		}

		// Notes: x, y, width, height.
		int[][] notes = {{2, 2, 5, 4}, {9, 2, 5, 3}, {3, 7, 4, 3}, {9, 6, 5, 4}};
		for (int[] note : notes) {
			for (int y = note[1]; y < note[1] + note[3]; y++) {
				for (int x = note[0]; x < note[0] + note[2]; x++) {
					boolean line = y > note[1] && (y - note[1]) % 2 == 1 && x > note[0] && x < note[0] + note[2] - 1;
					image.setRGB(x, y, line ? 0xFF8F8A80 : 0xFFEDE6D2);
				}
			}

			image.setRGB(note[0] + note[2] / 2, note[1], 0xFF17DD62);
		}

		return image;
	}

	/** A sheet of paper with writing, a signature and an emerald seal. */
	private static BufferedImage laborContract() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 1; y <= 14; y++) {
			for (int x = 3; x <= 12; x++) {
				boolean edge = x == 3 || x == 12 || y == 1 || y == 14;
				image.setRGB(x, y, edge ? 0xFFB8AE92 : 0xFFEDE6D2);
			}
		}

		for (int y = 3; y <= 8; y += 2) {
			for (int x = 5; x <= (y == 7 ? 8 : 10); x++) {
				image.setRGB(x, y, 0xFF6F6A60);
			}
		}

		// Signature.
		int[][] ink = {{5, 11}, {6, 10}, {7, 11}, {8, 12}, {9, 11}};
		for (int[] p : ink) {
			image.setRGB(p[0], p[1], 0xFF1E1B2E);
		}

		// Emerald seal.
		int[][] seal = {{10, 11}, {11, 11}, {10, 12}, {11, 12}};
		for (int[] p : seal) {
			image.setRGB(p[0], p[1], 0xFF17DD62);
		}

		image.setRGB(10, 11, 0xFFB4FFD0);
		return image;
	}

	private static int shade(int rgb, int delta) {
		int r = Math.clamp(((rgb >> 16) & 0xFF) + delta, 0, 255);
		int g = Math.clamp(((rgb >> 8) & 0xFF) + delta, 0, 255);
		int b = Math.clamp((rgb & 0xFF) + delta, 0, 255);
		return (r << 16) | (g << 8) | b;
	}

	private static void write(BufferedImage image, String path) throws IOException {
		File file = new File(ROOT + path);
		file.getParentFile().mkdirs();
		ImageIO.write(image, "png", file);
		System.out.println("wrote " + file);
	}
}
