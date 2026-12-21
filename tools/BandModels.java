import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

/**
 * Builds the wall band: a drummer crab, a bass frog and a turtle with cymbals, each on a little plaque like the singing
 * fish's. Each kind has three poses (at rest, and two beats the block alternates between while it plays), so it moves
 * to the music without a block entity: block models, the block state, the item models and the one palette texture.
 *
 * <p>Every box is painted one flat colour of the palette (a 16 by 16 picture of sixteen 4 by 4 swatches), so the whole
 * band is a handful of boxes and one tiny texture. Run from the project: {@code java tools/BandModels.java}. All of it
 * is drawn here, nothing is copied from anywhere.
 */
public class BandModels {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	private static final Path ASSETS_121 = Path.of("versions/1.21.1/src/main/resources/assets/fairtrade");

	/** The palette: the swatch's place is its number, four to a row. */
	enum Color {
		RED(205, 72, 52), RED_DARK(140, 42, 34), CREAM(238, 214, 170), WHITE(246, 246, 246),
		BLACK(32, 32, 38), GREEN(96, 176, 72), GREEN_DARK(52, 112, 52), GREEN_LIGHT(190, 222, 132),
		TURTLE(78, 132, 92), SHELL(150, 108, 64), SHELL_DARK(96, 64, 42), SKIN(156, 174, 92),
		WOOD(184, 134, 84), WOOD_DARK(112, 76, 46), BRASS(232, 192, 62), DRUM(236, 226, 202);

		final int rgb;

		Color(int r, int g, int b) {
			this.rgb = 0xFF000000 | r << 16 | g << 8 | b;
		}

		/** The swatch's patch of the texture, in the 16 by 16 picture. */
		String uv() {
			int x = this.ordinal() % 4 * 4;
			int y = this.ordinal() / 4 * 4;
			return "[" + x + ", " + y + ", " + (x + 4) + ", " + (y + 4) + "]";
		}
	}

	/** A box of one colour, optionally tilted about an axis through a point. */
	record Box(Color color, double x0, double y0, double z0, double x1, double y1, double z1, char axis, double angle, double ox, double oy, double oz) {
		Box(Color color, double x0, double y0, double z0, double x1, double y1, double z1) {
			this(color, x0, y0, z0, x1, y1, z1, 'z', 0.0, 0.0, 0.0, 0.0);
		}

