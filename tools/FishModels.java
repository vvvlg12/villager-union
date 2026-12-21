import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import javax.imageio.ImageIO;

/**
 * Builds the singing fish: the plaque's block model, each kind's fish in parts (body, head, jaw, tail, hat) that the
 * block entity renderer moves, the whole fish as an item model, the item definition, the block state, and the textures.
 *
 * <p>The fish is cut into thin slices along its length, each a box as tall and as deep as the fish is there, so its
 * outline and its bulge are round. Every face of every box gets its own patch of the texture, painted from where on the
 * fish that face is: one painting runs across all the slices (scales, the lateral line, the spots, the gills), and the
 * inside of the mouth shows when the jaw drops. Four pixels to a model unit, four times finer than a vanilla block.
 *
 * <p>Run from the project: {@code java tools/FishModels.java}. Also writes front views of each kind to
 * build/fish-preview, to look at without the game. All of it is drawn here, nothing is copied from anywhere.
 */
public class FishModels {
	private static final Path ASSETS = Path.of("src/main/resources/assets/fairtrade");
	private static final Path ASSETS_121 = Path.of("versions/1.21.1/src/main/resources/assets/fairtrade");
	private static final Path PREVIEW = Path.of("build/fish-preview");
	/** Texture pixels to a model unit, and the size of each texture. */
	private static final int D = 4;
	private static final int T = 128;
	/** The fish's back lies on the plaque's board, its middle this high. */
	private static final double BACK = 14.5;
	private static final double MID = 8.75;

	enum Part {
		PLAQUE, BODY, HEAD, JAW, TAIL, HAT;

		String key() {
			return this.name().toLowerCase(Locale.ROOT);
		}
	}

	/** What a box is made of: how its faces are painted. */
	enum Stuff {
		SKIN, FIN, EYE, MOUTH, SPIKE, BARBEL, HAT_RED, HAT_WHITE, BOARD, FRAME, BRASS, BUTTON, HOUSING, SCREW
	}

	record Box(Part part, Stuff stuff, double x0, double y0, double z0, double x1, double y1, double z1) {
		Box {
			x0 = snap(x0);
			y0 = snap(y0);
			z0 = snap(z0);
			x1 = snap(x1);
			y1 = snap(y1);
			z1 = snap(z1);
		}

		boolean empty() {
			return this.x1 - this.x0 < 0.24 || this.y1 - this.y0 < 0.24 || this.z1 - this.z0 < 0.24;
		}
	}

	private static double snap(double v) {
		return Math.round(v * D) / (double) D;
	}

	/**
	 * A kind of fish.
	 *
	 * @param nose     where its snout is (x)
	 * @param base     where its body meets the tail
	 * @param tailEnd  where the tail fin ends
	 * @param height   half its height at the thickest
	 * @param depth    how far it stands out from the board at the thickest
	 * @param round    true: a ball (the pufferfish)
	 * @param tail     half the tail fin's height at its end
	 * @param fork     how deep the tail is notched, as a share of its length
	 * @param dorsal   the dorsal fins, each from and to (share of the length) and how tall
	 */
	record Kind(String name, double nose, double base, double tailEnd, double height, double depth, boolean round, double tail, double fork,
		double[][] dorsal, double[][] anal, int back, int belly, int fin, int spot, int iris) {
		double length() {
			return this.base - this.nose;
		}

		double t(double x) {
			return Math.clamp((x - this.nose) / this.length(), 0.0, 1.0);
		}

		/** How full the body is here, 0 to 1 (the tail's stalk ends at about a third). */
		double envelope(double x) {
			double t = this.t(x);
			if (this.round) {
				double d = (t - 0.5) / 0.56;
				return Math.max(0.34, Math.sqrt(Math.max(0.0, 1.0 - d * d)));
			}

			return t < 0.35 ? 0.5 + 0.5 * Math.sin(t / 0.35 * Math.PI / 2) : 1.0 - 0.66 * Math.pow((t - 0.35) / 0.65, 1.35);
		}

		double top(double x) {
			return MID + this.height * this.envelope(x);
		}

		double bottom(double x) {
			return MID - this.height * this.envelope(x) * 0.92;
		}

		double front(double x) {
			return BACK - this.depth * this.envelope(x);
		}

		double headLength() {
			return this.round ? 2.5 : Math.min(3.0, this.length() * 0.3);
		}

		/** Where the jaw hinges, and how high the mouth's line is. */
		double hinge() {
			return this.nose + this.headLength() * 0.78;
		}

		double mouth() {
			return MID - this.height * 0.18;
		}

		double eyeX() {
			return this.nose + (this.round ? 1.1 : 0.95);
		}

		double eyeY() {
			return MID + this.height * (this.round ? 0.35 : 0.3);
		}
	}

