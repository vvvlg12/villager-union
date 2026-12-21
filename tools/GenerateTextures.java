import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;

import javax.imageio.ImageIO;

/**
 * Generates the placeholder textures. Run from the project root:
 *   java tools/GenerateTextures.java [name...]
 * Without names it writes the labor contract and the placard ("petition", "union_tablet" and "order_ticket" only when named). The ledger was finished by hand in Aseprite: it is
 * written only when named ("ledger"), which overwrites the drawn one. The pictures on rally placards' boards are
 * written only when named ("boards"), so drawn ones put in their place stay. The shop sign and the market board have
 * drawn textures and are not generated.
 */
public class GenerateTextures {
	private static final String ROOT = "src/main/resources/assets/fairtrade/textures/";

	private static final int PAPER = 0xFFF1EAD6;
	private static final int FRAME = 0xFF7A5230;
	private static final int INK = 0xFF3A3A3A;
	private static final int RED = 0xFFC0392B;
	private static final int SKIN = 0xFFBD8B72;
	private static final int SKIN_DARK = 0xFF9C6B57;
	private static final int NOSE_TIP = 0xFF7A4E3E;
	private static final int BROW = 0xFF4A3426;
	private static final int ROBE = 0xFF5C3A24;
	private static final int IRON = 0xFF6B6B6B;

	public static void main(String[] args) throws IOException {
		List<String> names = args.length > 0 ? List.of(args) : List.of("labor_contract", "placard");
		for (String name : names) {
			switch (name) {
				case "ledger" -> write(ledger(), "item/ledger.png");
				case "labor_contract" -> write(laborContract(), "item/labor_contract.png");
				case "placard" -> write(placard(), "item/placard.png");
				case "petition" -> write(petition(), "item/petition.png");
				case "union_tablet" -> write(unionTablet(), "item/union_tablet.png");
				case "work_schedule" -> write(workSchedule(), "item/work_schedule.png");
				case "order_ticket" -> {
					write(orderTicket(), "item/order_ticket.png");
					write(orderTicketDone(), "item/order_ticket_done.png");
				}
				case "boards" -> {
					write(prisonersBoard(), "block/placard/prisoners.png");
					write(overworkBoard(), "block/placard/overwork.png");
					write(killingBoard(), "block/placard/killing.png");
					write(emeraldBoard(), "block/placard/emerald.png");
					write(fistBoard(), "block/placard/fist.png");
					write(childrenBoard(), "block/placard/children.png");
					write(flagCloth(), "block/placard/flag.png");
					write(board(PAPER), "block/placard/culprit.png");
					write(noSign(), "block/placard/no_sign.png");
				}
				case "sign_days" -> {
					write(signWord("block/shop_sign.png", "BUY", 0xFFF2C14E, 0xFFB8862A), "block/shop_sign_market.png");
					write(signWord("block/shop_sign.png", "OFF", 0xFF8AB4FF, 0xFF5A7FC4), "block/shop_sign_day_off.png");
				}
				case "fish_board" -> write(fishBoard(), "block/placard/fish.png");
				case "song_sheet" -> write(songSheet(), "item/song_sheet.png");
				case "calendar" -> write(calendar(), "block/calendar.png");
				default -> System.out.println("unknown texture " + name);
			}
		}
	}

	/**
	 * A placard's board: 18x11 in the top left of a 32x16 image (sizes the texture atlas takes without losing its
	 * mipmaps), a frame round a plain field.
	 */
	private static BufferedImage board(int field) {
		BufferedImage image = new BufferedImage(32, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y <= 10; y++) {
			for (int x = 0; x <= 17; x++) {
				boolean frame = x == 0 || x == 17 || y == 0 || y == 10;
				image.setRGB(x, y, frame ? FRAME : field);
			}
		}

		return image;
	}

	private static void paint(BufferedImage image, int color, int[][] pixels) {
		for (int[] p : pixels) {
			image.setRGB(p[0], p[1], color);
		}
	}

