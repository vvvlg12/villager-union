import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Generates the 16x16 placeholder textures. Run from the project root:
 *   java tools/GenerateTextures.java [name...]
 * Without names it writes the labor contract and the placard. The ledger was finished by hand in Aseprite: it is
 * written only when named ("ledger"), which overwrites the drawn one. The shop sign and the market board have drawn
 * textures and are not generated.
 */
public class GenerateTextures {
	private static final String ROOT = "src/main/resources/assets/fairtrade/textures/";

	public static void main(String[] args) throws IOException {
		List<String> names = args.length > 0 ? List.of(args) : List.of("labor_contract", "placard");
		for (String name : names) {
			switch (name) {
				case "ledger" -> write(ledger(), "item/ledger.png");
				case "labor_contract" -> write(laborContract(), "item/labor_contract.png");
				case "placard" -> write(placard(), "item/placard.png");
				default -> System.out.println("unknown texture " + name);
			}
		}
	}

	/** A union placard on a stick: a light board in a wooden frame with a red slogan. */
	private static BufferedImage placard() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 1; y <= 9; y++) {
			for (int x = 1; x <= 14; x++) {
				boolean frame = x == 1 || x == 14 || y == 1 || y == 9;
				image.setRGB(x, y, frame ? 0xFF7A5230 : 0xFFF1EAD6);
			}
		}

		// The slogan: two red lines and an exclamation mark.
		for (int x = 3; x <= 10; x++) {
			image.setRGB(x, 3, 0xFFC0392B);
		}

		for (int x = 3; x <= 8; x++) {
			image.setRGB(x, 5, 0xFFC0392B);
		}

		for (int x = 3; x <= 9; x++) {
			image.setRGB(x, 7, 0xFF3A3A3A);
		}

		image.setRGB(12, 3, 0xFFC0392B);
		image.setRGB(12, 4, 0xFFC0392B);
		image.setRGB(12, 5, 0xFFC0392B);
		image.setRGB(12, 7, 0xFFC0392B);

		// The stick.
		for (int y = 10; y <= 15; y++) {
			image.setRGB(7, y, 0xFF6B4A2B);
			image.setRGB(8, y, 0xFF54391F);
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

	private static void write(BufferedImage image, String path) throws IOException {
		File file = new File(ROOT + path);
		file.getParentFile().mkdirs();
		ImageIO.write(image, "png", file);
		System.out.println("wrote " + file);
	}
}
