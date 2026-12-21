import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

/**
 * Builds the Stalefish: a dried cod in round glasses on a plaque with a strip of chessboard, the fish a singing fish
 * turns into when it hangs over a campfire as a legend. Block model, block state, item model and its palette texture
 * (a 16 by 16 picture of sixteen 4 by 4 swatches, every box one flat colour). Run from the project:
 * {@code java tools/StalefishModel.java}. All of it is drawn here, nothing is copied from anywhere.
 */
public class StalefishModel {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	private static final Path ASSETS_121 = Path.of("versions/1.21.1/src/main/resources/assets/fairtrade");

	enum Color {
		TAN(196, 160, 104), TAN_DARK(150, 112, 66), TAN_LIGHT(226, 204, 158), BROWN(98, 66, 40),
		WHITE(244, 240, 228), BLACK(28, 26, 30), WOOD(120, 84, 52), WOOD_DARK(72, 48, 30),
		CHECK_LIGHT(232, 220, 190), CHECK_DARK(66, 52, 44), GLASS(196, 226, 236), GOLD(224, 182, 64),
		SALT(250, 250, 246), FIN(170, 128, 76), GREY(120, 118, 112), RED(160, 52, 40);

		final int rgb;

		Color(int r, int g, int b) {
			this.rgb = 0xFF000000 | r << 16 | g << 8 | b;
		}

		String uv() {
			int x = this.ordinal() % 4 * 4;
			int y = this.ordinal() / 4 * 4;
			return "[" + x + ", " + y + ", " + (x + 4) + ", " + (y + 4) + "]";
		}
	}

	record Box(Color color, double x0, double y0, double z0, double x1, double y1, double z1, char axis, double angle, double ox, double oy, double oz) {
		Box(Color color, double x0, double y0, double z0, double x1, double y1, double z1) {
			this(color, x0, y0, z0, x1, y1, z1, 'z', 0.0, 0.0, 0.0, 0.0);
		}

		Box tilted(double angle, double ox, double oy) {
			return new Box(this.color, this.x0, this.y0, this.z0, this.x1, this.y1, this.z1, 'z', angle, ox, oy, (this.z0 + this.z1) / 2);
		}

		String json() {
			StringBuilder out = new StringBuilder("\t\t{ \"from\": [").append(n(this.x0)).append(", ").append(n(this.y0)).append(", ").append(n(this.z0))
				.append("], \"to\": [").append(n(this.x1)).append(", ").append(n(this.y1)).append(", ").append(n(this.z1)).append("]");
			if (this.angle != 0.0) {
				out.append(", \"rotation\": { \"origin\": [").append(n(this.ox)).append(", ").append(n(this.oy)).append(", ").append(n(this.oz)).append("], \"axis\": \"")
					.append(this.axis).append("\", \"angle\": ").append(n(this.angle)).append(" }");
			}

			out.append(", \"faces\": {");
			String[] faces = {"north", "east", "south", "west", "up", "down"};
			for (int i = 0; i < faces.length; i++) {
				out.append(i == 0 ? " " : ", ").append('"').append(faces[i]).append("\": { \"uv\": ").append(this.color.uv()).append(", \"texture\": \"#m\" }");
			}

			return out.append(" } }").toString();
		}
	}

	private static String n(double v) {
		String s = String.format(Locale.ROOT, "%.2f", v);
		return s.contains(".") ? s.replaceAll("0+$", "").replaceAll("\\.$", "") : s;
	}

	private static Box b(Color color, double x0, double y0, double z0, double x1, double y1, double z1) {
		return new Box(color, x0, y0, z0, x1, y1, z1);
	}