		Box shifted(double dx, double dy, double dz) {
			return new Box(this.color, this.x0 + dx, this.y0 + dy, this.z0 + dz, this.x1 + dx, this.y1 + dy, this.z1 + dz, this.axis, this.angle, this.ox + dx,
				this.oy + dy, this.oz + dz);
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

	/** A box mirrored across the middle of the plaque (x = 8). */
	private static Box mirror(Box box) {
		return new Box(box.color(), 16.0 - box.x1(), box.y0(), box.z0(), 16.0 - box.x0(), box.y1(), box.z1());
	}

	private static Box tilt(Box box, char axis, double angle, double ox, double oy, double oz) {
		return new Box(box.color(), box.x0(), box.y0(), box.z0(), box.x1(), box.y1(), box.z1(), axis, angle, ox, oy, oz);
	}

	/** The little plaque all three hang on, its back at the wall (z 16). */
	private static List<Box> plaque() {
		return List.of(
			b(Color.WOOD, 1.5, 2.8, 15.4, 14.5, 13.2, 16.0),
			b(Color.WOOD_DARK, 0.5, 13.2, 14.7, 15.5, 14.2, 16.0),
			b(Color.WOOD_DARK, 0.5, 1.8, 14.7, 15.5, 2.8, 16.0),
			b(Color.WOOD_DARK, 0.5, 2.8, 14.7, 1.5, 13.2, 16.0),
			b(Color.WOOD_DARK, 14.5, 2.8, 14.7, 15.5, 13.2, 16.0));
	}

	/** The drummer crab: a drum under it, a stick in each claw, striking in turn. */
	private static List<Box> crab(int pose) {
		List<Box> boxes = new ArrayList<>(plaque());
		boxes.add(b(Color.RED, 4.5, 5.2, 11.6, 11.5, 8.2, 14.6));
		boxes.add(b(Color.RED_DARK, 4.8, 4.4, 12.4, 5.6, 5.3, 13.2));
		boxes.add(b(Color.RED_DARK, 6.6, 4.4, 12.4, 7.4, 5.3, 13.2));
		boxes.add(b(Color.RED_DARK, 8.6, 4.4, 12.4, 9.4, 5.3, 13.2));
		boxes.add(b(Color.RED_DARK, 10.4, 4.4, 12.4, 11.2, 5.3, 13.2));
		// Eyes on stalks.
		Box stalk = b(Color.RED, 5.8, 8.2, 12.8, 6.6, 9.6, 13.6);
		Box eye = b(Color.WHITE, 5.6, 9.6, 12.5, 6.8, 10.8, 13.7);
		Box pupil = b(Color.BLACK, 5.9, 9.9, 12.3, 6.5, 10.5, 12.5);
		for (Box box : List.of(stalk, eye, pupil)) {
			boxes.add(box);
			boxes.add(mirror(box));
		}

		// Claws and sticks: the one that strikes is raised, the other down.
		double left = pose == 1 ? 0.9 : pose == 2 ? -0.3 : 0.0;
		double right = pose == 2 ? 0.9 : pose == 1 ? -0.3 : 0.0;
		Box arm = b(Color.RED_DARK, 3.0, 5.8, 12.2, 4.5, 7.0, 13.6);
		Box claw = b(Color.RED, 1.8, 6.4, 11.8, 3.2, 8.4, 13.8);
		Box stick = b(Color.WOOD, 2.2, 8.4, 12.4, 2.7, 11.4, 12.9);
		boxes.add(arm.shifted(0, left * 0.5, 0));
		boxes.add(claw.shifted(0, left, 0));
		boxes.add(tilt(stick.shifted(0, left, 0), 'z', pose == 1 ? 22.5 : pose == 2 ? -22.5 : 0.0, 2.45, 8.4 + left, 12.65));
		boxes.add(mirror(arm).shifted(0, right * 0.5, 0));
		boxes.add(mirror(claw).shifted(0, right, 0));
		boxes.add(mirror(tilt(stick.shifted(0, right, 0), 'z', pose == 2 ? 22.5 : pose == 1 ? -22.5 : 0.0, 2.45, 8.4 + right, 12.65)));
		// The drum, with its skin and rim.
		boxes.add(b(Color.SHELL, 5.0, 2.4, 9.6, 11.0, 5.4, 12.8));
		boxes.add(b(Color.DRUM, 4.8, 5.4, 9.4, 11.2, 5.9, 13.0));
		boxes.add(b(Color.BRASS, 4.8, 4.9, 9.3, 11.2, 5.4, 9.6));
		boxes.add(b(Color.BRASS, 4.8, 2.9, 9.3, 11.2, 3.4, 9.6));
		return boxes;
	}

	/** The bass frog: a double bass in its arms, plucking, and its throat swelling on the second beat. */
	private static List<Box> frog(int pose) {
		List<Box> boxes = new ArrayList<>(plaque());
		boxes.add(b(Color.GREEN, 4.5, 4.4, 11.4, 11.5, 8.4, 14.6));
		boxes.add(b(Color.GREEN_LIGHT, 5.3, 4.6, 11.0, 10.7, 7.4, 11.6));
		boxes.add(b(Color.GREEN, 4.0, 8.4, 11.8, 12.0, 11.4, 14.6));
		boxes.add(b(Color.GREEN_DARK, 4.2, 8.9, 11.6, 11.8, 9.1, 11.8));
		if (pose == 2) {
			boxes.add(b(Color.GREEN_LIGHT, 6.2, 7.6, 11.0, 9.8, 8.7, 11.8));
		}

		Box bump = b(Color.GREEN, 4.4, 11.2, 12.4, 6.6, 12.6, 14.4);
		Box white = b(Color.WHITE, 4.7, 11.5, 11.9, 6.3, 12.5, 12.5);
		Box pupil = b(Color.BLACK, 5.2, 11.8, 11.7, 5.8, 12.2, 11.9);
		for (Box box : List.of(bump, white, pupil)) {
			boxes.add(box);
			boxes.add(mirror(box));
		}

		Box thigh = b(Color.GREEN_DARK, 3.4, 3.0, 11.6, 5.2, 6.0, 14.0);
		Box foot = b(Color.GREEN, 2.6, 2.2, 10.8, 5.2, 3.0, 13.0);
		for (Box box : List.of(thigh, foot)) {
			boxes.add(box);
			boxes.add(mirror(box));
		}

		// The bass: body, sound hole, neck, scroll; the plucking hand goes up and down on the beats, the other holds the neck.
		boxes.add(b(Color.SHELL, 6.0, 2.6, 9.0, 12.0, 6.2, 11.4));
		boxes.add(b(Color.CREAM, 6.5, 3.0, 8.8, 11.5, 5.8, 9.2));
		boxes.add(b(Color.BLACK, 8.4, 3.8, 8.7, 9.6, 5.2, 8.9));
		boxes.add(b(Color.WOOD_DARK, 11.6, 6.2, 9.6, 12.6, 13.0, 10.6));
		boxes.add(b(Color.WOOD, 11.4, 13.0, 9.4, 12.8, 14.0, 11.0));
		double hand = pose == 1 ? 1.0 : pose == 2 ? -0.6 : 0.0;
		boxes.add(b(Color.GREEN, 4.8, 5.0 + hand, 10.4, 6.6, 6.4 + hand, 12.4));
		boxes.add(b(Color.GREEN, 11.2, 9.2, 10.0, 12.6, 10.6, 11.6));
		return boxes;
	}

	/** The turtle with cymbals: they clash on one beat and open on the next. */
	private static List<Box> turtle(int pose) {
		List<Box> boxes = new ArrayList<>(plaque());
		boxes.add(b(Color.SHELL, 3.5, 3.6, 10.8, 12.5, 6.4, 14.6));
		boxes.add(b(Color.SHELL, 4.4, 6.4, 11.4, 11.6, 8.0, 14.6));
		boxes.add(b(Color.SHELL_DARK, 5.6, 8.0, 12.2, 10.4, 8.8, 14.6));
		boxes.add(b(Color.SHELL_DARK, 4.2, 4.4, 10.6, 7.6, 5.6, 10.9));
		boxes.add(b(Color.SHELL_DARK, 8.4, 4.4, 10.6, 11.8, 5.6, 10.9));
		boxes.add(b(Color.SHELL_DARK, 6.2, 6.8, 11.2, 9.8, 7.6, 11.5));
		boxes.add(b(Color.SKIN, 6.2, 3.2, 9.4, 9.8, 5.6, 11.0));
		boxes.add(b(Color.BLACK, 6.7, 4.5, 9.1, 7.3, 5.1, 9.5));
		boxes.add(b(Color.BLACK, 8.7, 4.5, 9.1, 9.3, 5.1, 9.5));
		boxes.add(b(Color.GREEN_DARK, 6.9, 3.6, 9.2, 9.1, 3.9, 9.5));
		// The cymbals, in front of the flippers that hold them.
		double clash = pose == 1 ? 1.8 : pose == 2 ? -1.0 : 0.0;
		Box flipper = b(Color.SKIN, 2.2, 4.6, 11.4, 4.0, 6.2, 13.4);
		Box disc = b(Color.BRASS, 0.6, 5.2, 10.0, 3.6, 8.2, 10.4);
		Box knob = b(Color.CREAM, 1.8, 6.4, 9.6, 2.4, 7.0, 10.0);
		boxes.add(flipper.shifted(clash * 0.5, 0, 0));
		boxes.add(disc.shifted(clash, 0, 0));
		boxes.add(knob.shifted(clash, 0, 0));
		boxes.add(mirror(flipper.shifted(clash * 0.5, 0, 0)));
		boxes.add(mirror(disc.shifted(clash, 0, 0)));
		boxes.add(mirror(knob.shifted(clash, 0, 0)));
		return boxes;
	}

	private static List<Box> kind(String name, int pose) {
		return switch (name) {
			case "crab" -> crab(pose);
			case "frog" -> frog(pose);
			default -> turtle(pose);
		};
	}

	private static String model(List<Box> boxes, boolean item) {
		StringBuilder out = new StringBuilder("{\n\t\"ambientocclusion\": false,\n\t\"textures\": { \"m\": \"fairtrade:block/band_member\", \"particle\": \"fairtrade:block/band_member\" },\n");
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
		Path blocks = ASSETS.resolve("models/block");
		Path items = ASSETS.resolve("models/item");
		Files.createDirectories(blocks);
		Files.createDirectories(items);
		Files.createDirectories(ASSETS.resolve("textures/block"));
		Files.createDirectories(ASSETS.resolve("blockstates"));
		Files.createDirectories(ASSETS.resolve("items"));
		Files.createDirectories(ASSETS_121.resolve("models/item"));

		BufferedImage palette = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (Color color : Color.values()) {
			int x0 = color.ordinal() % 4 * 4;
			int y0 = color.ordinal() / 4 * 4;
			for (int y = 0; y < 4; y++) {
				for (int x = 0; x < 4; x++) {
					palette.setRGB(x0 + x, y0 + y, color.rgb);
				}
			}
		}

		ImageIO.write(palette, "png", ASSETS.resolve("textures/block/band_member.png").toFile());
		String[] kinds = {"crab", "frog", "turtle"};
		StringBuilder state = new StringBuilder("{\n\t\"variants\": {\n");
		boolean first = true;
		for (String kind : kinds) {
			for (int pose = 0; pose < 3; pose++) {
				Files.writeString(blocks.resolve("band_" + kind + "_" + pose + ".json"), model(kind(kind, pose), false));
				for (int facing = 0; facing < 4; facing++) {
					String[] names = {"north", "east", "south", "west"};
					state.append(first ? "" : ",\n").append("\t\t\"facing=").append(names[facing]).append(",kind=").append(kind).append(",pose=").append(pose)
						.append("\": { \"model\": \"fairtrade:block/band_").append(kind).append('_').append(pose).append('"')
						.append(facing == 0 ? "" : ", \"y\": " + facing * 90).append(" }");
					first = false;
				}
			}

			Files.writeString(items.resolve("band_" + kind + ".json"), model(kind(kind, 0), true));
		}

		Files.writeString(ASSETS.resolve("blockstates/band_member.json"), state.append("\n\t}\n}\n").toString());
		StringBuilder item = new StringBuilder("{\n\t\"model\": {\n\t\t\"type\": \"minecraft:select\",\n\t\t\"property\": \"minecraft:block_state\",\n\t\t\"block_state_property\": \"kind\",\n\t\t\"cases\": [\n");
		for (int i = 0; i < kinds.length; i++) {
			item.append("\t\t\t{ \"when\": \"").append(kinds[i]).append("\", \"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/band_").append(kinds[i]).append("\" } }")
				.append(i + 1 < kinds.length ? ",\n" : "\n");
		}

		item.append("\t\t],\n\t\t\"fallback\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/band_crab\" }\n\t}\n}\n");
		Files.writeString(ASSETS.resolve("items/band_member.json"), item.toString());
		// 1.21.1 has no item definitions: the item shows one model.
		Files.writeString(ASSETS_121.resolve("models/item/band_member.json"), "{\n\t\"parent\": \"fairtrade:item/band_crab\"\n}\n");
		System.out.println("Wrote the wall band: " + kinds.length * 3 + " block models, " + kinds.length + " item models.");
	}
}