	private static final List<Kind> KINDS = List.of(
		new Kind("cod", 1.0, 11.5, 15.25, 2.5, 2.5, false, 2.6, 0.12,
			new double[][] {{0.3, 0.45, 1.4}, {0.5, 0.66, 1.2}, {0.72, 0.86, 1.0}}, new double[][] {{0.5, 0.68, 0.9}, {0.74, 0.88, 0.8}},
			0x6E6A3E, 0xE9E3CC, 0x857C50, 0x4E4A2A, 0xC9A23C),
		new Kind("salmon", 1.0, 11.75, 15.5, 2.25, 2.25, false, 2.6, 0.3,
			new double[][] {{0.38, 0.56, 1.5}, {0.86, 0.92, 0.6}}, new double[][] {{0.68, 0.82, 0.9}},
			0x5A6C78, 0xF0D7CF, 0xA4626A, 0x23262B, 0xD8A23A),
		new Kind("tropical", 2.0, 10.75, 14.0, 3.25, 1.75, false, 2.5, 0.0,
			new double[][] {{0.25, 0.85, 1.9}}, new double[][] {{0.45, 0.85, 1.6}},
			0x7A3FB0, 0xF2C12E, 0xF0B82A, 0x151515, 0xE0C030),
		new Kind("pufferfish", 2.5, 10.75, 13.0, 3.0, 2.75, true, 1.75, 0.0,
			new double[][] {{0.66, 0.84, 0.9}}, new double[][] {{0.66, 0.84, 0.7}},
			0xC8A548, 0xF3EBCF, 0xB49448, 0x6A4E22, 0x1E3A22),
		new Kind("golden", 1.0, 11.25, 15.0, 2.25, 2.25, false, 3.25, 0.35,
			new double[][] {{0.3, 0.75, 1.9}}, new double[][] {{0.55, 0.85, 1.4}},
			0xB8861B, 0xFFE38A, 0xF0B935, 0x8A5A0A, 0x2A1A08)
	);

	public static void main(String[] args) throws IOException {
		Files.createDirectories(PREVIEW);
		List<Box> plaque = plaque();
		Atlas plaqueAtlas = new Atlas();
		String plaqueElements = elements(plaque, plaqueAtlas, "plaque", null);
		ImageIO.write(plaqueAtlas.image, "png", ASSETS.resolve("textures/block/singing_fish_plaque.png").toFile());
		write(ASSETS.resolve("models/block/singing_fish.json"), model(plaqueElements, textures(false, null), ""));

		StringBuilder kindCases = new StringBuilder();
		for (Kind kind : KINDS) {
			List<Box> fish = fish(kind);
			Atlas atlas = new Atlas();
			// Every part's own model for the renderer, then the whole fish on its plaque for the item.
			List<String> partElements = new ArrayList<>();
			for (Part part : List.of(Part.BODY, Part.HEAD, Part.JAW, Part.TAIL, Part.HAT)) {
				String elements = elements(fish.stream().filter(b -> b.part() == part).toList(), atlas, "fish", kind);
				partElements.add(elements);
				write(ASSETS.resolve("models/block/singing_fish_" + kind.name() + "_" + part.key() + ".json"), model(elements, textures(true, kind), ""));
			}

			ImageIO.write(atlas.image, "png", ASSETS.resolve("textures/block/singing_fish_" + kind.name() + ".png").toFile());
			String whole = plaqueElements + ",\n" + String.join(",\n", partElements.subList(0, 4));
			write(ASSETS.resolve("models/item/singing_fish_" + kind.name() + ".json"), model(whole, textures(true, kind), DISPLAY));
			kindCases.append(String.format(Locale.ROOT, "%s\t\t\t{ \"when\": \"%s\", \"model\": %s }", kindCases.isEmpty() ? "" : ",\n", kind.name(), parts(kind)));
			preview(kind, plaque, plaqueAtlas, fish, atlas);
		}

		// The plain (crafted) fish: in the world its renderer draws the game's own fish; as an item, the plaque with the
		// game's own fish item on it (its texture by name, from the player's game: nothing of Mojang's in the mod).
		// Two models, as one model may take its textures from one atlas only: the game's items are in their own.
		write(ASSETS.resolve("models/item/singing_fish_plaque.json"), model(plaqueElements, textures(false, null), DISPLAY));
		StringBuilder plainCases = new StringBuilder();
		for (String[] plain : PLAIN) {
			String sprite = "\t\t{ \"from\": [2, 3, 14.4], \"to\": [14, 15, 14.4], \"faces\": { \"north\": { \"uv\": [0, 0, 16, 16], \"texture\": \"#sprite\" } } }";
			String textures = "{ \"sprite\": \"minecraft:item/" + plain[1] + "\", \"particle\": \"minecraft:item/" + plain[1] + "\" }";
			write(ASSETS.resolve("models/item/singing_fish_plain_" + plain[0] + ".json"), model(sprite, textures, DISPLAY));
			plainCases.append(String.format(Locale.ROOT, "%s\t\t\t\t\t{ \"when\": \"%s\", \"model\": { \"type\": \"minecraft:composite\", \"models\": [{ \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/singing_fish_plaque\" }, { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/singing_fish_plain_%s\" }] } }",
				plainCases.isEmpty() ? "" : ",\n", plain[0], plain[0]));
		}

		write(ASSETS.resolve("items/singing_fish.json"), """
			{
				"model": {
					"type": "minecraft:select",
					"property": "minecraft:block_state",
					"block_state_property": "fancy",
					"cases": [
						{ "when": "true", "model": {
							"type": "minecraft:select",
							"property": "minecraft:block_state",
							"block_state_property": "kind",
							"cases": [
			%s
							],
							"fallback": %s
						} }
					],
					"fallback": {
						"type": "minecraft:select",
						"property": "minecraft:block_state",
						"block_state_property": "kind",
						"cases": [
			%s
						],
						"fallback": %s
					}
				}
			}
			""".formatted(kindCases, parts(KINDS.get(0)), plainCases, parts(KINDS.get(4))));
		write(ASSETS_121.resolve("models/item/singing_fish.json"), "{\n\t\"parent\": \"fairtrade:item/singing_fish_cod\"\n}\n");
		StringBuilder states = new StringBuilder("{\n\t\"variants\": {\n");
		String[] facings = {"north", "east", "south", "west"};
		for (int i = 0; i < facings.length; i++) {
			states.append(String.format(Locale.ROOT, "\t\t\"facing=%s\": { \"model\": \"fairtrade:block/singing_fish\"%s }%s\n", facings[i],
				i == 0 ? "" : ", \"y\": " + (i * 90), i < facings.length - 1 ? "," : ""));
		}

		write(ASSETS.resolve("blockstates/singing_fish.json"), states.append("\t}\n}\n").toString());
	}