	private static void fill(BufferedImage image, int color, int x0, int y0, int x1, int y1) {
		for (int y = y0; y <= y1; y++) {
			for (int x = x0; x <= x1; x++) {
				image.setRGB(x, y, color);
			}
		}
	}

	/** A villager's face, unibrow and long nose, behind iron bars. */
	private static BufferedImage prisonersBoard() {
		BufferedImage image = board(PAPER);
		fill(image, SKIN, 5, 2, 12, 8);
		fill(image, ROBE, 4, 9, 13, 9);
		fill(image, BROW, 5, 3, 12, 3);
		paint(image, 0xFF2E7D32, new int[][] {{6, 4}, {11, 4}});
		fill(image, SKIN_DARK, 8, 4, 9, 7);
		fill(image, NOSE_TIP, 8, 8, 9, 8);
		// The bars in front of it, the two middle ones across the face.
		for (int x : new int[] {1, 4, 7, 10, 13, 16}) {
			fill(image, IRON, x, 1, x, 9);
		}

		fill(image, IRON, 1, 1, 16, 1);
		return image;
	}

	/** Two children of the village, small faces over small robes, in a cage with a bar between them. */
	private static BufferedImage childrenBoard() {
		BufferedImage image = board(PAPER);
		for (int x0 : new int[] {2, 11}) {
			fill(image, SKIN, x0, 3, x0 + 4, 6);
			paint(image, 0xFF2E7D32, new int[][] {{x0 + 1, 4}, {x0 + 3, 4}});
			paint(image, SKIN_DARK, new int[][] {{x0 + 2, 4}, {x0 + 2, 5}});
			paint(image, NOSE_TIP, new int[][] {{x0 + 2, 6}});
			fill(image, ROBE, x0, 7, x0 + 4, 9);
		}

		for (int x : new int[] {1, 8, 9, 16}) {
			fill(image, IRON, x, 1, x, 9);
		}

		fill(image, IRON, 1, 1, 16, 1);
		return image;
	}

	/** A singing fish, a note out of its mouth, struck through in red: the villagers' protest against the fish. */
	private static BufferedImage fishBoard() {
		BufferedImage image = board(PAPER);
		int scale = 0xFF6F8FA6;
		int belly = 0xFFC9D6DE;
		fill(image, scale, 5, 4, 11, 7);
		fill(image, scale, 6, 3, 10, 3);
		fill(image, belly, 6, 7, 10, 8);
		fill(image, scale, 12, 5, 12, 6);
		fill(image, scale, 13, 4, 14, 7);
		fill(image, scale, 15, 3, 15, 8);
		paint(image, INK, new int[][] {{6, 5}, {4, 6}});
		paint(image, RED, new int[][] {{5, 6}});
		// The note it sings, up and to the left.
		fill(image, INK, 3, 1, 3, 3);
		fill(image, INK, 2, 3, 2, 3);
		paint(image, INK, new int[][] {{4, 1}});
		// Struck through.
		for (int i = 0; i <= 8; i++) {
			int x = 4 + i;
			int y = 9 - i;
			fill(image, RED, x, Math.max(1, y), x + 1, Math.max(1, y));
		}

		return image;
	}