	private static List<Box> boxes() {
		List<Box> boxes = new ArrayList<>();
		// The plaque, its back at the wall (z 16), a strip of chessboard along its bottom.
		boxes.add(b(Color.WOOD, 1.5, 2.8, 15.4, 14.5, 13.2, 16.0));
		boxes.add(b(Color.WOOD_DARK, 0.5, 13.2, 14.7, 15.5, 14.2, 16.0));
		boxes.add(b(Color.WOOD_DARK, 0.5, 1.8, 14.7, 15.5, 2.8, 16.0));
		boxes.add(b(Color.WOOD_DARK, 0.5, 2.8, 14.7, 1.5, 13.2, 16.0));
		boxes.add(b(Color.WOOD_DARK, 14.5, 2.8, 14.7, 15.5, 13.2, 16.0));
		for (int i = 0; i < 8; i++) {
			double x = 1.5 + i * 1.625;
			boxes.add(b(i % 2 == 0 ? Color.CHECK_DARK : Color.CHECK_LIGHT, x, 2.8, 15.1, x + 1.625, 4.4, 15.4));
			boxes.add(b(i % 2 == 0 ? Color.CHECK_LIGHT : Color.CHECK_DARK, x, 4.4, 15.1, x + 1.625, 6.0, 15.4));
		}

		// A little gold king on the board, the fish's.
		boxes.add(b(Color.GOLD, 12.4, 6.0, 14.1, 13.6, 6.5, 15.1));
		boxes.add(b(Color.GOLD, 12.7, 6.5, 14.3, 13.3, 8.2, 14.9));
		boxes.add(b(Color.GOLD, 12.5, 8.2, 14.2, 13.5, 8.8, 15.0));
		boxes.add(b(Color.GOLD, 12.85, 8.8, 14.45, 13.15, 9.9, 14.75));
		boxes.add(b(Color.GOLD, 12.5, 9.25, 14.45, 13.5, 9.55, 14.75));

		// The dried cod, head to the right: flat, wrinkled, pale with salt.
		boxes.add(b(Color.TAN, 3.6, 7.4, 13.6, 10.4, 10.8, 15.1));
		boxes.add(b(Color.TAN_LIGHT, 3.9, 7.0, 13.8, 10.2, 7.4, 15.0));
		boxes.add(b(Color.TAN, 10.4, 7.8, 13.7, 11.8, 10.5, 15.0));
		boxes.add(b(Color.TAN_DARK, 11.8, 8.3, 13.8, 12.6, 10.1, 14.9));
		// The mouth, open a little: the dried fish frowns.
		boxes.add(b(Color.BROWN, 12.0, 8.2, 13.6, 12.7, 8.6, 13.9));
		// The tail, two fins spread.
		boxes.add(b(Color.FIN, 1.8, 9.2, 14.0, 3.8, 10.4, 14.8).tilted(22.5, 3.6, 9.4));
		boxes.add(b(Color.FIN, 1.8, 7.8, 14.0, 3.8, 9.0, 14.8).tilted(-22.5, 3.6, 8.8));
		// The fins on its back and belly, ragged.
		boxes.add(b(Color.FIN, 5.2, 10.8, 14.1, 8.8, 11.6, 14.7));
		boxes.add(b(Color.FIN, 6.0, 11.6, 14.2, 7.6, 12.1, 14.6));
		boxes.add(b(Color.FIN, 6.2, 6.4, 14.1, 8.4, 7.0, 14.7));
		// Wrinkles and salt on its side.
		for (double x : new double[] {4.8, 6.4, 8.0, 9.6}) {
			boxes.add(b(Color.TAN_DARK, x, 7.8, 13.45, x + 0.35, 10.4, 13.6));
		}

		boxes.add(b(Color.SALT, 5.3, 9.6, 13.5, 5.8, 10.0, 13.6));
		boxes.add(b(Color.SALT, 8.6, 8.2, 13.5, 9.1, 8.6, 13.6));
		boxes.add(b(Color.SALT, 7.0, 10.1, 13.5, 7.4, 10.4, 13.6));
		// The gill line.
		boxes.add(b(Color.TAN_DARK, 10.3, 8.0, 13.6, 10.6, 10.4, 13.7));
		// The eye behind round glasses: a lens and a black rim, the arm back over the gill.
		boxes.add(b(Color.WHITE, 10.9, 9.2, 13.55, 11.7, 10.0, 13.7));
		boxes.add(b(Color.BLACK, 11.15, 9.4, 13.5, 11.55, 9.8, 13.55));
		boxes.add(b(Color.GLASS, 10.75, 9.05, 13.25, 11.85, 10.15, 13.35));
		boxes.add(b(Color.BLACK, 10.55, 10.15, 13.2, 12.05, 10.45, 13.45));
		boxes.add(b(Color.BLACK, 10.55, 8.75, 13.2, 12.05, 9.05, 13.45));
		boxes.add(b(Color.BLACK, 10.45, 8.75, 13.2, 10.75, 10.45, 13.45));
		boxes.add(b(Color.BLACK, 11.85, 8.75, 13.2, 12.15, 10.45, 13.45));
		boxes.add(b(Color.BLACK, 9.2, 9.75, 13.3, 10.45, 9.95, 13.5));
		return boxes;
	}