	/** The item definition's branch for one kind: its parts by the custom model data's number, else the whole fish. */
	private static String parts(Kind kind) {
		StringBuilder entries = new StringBuilder();
		String[] parts = {"body", "head", "jaw", "tail", "hat"};
		for (int i = 0; i < parts.length; i++) {
			entries.append(String.format(Locale.ROOT, "%s{ \"threshold\": %d, \"model\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:block/singing_fish_%s_%s\" } }",
				i == 0 ? "" : ", ", i + 1, kind.name(), parts[i]));
		}

		return String.format(Locale.ROOT, "{ \"type\": \"minecraft:range_dispatch\", \"property\": \"minecraft:custom_model_data\", \"entries\": [%s], "
			+ "\"fallback\": { \"type\": \"minecraft:model\", \"model\": \"fairtrade:item/singing_fish_%s\" } }", entries, kind.name());
	}

	// ---- Shapes -------------------------------------------------------------------------------------------------------

	/** The plaque: a dark frame on the wall, a varnished board on it, a brass label and the red button under the fish. */
	/** The plain fish: its kind and the game's item it shows as an item. A plain golden one isn't made: it falls back to the fancy. */
	private static final List<String[]> PLAIN = List.of(new String[] {"cod", "cod"}, new String[] {"salmon", "salmon"},
		new String[] {"tropical", "tropical_fish"}, new String[] {"pufferfish", "pufferfish"});

	private static List<Box> plaque() {
		List<Box> boxes = new ArrayList<>();
		boxes.add(new Box(Part.PLAQUE, Stuff.FRAME, 0.25, 2.5, 15.25, 15.75, 14.0, 16.0));
		boxes.add(new Box(Part.PLAQUE, Stuff.BOARD, 1.0, 3.25, 14.5, 15.0, 13.25, 15.25));
		boxes.add(new Box(Part.PLAQUE, Stuff.BRASS, 4.5, 3.5, 14.25, 10.0, 4.75, 14.5));
		boxes.add(new Box(Part.PLAQUE, Stuff.HOUSING, 11.25, 3.5, 14.25, 13.75, 5.0, 14.5));
		boxes.add(new Box(Part.PLAQUE, Stuff.BUTTON, 11.75, 3.75, 13.75, 13.25, 4.75, 14.25));
		for (double[] at : new double[][] {{1.25, 12.25}, {14.0, 12.25}, {1.25, 3.5}, {14.0, 3.5}}) {
			boxes.add(new Box(Part.PLAQUE, Stuff.SCREW, at[0], at[1], 14.25, at[0] + 0.75, at[1] + 0.75, 14.5));
		}

		return boxes;
	}