	/** A child's little flag: red, an emerald in the middle, the free edge darker. */
	private static BufferedImage flagCloth() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		fill(image, RED, 0, 0, 7, 6);
		fill(image, 0xFF8E2A20, 7, 0, 7, 6);
		fill(image, 0xFF17DD62, 3, 1, 4, 1);
		fill(image, 0xFF17DD62, 2, 2, 5, 4);
		fill(image, 0xFF17DD62, 3, 5, 4, 5);
		paint(image, 0xFFB4FFD0, new int[][] {{3, 2}});
		paint(image, 0xFF0B8A3A, new int[][] {{5, 4}, {4, 5}});
		return image;
	}

	/** A clock and a red exclamation mark: too many hours. */
	private static BufferedImage overworkBoard() {
		BufferedImage image = board(PAPER);
		fill(image, 0xFFFFFFFF, 3, 2, 9, 8);
		fill(image, INK, 4, 1, 8, 1);
		fill(image, INK, 4, 9, 8, 9);
		fill(image, INK, 2, 3, 2, 7);
		fill(image, INK, 10, 3, 10, 7);
		paint(image, INK, new int[][] {{3, 2}, {9, 2}, {3, 8}, {9, 8}});
		// The hands, at three.
		fill(image, INK, 6, 3, 6, 5);
		fill(image, INK, 7, 5, 8, 5);
		fill(image, RED, 13, 1, 14, 6);
		fill(image, RED, 13, 8, 14, 9);
		return image;
	}

	/** A gravestone on the grass. */
	private static BufferedImage killingBoard() {
		BufferedImage image = board(PAPER);
		fill(image, 0xFF8A8A8A, 7, 2, 9, 2);
		fill(image, 0xFF8A8A8A, 6, 3, 10, 8);
		fill(image, 0xFF5E5E5E, 10, 3, 10, 8);
		fill(image, INK, 8, 4, 8, 7);
		fill(image, INK, 7, 5, 9, 5);
		fill(image, 0xFF5DA03A, 1, 9, 16, 9);
		paint(image, RED, new int[][] {{4, 8}, {13, 8}});
		return image;
	}

	/** An emerald and a red arrow down: lower the prices. */
	private static BufferedImage emeraldBoard() {
		BufferedImage image = board(PAPER);
		fill(image, 0xFF17DD62, 4, 2, 5, 2);
		fill(image, 0xFF17DD62, 3, 3, 6, 6);
		fill(image, 0xFF17DD62, 4, 7, 5, 7);
		paint(image, 0xFFB4FFD0, new int[][] {{4, 3}});
		paint(image, 0xFF0B8A3A, new int[][] {{6, 6}, {5, 7}});
		fill(image, RED, 11, 2, 12, 5);
		fill(image, RED, 9, 6, 14, 6);
		fill(image, RED, 10, 7, 13, 7);
		fill(image, RED, 11, 8, 12, 8);
		return image;
	}

	/** A raised fist on red. */
	private static BufferedImage fistBoard() {
		BufferedImage image = board(RED);
		// Four fingers, two pixels each, the parts between them darker; the thumb across under them; the wrist and the
		// sleeve below.
		fill(image, SKIN, 6, 1, 11, 1);
		fill(image, SKIN, 5, 2, 12, 6);
		fill(image, SKIN_DARK, 7, 2, 7, 3);
		fill(image, SKIN_DARK, 9, 2, 9, 3);
		fill(image, SKIN_DARK, 11, 2, 11, 3);
		fill(image, SKIN_DARK, 5, 4, 10, 4);
		paint(image, SKIN_DARK, new int[][] {{10, 5}});
		fill(image, SKIN_DARK, 6, 6, 11, 6);
		fill(image, SKIN, 7, 7, 10, 7);
		fill(image, ROBE, 6, 8, 11, 9);
		// Outlined, to stand out from the red.
		for (int y = 1; y <= 9; y++) {
			for (int x = 1; x <= 16; x++) {
				if (image.getRGB(x, y) == RED && (isArm(image, x - 1, y) || isArm(image, x + 1, y) || isArm(image, x, y - 1)
					|| isArm(image, x, y + 1))) {
					image.setRGB(x, y, INK);
				}
			}
		}

		// Notches between the knuckles.
		paint(image, INK, new int[][] {{7, 1}, {9, 1}, {11, 1}});
		return image;
	}

	private static boolean isArm(BufferedImage image, int x, int y) {
		int color = image.getRGB(x, y);
		return color == SKIN || color == SKIN_DARK || color == ROBE;
	}

	/** A red ring with a stroke across, laid over the culprit's face. */
	private static BufferedImage noSign() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < 16; y++) {
			for (int x = 0; x < 16; x++) {
				double dx = x - 7.5;
				double dy = y - 7.5;
				double r = Math.sqrt(dx * dx + dy * dy);
				boolean ring = r >= 6.0 && r <= 7.9;
				boolean stroke = r < 6.0 && Math.abs(dx - dy) <= 1.0;
				if (ring || stroke) {
					image.setRGB(x, y, RED);
				}
			}
		}

		return image;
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

	/**
	 * Draws a picture from rows of characters: each character is looked up in the palette ('.' is transparent).
	 * The palette is pairs of a character and a colour.
	 */
	private static BufferedImage art(String[] rows, Object... palette) {
		java.util.Map<Character, Integer> colors = new java.util.HashMap<>();
		for (int i = 0; i < palette.length; i += 2) {
			colors.put((Character) palette[i], (Integer) palette[i + 1]);
		}

		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 0; y < rows.length; y++) {
			if (rows[y].length() != 16) {
				throw new IllegalArgumentException("row " + y + " is " + rows[y].length() + " wide");
			}

			for (int x = 0; x < 16; x++) {
				char c = rows[y].charAt(x);
				if (c != '.') {
					image.setRGB(x, y, colors.get(c));
				}
			}
		}

		return image;
	}

	/** A signed contract: a sheet with a heading and lines, a signature in blue ink and an emerald wax seal on a red ribbon. */
	private static BufferedImage laborContract() {
		return art(new String[] {
				"................",
				"..oooooooooooo..",
				"..oPPPPPPPPPPo..",
				"..oPhhhhhhhPso..",
				"..oPppppppppso..",
				"..oPllllllppso..",
				"..oPppppppppso..",
				"..oPlllllllpso..",
				"..oPppppppppso..",
				"..oPllllpppeee..",
				"..oPppppppeGGge.",
				"..oPpippppeGgge.",
				"..oPipiiipegggE.",
				"..oPppppppsEEE..",
				"..ooooooooobob..",
				"...........b.b..",
		},
				'o', 0xFF5A4630, 'P', 0xFFFFF8E6, 'p', 0xFFF3E9CF, 's', 0xFFD9C9A3, 'h', 0xFF3B3226,
				'l', 0xFF9A8A70, 'i', 0xFF27306B, 'G', 0xFF7DF0A4, 'g', 0xFF17B552, 'e', 0xFF0E7A36,
				'E', 0xFF0A5527, 'b', 0xFFB8322A);
	}

	/**
	 * A special order's ticket, in the labor contract's style: a form with a heading, lines, a tear-off line and a blue
	 * signature, and a gold seal with a pale star on a blue ribbon (the contract's is emerald on red).
	 */
	private static BufferedImage orderTicket() {
		return art(new String[] {
				"................",
				"..oooooooooooo..",
				"..oPPPPPPPPPPo..",
				"..oPhhhhhhhPso..",
				"..oPppppppppso..",
				"..oPllllllppso..",
				"..oPppppppppso..",
				"..oPlllllllpso..",
				"..odpdpdpdpdso..",
				"..oPllllpppYYY..",
				"..oPppppppYyGyY.",
				"..oPpippppYGGGY.",
				"..oPipiiipYyGyY.",
				"..oPppppppsYYY..",
				"..oooooooooBoB..",
				"...........B.B..",
		},
				'o', 0xFF5A4630, 'P', 0xFFFFF8E6, 'p', 0xFFF3E9CF, 's', 0xFFD9C9A3, 'h', 0xFF3B3226,
				'l', 0xFF9A8A70, 'i', 0xFF27306B, 'd', 0xFFB8AE92, 'y', 0xFFE8B83A, 'G', 0xFFFFF3B0,
				'Y', 0xFF9C6E14, 'B', 0xFF2B5DB8);
	}

	/** The ticket of a collected order: the same, with a red DONE stamp across it at a slant. */
	private static BufferedImage orderTicketDone() {
		BufferedImage image = orderTicket();
		// The stamp's frame, rising to the right, and its word as a dotted line along the middle.
		paint(image, 0xFFC0392B, new int[][] {
			{4, 4}, {5, 4}, {6, 4}, {7, 4}, {8, 3}, {9, 3}, {10, 3}, {11, 3}, {12, 3},
			{4, 8}, {5, 8}, {6, 8}, {7, 8}, {8, 7}, {9, 7}, {10, 7}, {11, 7}, {12, 7},
			{4, 5}, {4, 6}, {4, 7}, {12, 4}, {12, 5}, {12, 6}
		});
		paint(image, 0xFFD9544A, new int[][] {{6, 6}, {7, 6}, {9, 5}, {10, 5}});
		return image;
	}

	/** The work schedule: a calendar sheet on two rings with a red heading, crossed-out days and a gold clock. */
	/** A sheet of music for the singing fish: a curled paper, a staff of five lines, notes on it and a little fish mark. */
	private static BufferedImage songSheet() {
		return art(new String[] {
				"................",
				"..oooooooooooo..",
				"..oPppppppppso..",
				"..oPllllllllso..",
				"..oPpppxpppnso..",
				"..oPllxlllnlso..",
				"..oPpxxppnnpso..",
				"..oPlxxllnnlso..",
				"..oPppppppppso..",
				"..oPllllllllso..",
				"..oPppnppxppso..",
				"..oPlnnlxxlbbo..",
				"..oPpnnpxxbbbb..",
				"..oPpppppppbbo..",
				"..oooooooooo....",
				"................",
		},
				'o', 0xFF4A3A2A, 'P', 0xFFFFF8E6, 'p', 0xFFF3E9CF, 's', 0xFFD9C9A3, 'l', 0xFFB9AA88,
				'x', 0xFF2A2420, 'n', 0xFF3B3226, 'b', 0xFF5E9BC2);
	}

	private static BufferedImage workSchedule() {
		return art(new String[] {
				".....m....m.....",
				"..oooMooooMooo..",
				"..oRRRRRRRRRRo..",
				"..orrrrrrrrrro..",
				"..oPppppppppso..",
				"..oPxpxpxpppso..",
				"..oPppppppppso..",
				"..oPxpxpgpgpso..",
				"..oPppppppppso..",
				"..oPgpgpppyyyy..",
				"..oPpppppywwkwY.",
				"..oPgpgppywwkwY.",
				"..oPpppppywwkkY.",
				"..oPpppppywwwwY.",
				"..ooooooooYYYY..",
				"................",
		},
				'o', 0xFF4A3A2A, 'P', 0xFFFFF8E6, 'p', 0xFFF3E9CF, 's', 0xFFD9C9A3, 'R', 0xFFD9544A,
				'r', 0xFFA82A22, 'x', 0xFF3B3226, 'g', 0xFFB9AA88, 'm', 0xFFC8C8C8, 'M', 0xFF6E6E6E,
				'y', 0xFFF0C445, 'Y', 0xFF9C6E14, 'w', 0xFFFFF6DA, 'k', 0xFF2A2A2A);
	}

	/** The petition the villagers hand a player: a sheet rolled at the top, a red heading, lines and a blue signature. */
	private static BufferedImage petition() {
		BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
		for (int y = 2; y <= 14; y++) {
			for (int x = 3; x <= 12; x++) {
				boolean edge = x == 3 || x == 12 || y == 14;
				image.setRGB(x, y, edge ? 0xFFB8AE92 : 0xFFF1E4C3);
			}
		}

		// The roll along the top.
		fill(image, 0xFFB8AE92, 2, 1, 13, 1);
		fill(image, 0xFFD8C392, 2, 2, 13, 2);
		image.setRGB(2, 2, 0xFFB8AE92);
		image.setRGB(13, 2, 0xFFB8AE92);

		fill(image, RED, 5, 4, 10, 4);
		fill(image, 0xFF6F6A60, 5, 6, 10, 6);
		fill(image, 0xFF6F6A60, 5, 8, 10, 8);
		fill(image, 0xFF6F6A60, 5, 10, 8, 10);
		paint(image, 0xFF1D2C78, new int[][] {{5, 13}, {6, 12}, {7, 13}, {8, 12}, {9, 12}, {10, 13}});
		return image;
	}

	/**
	 * The union tablet: a wide slate in a wooden frame with a bar chart in chalk, the tallest bar in red chalk (the
	 * rally), smudges on the slate and a stick of chalk on the bottom rail.
	 */
	private static BufferedImage unionTablet() {
		return art(new String[] {
				"................",
				"................",
				"oooooooooooooooo",
				"oLLLLLLLLLLLLLWo",
				"oLBBBBBBBBBBBBWo",
				"oLBcBBBBBBBRRBWo",
				"oLBcBBBBBBBRRBWo",
				"oLBcBBBBCCBRRBWo",
				"oLBcBbBBCCBRRBWo",
				"oLBcBCCBCCBRRBWo",
				"oLBcBCCBCCBRRBWo",
				"oLBccccccccccBWo",
				"oLBBbBBBBBBBbBWo",
				"oWWWWWWkkWWWWWwo",
				"oooooooooooooooo",
				"................",
		},
				'o', 0xFF2B1D12, 'L', 0xFFB07A48, 'W', 0xFF8E5F35, 'w', 0xFF6B4423, 'B', 0xFF2F3B36,
				'b', 0xFF46544D, 'C', 0xFFE8EDE6, 'c', 0xFFAAB5AE, 'R', 0xFFE07A6E, 'k', 0xFFF4F4EE);
	}

	/** 3x5 chalk letters for the shop sign's day words. */
	private static final java.util.Map<Character, String[]> LETTERS = java.util.Map.of(
		'B', new String[] {"##.", "#.#", "##.", "#.#", "##."},
		'U', new String[] {"#.#", "#.#", "#.#", "#.#", "###"},
		'Y', new String[] {"#.#", "#.#", ".#.", ".#.", ".#."},
		'O', new String[] {"###", "#.#", "#.#", "#.#", "###"},
		'F', new String[] {"###", "#..", "##.", "#..", "#.."}
	);

	/**
	 * The shop sign with a three-letter word on its OPEN board (16x10 at 0,10 of the drawn 64x64 texture): the board's
	 * chalk letters wiped off with its own dark slate, the word chalked on in two shades.
	 */
	private static BufferedImage signWord(String source, String word, int light, int dark) throws IOException {
		BufferedImage image = ImageIO.read(new File(ROOT + source));
		// The letters sit in rows 12 to 16; the slate rows just above and below them are clean.
		for (int y = 12; y <= 16; y++) {
			for (int x = 1; x <= 14; x++) {
				image.setRGB(x, y, image.getRGB(x, y % 2 == 0 ? 11 : 17));
			}
		}

		for (int i = 0; i < word.length(); i++) {
			String[] rows = LETTERS.get(word.charAt(i));
			for (int y = 0; y < 5; y++) {
				for (int x = 0; x < 3; x++) {
					if (rows[y].charAt(x) == '#') {
						image.setRGB(2 + i * 4 + x, 12 + y, (x + y) % 3 == 0 ? dark : light);
					}
				}
			}
		}

		return image;
	}

	/** The wall calendar: a sheet on a nail, a red band with the month on top, a grid of days, two marked. */
	private static BufferedImage calendar() {
		return art(new String[] {
				".......nn.......",
				"..oooooNNooooo..",
				"..oRRRRRRRRRRo..",
				"..oRrrRRRRrrRo..",
				"..oRRRRRRRRRRo..",
				"..oPPPPPPPPPPo..",
				"..oPgPgPgPgPPo..",
				"..oPPPPPPPPPPo..",
				"..oPgPxPgPgPPo..",
				"..oPPPPPPPPPPo..",
				"..oPgPgPgPbPPo..",
				"..oPPPPPPPPPPo..",
				"..oPgPgPxPgPPo..",
				"..oPPPPPPPPPPo..",
				"..oooooooooooo..",
				"................",
		},
				'n', 0xFF6B6B6B, 'N', 0xFF9A9A9A, 'o', 0xFF5C3A24, 'R', 0xFFC0392B, 'r', 0xFFF1EAD6, 'P', 0xFFF1EAD6,
				'g', 0xFF8C8577, 'x', 0xFFC0392B, 'b', 0xFF3A6FC4);
	}

	private static void write(BufferedImage image, String path) throws IOException {
		File file = new File(ROOT + path);
		file.getParentFile().mkdirs();
		ImageIO.write(image, "png", file);
		System.out.println("wrote " + file);
	}
}