	private static String model(List<Box> boxes, boolean item) {
		StringBuilder out = new StringBuilder("{\n\t\"ambientocclusion\": false,\n\t\"textures\": { \"m\": \"fairtrade:block/stalefish\", \"particle\": \"fairtrade:block/stalefish\" },\n");
		if (item) {
			out.append("\t\"display\": {\n"
				+ "\t\t\"gui\": { \"rotation\": [30, 225, 0], \"translation\": [0, -1, 0], \"scale\": [0.7, 0.7, 0.7] },\n"
				+ "\t\t\"ground\": { \"translation\": [0, 3, 0], \"scale\": [0.3, 0.3, 0.3] },\n"
				+ "\t\t\"fixed\": { \"scale\": [0.6, 0.6, 0.6] },\n"
				+ "\t\t\"thirdperson_righthand\": { \"rotation\": [75, 45, 0], \"translation\": [0, 2.5, 0], \"scale\": [0.4, 0.4, 0.4] },\n"
				+ "\t\t\"firstperson_righthand\": { \"rotation\": [0, 45, 0], \"scale\": [0.45, 0.45, 0.45] }\n"
				+ "\t},\n");
		}

		out.append("\t\"elements\": [\n");
		for (int i = 0; i < boxes.size(); i++) {
			out.append(boxes.get(i).json()).append(i + 1 < boxes.size() ? ",\n" : "\n");
		}

		return out.append("\t]\n}\n").toString();
	}

	public static void main(String[] args) throws IOException {
		Files.createDirectories(ASSETS.resolve("models/block"));
		Files.createDirectories(ASSETS.resolve("models/item"));
		Files.createDirectories(ASSETS.resolve("items"));
		Files.createDirectories(ASSETS_121.resolve("models/item"));
		BufferedImage palette = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (Color color : Color.values()) {
			for (int y = 0; y < 4; y++) {
				for (int x = 0; x < 4; x++) {
					palette.setRGB(color.ordinal() % 4 * 4 + x, color.ordinal() / 4 * 4 + y, color.rgb);
				}
			}
		}

		ImageIO.write(palette, "png", ASSETS.resolve("textures/block/stalefish.png").toFile());
		Files.writeString(ASSETS.resolve("models/block/stalefish.json"), model(boxes(), false));
		Files.writeString(ASSETS.resolve("models/item/stalefish.json"), model(boxes(), true));
		String[] names = {"north", "east", "south", "west"};
		StringBuilder state = new StringBuilder("{\n\t\"variants\": {\n");
		for (int facing = 0; facing < 4; facing++) {
			state.append("\t\t\"facing=").append(names[facing]).append("\": { \"model\": \"fairtrade:block/stalefish\"").append(facing == 0 ? "" : ", \"y\": " + facing * 90)
				.append(" }").append(facing < 3 ? ",\n" : "\n");
		}

		Files.writeString(ASSETS.resolve("blockstates/stalefish.json"), state.append("\t}\n}\n").toString());
		Files.writeString(ASSETS.resolve("items/stalefish.json"), "{\n\t\"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/stalefish\" }\n}\n");
		System.out.println("Wrote the Stalefish: " + boxes().size() + " boxes.");
	}
}