	private static List<Box> fish(Kind k) {
		List<Box> boxes = new ArrayList<>();
		double step = 0.5;
		// The body and the head, slice by slice; the front of the head splits along the mouth into head and jaw.
		for (double x = k.nose(); x < k.base() - 0.01; x += step) {
			double mid = x + step / 2;
			double top = k.top(mid);
			double bottom = k.bottom(mid);
			double front = k.front(mid);
			if (x < k.hinge() - 0.01) {
				boxes.add(new Box(Part.HEAD, Stuff.SKIN, x, k.mouth(), front, x + step, top, BACK));
				boxes.add(new Box(Part.JAW, Stuff.SKIN, x, bottom, front + 0.25, x + step, k.mouth(), BACK - 0.25));
				// The inside of the mouth: a dark lining just inside the lips, seen when the jaw drops.
				boxes.add(new Box(Part.HEAD, Stuff.MOUTH, x + 0.0, k.mouth() - 0.25, front + 0.5, x + step, k.mouth(), BACK - 0.5));
			} else if (x < k.nose() + k.headLength() - 0.01) {
				boxes.add(new Box(Part.HEAD, Stuff.SKIN, x, bottom, front, x + step, top, BACK));
			} else {
				boxes.add(new Box(Part.BODY, Stuff.SKIN, x, bottom, front, x + step, top, BACK));
			}
		}

		// The eye stands out of the head a little.
		double eyeFront = Math.min(k.front(k.eyeX() - 0.375), k.front(k.eyeX() + 0.375));
		boxes.add(new Box(Part.HEAD, Stuff.EYE, k.eyeX() - 0.375, k.eyeY() - 0.375, eyeFront - 0.25, k.eyeX() + 0.375, k.eyeY() + 0.375, eyeFront + 0.25));
		// Fins on the back and under the belly, thin, sitting in the middle of the fish's depth.
		fins(boxes, k, k.dorsal(), true);
		fins(boxes, k, k.anal(), false);
		// The pectoral fin, a flap on the side behind the gills.
		double px = k.nose() + k.headLength() + 0.25;
		boxes.add(new Box(Part.BODY, Stuff.FIN, px, MID - k.height() * 0.45, k.front(px + 0.6) - 0.25, px + 1.25, MID - k.height() * 0.1, k.front(px + 0.6)));
		if (k.name().equals("cod")) {
			// The barbel under the chin.
			boxes.add(new Box(Part.JAW, Stuff.BARBEL, k.nose() + 0.75, k.bottom(k.nose() + 1) - 0.5, k.front(k.nose() + 1) + 0.75, k.nose() + 1.0,
				k.bottom(k.nose() + 1) + 0.25, k.front(k.nose() + 1) + 1.0));
		}

		if (k.round()) {
			// Spikes all over, short ones on the top and bottom edges and dots standing out of the side.
			for (double x = k.nose() + 1.0; x < k.base() - 0.5; x += 1.0) {
				double mid = x + 0.125;
				boxes.add(new Box(Part.BODY, Stuff.SPIKE, x, k.top(mid) - 0.1, BACK - k.depth() * 0.6, x + 0.25, k.top(mid) + 0.5, BACK - k.depth() * 0.6 + 0.25));
				boxes.add(new Box(Part.BODY, Stuff.SPIKE, x, k.bottom(mid) - 0.5, BACK - k.depth() * 0.6, x + 0.25, k.bottom(mid) + 0.1, BACK - k.depth() * 0.6 + 0.25));
				for (double y = MID - k.height() * 0.6; y < MID + k.height() * 0.7; y += 1.25) {
					if (x > k.nose() + k.headLength()) {
						boxes.add(new Box(Part.BODY, Stuff.SPIKE, x, y, k.front(mid) - 0.25, x + 0.25, y + 0.25, k.front(mid) + 0.1));
					}
				}
			}
		}

		// The tail: the stalk tapers on, then the fin fans out (notched in the middle for a forked tail).
		double stalkEnd = k.base() + 1.0;
		for (double x = k.base(); x < stalkEnd - 0.01; x += step) {
			double share = 0.34 - 0.08 * (x - k.base());
			double half = k.height() * share;
			double depth = k.depth() * share;
			boxes.add(new Box(Part.TAIL, Stuff.SKIN, x, MID - half, BACK - depth * 1.2, x + step, MID + half, BACK - 0.25));
		}

		double finZ = BACK - k.depth() * 0.3;
		double length = k.tailEnd() - stalkEnd;
		for (double x = stalkEnd; x < k.tailEnd() - 0.01; x += step) {
			double t = (x + step / 2 - stalkEnd) / length;
			double half = k.height() * 0.28 + (k.tail() - k.height() * 0.28) * Math.pow(t, 0.8);
			double notch = k.fork() > 0 && t > 1 - k.fork() * 1.6 ? half * Math.min(1.0, (t - (1 - k.fork() * 1.6)) / (k.fork() * 1.6)) * 0.85 : 0;
			if (notch < 0.25) {
				boxes.add(new Box(Part.TAIL, Stuff.FIN, x, MID - half, finZ - 0.25, x + step, MID + half, finZ + 0.25));
			} else {
				boxes.add(new Box(Part.TAIL, Stuff.FIN, x, MID + notch, finZ - 0.25, x + step, MID + half, finZ + 0.25));
				boxes.add(new Box(Part.TAIL, Stuff.FIN, x, MID - half, finZ - 0.25, x + step, MID - notch, finZ + 0.25));
			}
		}

		// The holiday hat, on the head, its tip flopping back.
		double hx = k.nose() + k.headLength() * 0.55;
		double top = k.top(hx);
		double hz0 = BACK - k.depth() * 0.85;
		double hz1 = BACK - 0.25;
		boxes.add(new Box(Part.HAT, Stuff.HAT_WHITE, hx - 1.0, top - 0.25, hz0, hx + 1.0, top + 0.5, hz1));
		double[][] cone = {{0.85, 0.75, 0.0}, {0.65, 0.75, 0.25}, {0.45, 0.75, 0.6}, {0.3, 0.5, 1.0}};
		double y = top + 0.5;
		double zMid = (hz0 + hz1) / 2;
		for (double[] ring : cone) {
			double half = ring[0];
			double zHalf = Math.min(half, (hz1 - hz0) / 2 - 0.1);
			boxes.add(new Box(Part.HAT, Stuff.HAT_RED, hx - half + ring[2], y, zMid - zHalf, hx + half + ring[2], y + ring[1], zMid + zHalf));
			y += ring[1];
		}

		boxes.add(new Box(Part.HAT, Stuff.HAT_WHITE, hx + 1.0, y - 0.5, zMid - 0.5, hx + 2.0, y + 0.5, zMid + 0.5));
		boxes.removeIf(Box::empty);
		return boxes;
	}

	/** Fins along the top or the bottom edge, each a row of thin slices, tallest a third of the way along. */
	private static void fins(List<Box> boxes, Kind k, double[][] fins, boolean top) {
		double z = BACK - k.depth() * 0.45;
		for (double[] fin : fins) {
			double from = k.nose() + fin[0] * k.length();
			double to = k.nose() + fin[1] * k.length();
			for (double x = from; x < to - 0.01; x += 0.5) {
				double t = (x + 0.25 - from) / (to - from);
				double tall = fin[2] * (t < 0.3 ? 0.55 + 0.45 * t / 0.3 : 1.0 - 0.75 * (t - 0.3) / 0.7);
				double edge = top ? k.top(x + 0.25) : k.bottom(x + 0.25);
				if (top) {
					boxes.add(new Box(Part.BODY, Stuff.FIN, x, edge - 0.25, z - 0.25, x + 0.5, edge + tall, z + 0.25));
				} else {
					boxes.add(new Box(Part.BODY, Stuff.FIN, x, edge - tall, z - 0.25, x + 0.5, edge + 0.25, z + 0.25));
				}
			}
		}
	}

	// ---- Painting -----------------------------------------------------------------------------------------------------

	enum Face {
		NORTH, SOUTH, EAST, WEST, UP, DOWN
	}

	/** A face's colour at a point of the model (x, y, z in model units). */
	private static int paint(Box box, Face face, double x, double y, double z, Kind k) {
		int hash = hash(x, y, z, box.stuff().ordinal());
		return switch (box.stuff()) {
			case SKIN -> skin(k, box, face, x, y, hash);
			case FIN -> fin(k, box, x, y, hash);
			case EYE -> eye(k, box, face, x, y, hash);
			case MOUTH -> face == Face.UP || face == Face.DOWN ? (Math.abs(z - (box.z0() + box.z1()) / 2) < 0.4 ? 0xB04A55 : 0x5A1A20) : 0x3A1014;
			case SPIKE -> shade(0xEDE3C2, face == Face.NORTH ? 1.0 : 0.85, hash, 0.05);
			case BARBEL -> shade(k.belly(), 0.85, hash, 0.05);
			case HAT_RED -> shade(0xC62A2E, face == Face.UP ? 1.08 : face == Face.DOWN ? 0.7 : 0.95 - 0.1 * frac(x * 0.7 + y * 0.9), hash, 0.04);
			case HAT_WHITE -> shade(0xF4F1EA, (hash & 7) == 0 ? 0.88 : 1.0, hash, 0.04);
			case BOARD -> wood(0x7A4E2C, face, x, y, z, hash, true);
			case FRAME -> wood(0x4A2D18, face, x, y, z, hash, false);
			case BRASS -> brass(box, face, x, y, hash);
			case BUTTON -> button(box, face, x, y);
			case HOUSING -> shade(0x2A2624, face == Face.UP ? 1.2 : 1.0, hash, 0.05);
			case SCREW -> screw(box, face, x, y);
		};
	}

	private static int skin(Kind k, Box box, Face face, double x, double y, int hash) {
		double envelope = k.envelope(Math.min(x, k.base()));
		double top = MID + k.height() * envelope;
		double bottom = MID - k.height() * envelope * 0.92;
		double v = face == Face.UP ? 1.0 : face == Face.DOWN ? 0.0 : Math.clamp((y - bottom) / Math.max(0.5, top - bottom), 0.0, 1.0);
		double s = smooth(0.25, 0.82, v);
		int color = mix(k.belly(), k.back(), s);
		boolean head = x < k.nose() + k.headLength();
		switch (k.name()) {
			case "cod" -> {
				// Olive mottling over the back and sides.
				if (v > 0.35 && cell(x * 1.4, y * 1.6, 31) < 0.32) {
					color = mix(color, k.spot(), 0.55);
				}
			}
			case "salmon" -> {
				// A silver sheen along the side, small dark spots on the back, a rosy flush low down.
				color = mix(color, 0xD9DEE2, 0.35 * Math.exp(-Math.pow((v - 0.45) / 0.18, 2)));
				color = mix(color, 0xE88C8C, 0.3 * Math.exp(-Math.pow((v - 0.3) / 0.12, 2)));
				if (v > 0.55 && cell(x * 2.2, y * 2.2, 17) < 0.12) {
					color = k.spot();
				}
			}
			case "tropical" -> {
				// Violet at the front, fading into sunny yellow behind, with a dark streak through the eye.
				double t = k.t(x) + 0.08 * Math.sin(y * 1.3);
				color = mix(mix(0x7A3FB0, 0xA45BD0, v), mix(0xF2C12E, 0xFFE070, v), smooth(0.4, 0.62, t));
				if (Math.abs(y - (k.eyeY() + (x - k.eyeX()) * 0.35)) < 0.18 && x < k.nose() + 1.6) {
					color = 0x2A1638;
				}
			}
			case "pufferfish" -> {
				if (v > 0.4 && cell(x * 0.9, y * 0.9, 5) < 0.36) {
					color = mix(color, k.spot(), 0.7);
				}
			}
			case "golden" -> {
				color = mix(color, 0xFFF2B0, 0.25 * Math.exp(-Math.pow((v - 0.62) / 0.1, 2)));
			}
			default -> {
			}
		}

		if (!head && face != Face.UP && face != Face.DOWN) {
			// Scales: offset rows, each scale with a dark rim low and behind and a highlight high and in front.
			double row = Math.floor(y / 0.75);
			double fx = frac(x + (((int) row & 1) == 0 ? 0.0 : 0.5));
			double fy = frac(y / 0.75);
			// Each scale a disc whose edge shows on the side towards the tail, the next one tucked under it.
			double rim = Math.hypot((fx - 0.2) * 1.1, (fy - 0.5) * 1.2);
			if (rim > 0.62 && fx > 0.45) {
				color = shade(color, k.name().equals("golden") ? 0.8 : 0.88, 0, 0);
			} else if (rim < 0.28) {
				color = mix(color, 0xFFFFFF, k.name().equals("golden") ? 0.3 : 0.12);
			}

			// The lateral line.
			if (Math.abs(v - 0.6) < 0.045 && !k.name().equals("tropical")) {
				color = shade(color, 0.78, 0, 0);
			}
		}

		if (head && face != Face.UP && face != Face.DOWN) {
			// The gill cover's edge, a curve behind the eye, and darker lips at the snout.
			double gill = k.nose() + k.headLength() - 0.35 - 0.9 * Math.pow(v - 0.5, 2);
			if (Math.abs(x - gill) < 0.14 && v > 0.12 && v < 0.88) {
				color = shade(color, 0.62, 0, 0);
			} else if (x < gill && x > gill - 0.4) {
				color = mix(color, 0xFFFFFF, 0.08);
			}

			if (x < k.nose() + 0.3) {
				color = shade(color, 0.8, 0, 0);
			}
		}

		if (k.name().equals("golden") && (hash & 63) == 0) {
			color = 0xFFF8D8;
		}

		double light = switch (face) {
			case UP -> 1.06;
			case DOWN -> 0.8;
			default -> 1.0;
		};
		return shade(color, light, hash, 0.035);
	}

	private static int fin(Kind k, Box box, double x, double y, int hash) {
		// Rays: thin dark lines; the tail's run along it, the others up and down.
		boolean tail = box.part() == Part.TAIL;
		double ray = tail ? frac((y - MID) * 2.2 / Math.max(1.0, (x - k.base()) * 0.35 + 1.0)) : frac(x * 2.0);
		int color = k.fin();
		if (ray < 0.22) {
			color = shade(color, 0.7, 0, 0);
		}

		// Lighter towards the edge, as a fin is thinner there.
		double out = tail ? (x - k.base()) / Math.max(1.0, k.tailEnd() - k.base()) : Math.abs(y - MID) / (k.height() * 2.2);
		color = mix(color, 0xFFFFFF, Math.clamp(out, 0.0, 1.0) * (k.name().equals("golden") ? 0.4 : 0.22));
		if (k.name().equals("tropical") && out > 0.85) {
			color = 0x5A2A88;
		}

		return shade(color, 1.0, hash, 0.04);
	}

	private static int eye(Kind k, Box box, Face face, double x, double y, int hash) {
		if (face != Face.NORTH) {
			return shade(k.back(), 0.7, hash, 0.04);
		}

		double dx = x - k.eyeX();
		double dy = y - k.eyeY();
		double r = Math.sqrt(dx * dx + dy * dy);
		if (Math.hypot(dx + 0.12, dy - 0.12) < 0.09) {
			return 0xFFFFFF;
		}

		if (r < 0.17) {
			return 0x0A0A0A;
		}

		if (r < 0.3) {
			return shade(k.iris(), 0.9 + 0.4 * (dy + 0.3), hash, 0.04);
		}

		return r < 0.38 ? 0x1A1A1A : shade(mix(k.back(), 0x202020, 0.3), 1.0, hash, 0.04);
	}

	private static int wood(int base, Face face, double x, double y, double z, int hash, boolean board) {
		// Grain along the length, wavy, with darker late wood and a few knots; varnish catches the light up top.
		double wave = Math.sin(x * 0.9 + Math.sin(y * 0.7) * 1.2) * 0.6;
		double grain = frac((y + wave + noise(x * 0.3, y * 0.3) * 0.8) * 2.6);
		int color = base;
		if (grain < 0.18) {
			color = shade(color, 0.82, 0, 0);
		} else if (grain > 0.8) {
			color = mix(color, 0xFFFFFF, 0.06);
		}

		double knot = Math.hypot(x - 12.6, (y - 10.4) * 1.6);
		if (board && knot < 0.55) {
			color = shade(base, knot < 0.25 ? 0.6 : 0.75, 0, 0);
		}

		if (board && face == Face.NORTH) {
			// Bevel: a light top edge and a dark bottom edge on the board.
			if (y > 12.9) {
				color = mix(color, 0xFFFFFF, 0.15);
			} else if (y < 3.6) {
				color = shade(color, 0.75, 0, 0);
			}

			color = mix(color, 0xFFF2DC, 0.08 * Math.max(0.0, 1.0 - Math.hypot(x - 4, y - 11) / 6.0));
		}

		double light = switch (face) {
			case UP -> 1.1;
			case DOWN -> 0.7;
			case NORTH -> 1.0;
			default -> 0.85;
		};
		return shade(color, light, hash, 0.03);
	}

	private static int brass(Box box, Face face, double x, double y, int hash) {
		int color = 0xC9A44E;
		if (face == Face.NORTH) {
			boolean edge = x < box.x0() + 0.25 || x > box.x1() - 0.25 || y < box.y0() + 0.25 || y > box.y1() - 0.25;
			// Two engraved lines, as if words were cut in it.
			boolean line = !edge && (Math.abs(y - 4.375) < 0.12 || Math.abs(y - 3.95) < 0.1 && x > 5.5 && x < 9.0) && frac(x * 1.6) < 0.7;
			color = edge ? 0xE6C873 : line ? 0x6E5420 : color;
			color = mix(color, 0xFFFFFF, 0.25 * Math.max(0.0, 1.0 - Math.abs(x - y - 2.0)));
		} else {
			color = shade(color, 0.75, 0, 0);
		}

		return shade(color, 1.0, hash, 0.03);
	}

	private static int button(Box box, Face face, double x, double y) {
		if (face != Face.NORTH) {
			return 0x8E1A1E;
		}

		double dx = x - (box.x0() + box.x1()) / 2;
		double dy = y - (box.y0() + box.y1()) / 2;
		if (Math.hypot(dx + 0.25, dy - 0.15) < 0.2) {
			return 0xFF9A9A;
		}

		return Math.abs(dx) > 0.5 || Math.abs(dy) > 0.3 ? 0xA01E22 : 0xD8302F;
	}

	private static int screw(Box box, Face face, double x, double y) {
		double dx = x - (box.x0() + box.x1()) / 2;
		double dy = y - (box.y0() + box.y1()) / 2;
		if (face == Face.NORTH && Math.abs(dx + dy) < 0.1) {
			return 0x5A4618;
		}

		return face == Face.NORTH ? 0xD9B860 : 0x9A7A30;
	}

	// ---- Texture atlas and model files --------------------------------------------------------------------------------

	/** Hands out patches of one texture, row by row, and paints them. */
	private static final class Atlas {
		final BufferedImage image = new BufferedImage(T, T, BufferedImage.TYPE_INT_ARGB);
		int x;
		int y;
		int rowHeight;

		int[] place(int w, int h) {
			if (this.x + w > T) {
				this.x = 0;
				this.y += this.rowHeight;
				this.rowHeight = 0;
			}

			if (this.y + h > T) {
				throw new IllegalStateException("the texture is full");
			}

			int[] at = {this.x, this.y};
			this.x += w;
			this.rowHeight = Math.max(this.rowHeight, h);
			return at;
		}
	}

	private record Patch(Box box, Face face, int w, int h) {
	}

	private static String elements(List<Box> boxes, Atlas atlas, String texture, Kind kind) {
		// The tallest patches first, so the rows waste little.
		List<Patch> patches = new ArrayList<>();
		for (Box box : boxes) {
			for (Face face : Face.values()) {
				int[] size = size(box, face);
				patches.add(new Patch(box, face, size[0], size[1]));
			}
		}

		patches.sort(Comparator.comparingInt((Patch p) -> -p.h()).thenComparingInt(p -> -p.w()));
		java.util.Map<Patch, int[]> placed = new java.util.HashMap<>();
		for (Patch patch : patches) {
			int[] at = atlas.place(patch.w(), patch.h());
			placed.put(patch, at);
			for (int i = 0; i < patch.w(); i++) {
				for (int j = 0; j < patch.h(); j++) {
					double[] point = point(patch.box(), patch.face(), (i + 0.5) / D, (j + 0.5) / D);
					atlas.image.setRGB(at[0] + i, at[1] + j, 0xFF000000 | paint(patch.box(), patch.face(), point[0], point[1], point[2], kind));
				}
			}
		}

		List<String> out = new ArrayList<>();
		for (Box box : boxes) {
			StringBuilder faces = new StringBuilder();
			for (Face face : Face.values()) {
				Patch patch = patches.stream().filter(p -> p.box() == box && p.face() == face).findFirst().orElseThrow();
				int[] at = placed.get(patch);
				faces.append(String.format(Locale.ROOT, "%s\"%s\": { \"uv\": [%s, %s, %s, %s], \"texture\": \"#%s\" }", faces.isEmpty() ? "" : ", ",
					face.name().toLowerCase(Locale.ROOT), uv(at[0]), uv(at[1]), uv(at[0] + patch.w()), uv(at[1] + patch.h()), texture));
			}

			out.add(String.format(Locale.ROOT, "\t\t{ \"from\": [%s, %s, %s], \"to\": [%s, %s, %s], \"faces\": { %s } }",
				num(box.x0()), num(box.y0()), num(box.z0()), num(box.x1()), num(box.y1()), num(box.z1()), faces));
		}

		return String.join(",\n", out);
	}

	/** A face's patch in pixels, across and down as the face's texture runs. */
	private static int[] size(Box b, Face face) {
		double w = switch (face) {
			case NORTH, SOUTH, UP, DOWN -> b.x1() - b.x0();
			case EAST, WEST -> b.z1() - b.z0();
		};
		double h = switch (face) {
			case UP, DOWN -> b.z1() - b.z0();
			default -> b.y1() - b.y0();
		};
		return new int[] {(int) Math.round(w * D), (int) Math.round(h * D)};
	}

	/**
	 * The model point under a face's texture at (u, v) units from its top left, the way Minecraft lays a face's texture:
	 * north is seen from the north (x runs right to left), south from the south, east from the east (z right to left),
	 * west from the west, up from above (north at the top), down from below (south at the top).
	 */
	private static double[] point(Box b, Face face, double u, double v) {
		return switch (face) {
			case NORTH -> new double[] {b.x1() - u, b.y1() - v, b.z0()};
			case SOUTH -> new double[] {b.x0() + u, b.y1() - v, b.z1()};
			case EAST -> new double[] {b.x1(), b.y1() - v, b.z1() - u};
			case WEST -> new double[] {b.x0(), b.y1() - v, b.z0() + u};
			case UP -> new double[] {b.x0() + u, b.y1(), b.z0() + v};
			case DOWN -> new double[] {b.x0() + u, b.y0(), b.z1() - v};
		};
	}

	private static String uv(int pixels) {
		return num(pixels * 16.0 / T);
	}

	private static String num(double v) {
		String text = String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "");
		return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
	}

	private static String textures(boolean fish, Kind kind) {
		String plaque = "\"plaque\": \"fairtrade:block/singing_fish_plaque\"";
		if (!fish) {
			return "{ " + plaque + ", \"particle\": \"fairtrade:block/singing_fish_plaque\" }";
		}

		return "{ " + plaque + ", \"fish\": \"fairtrade:block/singing_fish_" + kind.name() + "\", \"particle\": \"fairtrade:block/singing_fish_plaque\" }";
	}

	private static String model(String elements, String textures, String display) {
		return "{\n\t\"ambientocclusion\": false,\n\t\"textures\": " + textures + ",\n\t\"elements\": [\n" + elements + "\n\t]" + display + "\n}\n";
	}

	/** The whole fish as an item: seen from the front in the inventory, standing on the ground, hung in a frame. */
	private static final String DISPLAY = """
		,
			"display": {
				"gui": { "rotation": [10, 160, 0], "translation": [0, 0, 0], "scale": [0.72, 0.72, 0.72] },
				"ground": { "translation": [0, 3, 0], "scale": [0.3, 0.3, 0.3] },
				"fixed": { "rotation": [0, 180, 0], "translation": [0, 0, -7], "scale": [0.9, 0.9, 0.9] },
				"thirdperson_righthand": { "rotation": [75, 180, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375] },
				"firstperson_righthand": { "rotation": [0, 160, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4] },
				"firstperson_lefthand": { "rotation": [0, 200, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4] }
			}""";

	private static void write(Path path, String text) throws IOException {
		Files.createDirectories(path.getParent());
		Files.writeString(path, text);
	}

	// ---- Preview ------------------------------------------------------------------------------------------------------

	/** The front of the plaque and the fish, 16 pixels to a unit, the nearest face on top: to look at without the game. */
	private static void preview(Kind kind, List<Box> plaque, Atlas plaqueAtlas, List<Box> fish, Atlas atlas) throws IOException {
		int scale = 16;
		BufferedImage image = new BufferedImage(16 * scale, 16 * scale, BufferedImage.TYPE_INT_ARGB);
		double[][] depth = new double[16 * scale][16 * scale];
		for (double[] row : depth) {
			java.util.Arrays.fill(row, Double.MAX_VALUE);
		}

		List<Box> all = new ArrayList<>(plaque);
		all.addAll(fish.stream().filter(b -> b.part() != Part.HAT).toList());
		for (Box box : all) {
			for (int px = 0; px < 16 * scale; px++) {
				for (int py = 0; py < 16 * scale; py++) {
					// Seen from the north: the image's left is the model's east (x = 16).
					double x = 16 - (px + 0.5) / scale;
					double y = 16 - (py + 0.5) / scale;
					if (x < box.x0() || x > box.x1() || y < box.y0() || y > box.y1() || box.z0() >= depth[px][py]) {
						continue;
					}

					depth[px][py] = box.z0();
					image.setRGB(px, py, 0xFF000000 | paint(box, Face.NORTH, x, y, box.z0(), box.part() == Part.PLAQUE ? null : kind));
				}
			}
		}

		ImageIO.write(image, "png", PREVIEW.resolve(kind.name() + ".png").toFile());
	}

	// ---- Helpers ------------------------------------------------------------------------------------------------------

	private static int hash(double x, double y, double z, int salt) {
		int h = (int) Math.floor(x * D * 4) * 73856093 ^ (int) Math.floor(y * D * 4) * 19349663 ^ (int) Math.floor(z * D * 4) * 83492791 ^ salt * 2654435;
		h ^= h >>> 13;
		h *= 0x5bd1e995;
		return h ^ (h >>> 15);
	}

	/** A value 0 to 1 that stays the same over a cell of the grid: for spots. */
	private static double cell(double x, double y, int salt) {
		int h = hash(Math.floor(x), Math.floor(y), salt, 7);
		return (h & 0xFFFF) / 65535.0;
	}

	private static double noise(double x, double y) {
		double x0 = Math.floor(x);
		double y0 = Math.floor(y);
		double fx = smooth(0, 1, x - x0);
		double fy = smooth(0, 1, y - y0);
		double a = cell(x0, y0, 3);
		double b = cell(x0 + 1, y0, 3);
		double c = cell(x0, y0 + 1, 3);
		double d = cell(x0 + 1, y0 + 1, 3);
		return a + (b - a) * fx + (c - a) * fy + (a - b - c + d) * fx * fy;
	}

	private static double frac(double v) {
		return v - Math.floor(v);
	}

	private static double smooth(double from, double to, double v) {
		double t = Math.clamp((v - from) / (to - from), 0.0, 1.0);
		return t * t * (3 - 2 * t);
	}

	private static int mix(int a, int b, double t) {
		t = Math.clamp(t, 0.0, 1.0);
		int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return r << 16 | g << 8 | bl;
	}

	/** Brighter or darker by a factor, with a little grain of its own from the hash. */
	private static int shade(int color, double factor, int hash, double grain) {
		double f = factor * (1.0 + grain * (((hash >>> 8) & 255) / 127.5 - 1.0));
		int r = (int) Math.clamp(Math.round(((color >> 16) & 255) * f), 0, 255);
		int g = (int) Math.clamp(Math.round(((color >> 8) & 255) * f), 0, 255);
		int b = (int) Math.clamp(Math.round((color & 255) * f), 0, 255);
		return r << 16 | g << 8 | b;
	}
}
