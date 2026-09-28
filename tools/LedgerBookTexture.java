import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

/**
 * Draws the ledger book's screen texture (ledger_book.png, 512x256) in the colors of the ledger item: an open
 * album with a blue cloth cover, a gold corner, cream pages with a visible stack of sheets, an emerald ribbon,
 * blue tabs and page arrows. With a second argument it also writes a preview of the assembled screen, three times
 * larger. Layout: see LedgerBookTemplate and the book screen, which use the same numbers.
 *
 * <p>Run: {@code java tools/LedgerBookTexture.java <texture.png> [preview.png]}
 */
public final class LedgerBookTexture {
	// The ledger item's palette.
	static final int OUTLINE = 0xFF0D0F24;
	static final int GOLD_LIGHT = 0xFFF0CC5A;
	static final int GOLD = 0xFFB8862B;
	static final int GOLD_DARK = 0xFF6B4A12;
	static final int BLUE_LIGHT = 0xFF6690C8;
	static final int BLUE = 0xFF4868A8;
	static final int BLUE_MID = 0xFF34498C;
	static final int BLUE_DARK = 0xFF25306A;
	static final int BLUE_DARKEST = 0xFF1A1D45;
	static final int EDGE_LIGHT = 0xFFC2BCA8;
	static final int EDGE_DARK = 0xFF938C78;
	static final int EMERALD_LIGHT = 0xFF82F6AD;
	static final int EMERALD = 0xFF17DD62;
	static final int EMERALD_DARK = 0xFF007B18;
	static final int EMERALD_DARKEST = 0xFF005300;
	static final int PAPER = 0xFFF1EAD6;
	static final int PAPER_SHADE = 0xFFE4DBC2;
	static final int PAPER_FOLD = 0xFFD3C8AA;

	// Layout, the same numbers as the book screen.
	static final int SPREAD_W = 396;
	static final int SPREAD_H = 200;
	static final int SPINE_X = 194;
	static final int SPINE_W = 8;
	static final int PAGE_TOP = 7;
	static final int PAGE_BOTTOM = 193;
	static final int LEFT_PAGE_X = 8;
	static final int RIGHT_PAGE_X = SPINE_X + SPINE_W;
	static final int PAGE_W = SPINE_X - LEFT_PAGE_X;
	static final int TAB_X = 404;
	static final int TAB_W = 26;
	static final int TAB_H = 20;
	static final int TAB_SELECTED_H = 23;
	static final int ARROW_X = 404;
	static final int ARROW_Y = 52;
	static final int ARROW_W = 18;
	static final int ARROW_H = 11;
	static final int RIBBON_X = RIGHT_PAGE_X + 2;
	static final int BUTTON_X = 436;
	static final int BUTTON_W = 40;
	static final int BUTTON_H = 16;
	static final int PHOTO_X = 404;
	static final int PHOTO_Y = 84;
	static final int PHOTO_W = 64;
	static final int PHOTO_H = 80;

	public static void main(String[] args) throws IOException {
		BufferedImage texture = texture();
		File out = new File(args.length > 0 ? args[0] : "ledger_book.png");
		out.getAbsoluteFile().getParentFile().mkdirs();
		ImageIO.write(texture, "png", out);
		if (args.length > 1) {
			ImageIO.write(preview(texture), "png", new File(args[1]));
		}
	}

	static BufferedImage texture() {
		BufferedImage image = new BufferedImage(512, 256, BufferedImage.TYPE_INT_ARGB);
		cover(image);
		page(image, LEFT_PAGE_X, false);
		page(image, RIGHT_PAGE_X, true);
		spine(image);
		goldCorner(image);
		ribbon(image);
		tab(image, TAB_X, 0, TAB_H, false);
		tab(image, TAB_X, 24, TAB_SELECTED_H, true);
		arrow(image, ARROW_X, ARROW_Y, false, false);
		arrow(image, ARROW_X, ARROW_Y + 14, false, true);
		arrow(image, ARROW_X + 22, ARROW_Y, true, false);
		arrow(image, ARROW_X + 22, ARROW_Y + 14, true, true);
		slot(image, ARROW_X + 46, ARROW_Y);
		button(image, BUTTON_X, 0, BLUE_MID, BLUE, GOLD);
		button(image, BUTTON_X, 18, BLUE, BLUE_LIGHT, GOLD_LIGHT);
		button(image, BUTTON_X, 36, 0xFF4A4F66, 0xFF5E6480, 0xFF7A7560);
		photo(image, PHOTO_X, PHOTO_Y);
		return image;
	}

	/** Blue cloth with a bevel: light top and left, dark bottom and right, rounded corners. */
	static void cover(BufferedImage image) {
		Random random = new Random(7);
		for (int y = 0; y < SPREAD_H; y++) {
			for (int x = 0; x < SPREAD_W; x++) {
				if (cut(x, y, SPREAD_W, SPREAD_H, 2)) {
					continue;
				}

				int color = random.nextInt(100) < 14 ? BLUE : random.nextInt(100) < 10 ? BLUE_DARK : BLUE_MID;
				if (x == 1 || y == 1) {
					color = BLUE_LIGHT;
				} else if (x == 2 || y == 2) {
					color = BLUE;
				} else if (x == SPREAD_W - 2 || y == SPREAD_H - 2) {
					color = BLUE_DARKEST;
				} else if (x == SPREAD_W - 3 || y == SPREAD_H - 3) {
					color = BLUE_DARK;
				}

				image.setRGB(x, y, color);
			}
		}

		outline(image, 0, 0, SPREAD_W, SPREAD_H, 2);
	}

	/**
	 * A page with the stack of sheets showing at its outer edge and bottom, and a soft fold towards the spine.
	 *
	 * @param right  the right page: the spine is on its left
	 */
	static void page(BufferedImage image, int left, boolean right) {
		int top = PAGE_TOP;
		int bottom = PAGE_BOTTOM;
		Random random = new Random(right ? 11 : 13);
		for (int y = top; y < bottom; y++) {
			for (int x = left; x < left + PAGE_W; x++) {
				int fromSpine = right ? x - left : left + PAGE_W - 1 - x;
				int fromOuter = right ? left + PAGE_W - 1 - x : x - left;
				int color = random.nextInt(100) < 6 ? PAPER_SHADE : PAPER;
				if (fromSpine < 2) {
					color = PAPER_FOLD;
				} else if (fromSpine < 5) {
					color = PAPER_SHADE;
				}

				// The stack of thick album sheets: five lines at the outer edge and at the bottom.
				int stack = Math.min(fromOuter, bottom - 1 - y);
				if (stack < 5) {
					color = stack % 2 == 0 ? EDGE_DARK : EDGE_LIGHT;
				}

				if (y == top && fromOuter >= 5) {
					color = PAPER_SHADE;
				}

				image.setRGB(x, y, color);
			}
		}
	}

	/** Where the two halves of the cover meet: a dark groove with a light ridge on each side. */
	static void spine(BufferedImage image) {
		for (int y = 3; y < SPREAD_H - 3; y++) {
			image.setRGB(SPINE_X, y, BLUE);
			image.setRGB(SPINE_X + 1, y, BLUE_MID);
			image.setRGB(SPINE_X + 2, y, BLUE_DARK);
			image.setRGB(SPINE_X + 3, y, OUTLINE);
			image.setRGB(SPINE_X + 4, y, BLUE_DARKEST);
			image.setRGB(SPINE_X + 5, y, BLUE_DARK);
			image.setRGB(SPINE_X + 6, y, BLUE_MID);
			image.setRGB(SPINE_X + 7, y, BLUE);
		}
	}

	/** A gold corner guard on the top right of the cover, like the corner of the ledger item. */
	static void goldCorner(BufferedImage image) {
		int size = 26;
		int x0 = SPREAD_W - size;
		for (int y = 0; y < size; y++) {
			for (int x = x0; x < SPREAD_W; x++) {
				int dx = x - x0;
				if (dx < y || cut(x, y, SPREAD_W, SPREAD_H, 2)) {
					continue;
				}

				int color = GOLD;
				if (dx == y) {
					color = OUTLINE;
				} else if (dx == y + 1) {
					color = GOLD_DARK;
				} else if (y == 1 || x == SPREAD_W - 2) {
					color = y == 1 ? GOLD_LIGHT : GOLD_DARK;
				} else if (y == 2 && dx > y + 2) {
					color = GOLD_LIGHT;
				}

				if (y == 0 || x == SPREAD_W - 1) {
					color = OUTLINE;
				}

				image.setRGB(x, y, color);
			}
		}

		// Two rivets.
		rivet(image, SPREAD_W - 7, 6);
		rivet(image, SPREAD_W - 16, 4);
		rivet(image, SPREAD_W - 5, 15);
	}

	static void rivet(BufferedImage image, int x, int y) {
		image.setRGB(x, y, GOLD_LIGHT);
		image.setRGB(x + 1, y, GOLD);
		image.setRGB(x, y + 1, GOLD);
		image.setRGB(x + 1, y + 1, GOLD_DARK);
	}

	/** An emerald ribbon: from the top of the right page down past the bottom of the cover, cut in a V. */
	static void ribbon(BufferedImage image) {
		int x0 = RIBBON_X;
		int end = SPREAD_H + 8;
		for (int y = PAGE_TOP; y < end; y++) {
			for (int i = 0; i < 5; i++) {
				// V notch at the end.
				int notch = end - y;
				if (notch <= 2 && (i == 2 || notch <= 1 && (i == 1 || i == 3))) {
					continue;
				}

				int color = switch (i) {
					case 0 -> EMERALD_DARKEST;
					case 1 -> EMERALD_LIGHT;
					case 2, 3 -> EMERALD;
					default -> EMERALD_DARK;
				};
				image.setRGB(x0 + i, y, color);
			}
		}

		// Its shadow on the page.
		for (int y = PAGE_TOP; y < PAGE_BOTTOM; y++) {
			image.setRGB(x0 + 5, y, PAPER_FOLD);
		}
	}

	/** A tab in the cover's cloth, open at the bottom where it goes behind the book. */
	static void tab(BufferedImage image, int x0, int y0, int height, boolean selected) {
		for (int y = 0; y < height; y++) {
			for (int x = 0; x < TAB_W; x++) {
				if (cut(x, y, TAB_W, height + 3, 2)) {
					continue;
				}

				int color = selected ? BLUE : BLUE_MID;
				if (x == 0 || x == TAB_W - 1 || y == 0) {
					color = OUTLINE;
				} else if (x == 1 || y == 1) {
					color = selected ? BLUE_LIGHT : BLUE;
				} else if (x == TAB_W - 2) {
					color = BLUE_DARK;
				}

				image.setRGB(x0 + x, y0 + y, color);
			}
		}
	}

	/** A page arrow: an emerald triangle on a small blue plate; brighter when the mouse is over it. */
	static void arrow(BufferedImage image, int x0, int y0, boolean forward, boolean hovered) {
		for (int y = 0; y < ARROW_H; y++) {
			for (int x = 0; x < ARROW_W; x++) {
				int ax = forward ? x : ARROW_W - 1 - x;
				int mid = ARROW_H / 2;
				int dy = Math.abs(y - mid);
				boolean head = ax >= 9 && ax <= 16 && ax - 9 <= 7 - dy - 1 + 1 && dy <= 16 - ax;
				boolean shaft = ax >= 2 && ax < 10 && dy <= 1;
				int color = 0;
				if (head || shaft) {
					color = hovered ? EMERALD_LIGHT : EMERALD;
					if (y > mid || (shaft && y == mid + 1)) {
						color = hovered ? EMERALD : EMERALD_DARK;
					}
				}

				boolean edge = !(head || shaft) && neighbour(ax, y, forward);
				if (edge) {
					color = OUTLINE;
				}

				if (color != 0) {
					image.setRGB(x0 + x, y0 + y, color);
				}
			}
		}
	}

	/** Whether a pixel next to (ax, y) belongs to the arrow, for its outline. */
	static boolean neighbour(int ax, int y, boolean forward) {
		for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
			int nx = ax + d[0];
			int ny = y + d[1];
			if (ny < 0 || ny >= ARROW_H || nx < 0 || nx >= ARROW_W) {
				continue;
			}

			int dy = Math.abs(ny - ARROW_H / 2);
			boolean head = nx >= 9 && nx <= 16 && dy <= 16 - nx;
			boolean shaft = nx >= 2 && nx < 10 && dy <= 1;
			if (head || shaft) {
				return true;
			}
		}

		return false;
	}

	/**
	 * A button in the cover's cloth with a thin gold rim; drawn stretched to the text, keeping 4 pixels at each end.
	 *
	 * @param fill   the cloth
	 * @param light  its lit top edge
	 * @param rim    the rim
	 */
	static void button(BufferedImage image, int x0, int y0, int fill, int light, int rim) {
		for (int y = 0; y < BUTTON_H; y++) {
			for (int x = 0; x < BUTTON_W; x++) {
				if (cut(x, y, BUTTON_W, BUTTON_H, 1)) {
					continue;
				}

				int color = fill;
				if (x == 0 || y == 0 || x == BUTTON_W - 1 || y == BUTTON_H - 1) {
					color = OUTLINE;
				} else if (x == 1 || y == 1 || x == BUTTON_W - 2 || y == BUTTON_H - 2) {
					color = rim;
				} else if (y == 2) {
					color = light;
				} else if (y == BUTTON_H - 3) {
					color = BLUE_DARKEST;
				}

				image.setRGB(x0 + x, y0 + y, color);
			}
		}
	}

	/**
	 * A photo in the album: a white border, a sky over grass behind the villager, and gold photo corners holding it
	 * to the page.
	 */
	static void photo(BufferedImage image, int x0, int y0) {
		int border = 4;
		for (int y = 0; y < PHOTO_H; y++) {
			for (int x = 0; x < PHOTO_W; x++) {
				int color = 0xFFF8F4EA;
				boolean inside = x >= border && y >= border && x < PHOTO_W - border && y < PHOTO_H - border;
				if (inside) {
					double t = (y - border) / (double) (PHOTO_H - 2 * border);
					color = t < 0.72 ? mix(0xFFA9CBEB, 0xFFDDEAF4, t / 0.72) : mix(0xFF7FB069, 0xFF5E8C4E, (t - 0.72) / 0.28);
				} else if (x == 0 || y == 0) {
					color = 0xFFE9E2D0;
				} else if (x == PHOTO_W - 1 || y == PHOTO_H - 1) {
					color = EDGE_DARK;
				}

				image.setRGB(x0 + x, y0 + y, color);
			}
		}

		// Photo corners: small gold triangles over each corner.
		for (int corner = 0; corner < 4; corner++) {
			boolean right = corner % 2 == 1;
			boolean bottom = corner >= 2;
			for (int i = 0; i < 7; i++) {
				for (int j = 0; j < 7 - i; j++) {
					int x = right ? PHOTO_W - 1 - j : j;
					int y = bottom ? PHOTO_H - 1 - i : i;
					int color = j == 6 - i ? GOLD_DARK : i == 0 || j == 0 ? GOLD_LIGHT : GOLD;
					image.setRGB(x0 + x, y0 + y, color);
				}
			}
		}
	}

	static int mix(int a, int b, double t) {
		t = Math.clamp(t, 0.0, 1.0);
		int r = (int) Math.round(((a >> 16) & 0xFF) * (1 - t) + ((b >> 16) & 0xFF) * t);
		int g = (int) Math.round(((a >> 8) & 0xFF) * (1 - t) + ((b >> 8) & 0xFF) * t);
		int bl = (int) Math.round((a & 0xFF) * (1 - t) + (b & 0xFF) * t);
		return 0xFF000000 | r << 16 | g << 8 | bl;
	}

	/** A sunken frame for an item, like a slot in the paper. */
	static void slot(BufferedImage image, int x0, int y0) {
		for (int y = 0; y < 18; y++) {
			for (int x = 0; x < 18; x++) {
				int color = PAPER_SHADE;
				if (x == 0 || y == 0) {
					color = EDGE_DARK;
				} else if (x == 17 || y == 17) {
					color = 0xFFFFFFFF;
				}

				image.setRGB(x0 + x, y0 + y, color);
			}
		}
	}

	static void outline(BufferedImage image, int x0, int y0, int w, int h, int corner) {
		for (int y = 0; y < h; y++) {
			for (int x = 0; x < w; x++) {
				if (cut(x, y, w, h, corner)) {
					continue;
				}

				boolean edge = x == 0 || y == 0 || x == w - 1 || y == h - 1 || cut(x - 1, y, w, h, corner) || cut(x + 1, y, w, h, corner)
					|| cut(x, y - 1, w, h, corner) || cut(x, y + 1, w, h, corner);
				if (edge) {
					image.setRGB(x0 + x, y0 + y, OUTLINE);
				}
			}
		}
	}

	/** Pixels cut off a rectangle's corners, for rounded corners. */
	static boolean cut(int x, int y, int w, int h, int corner) {
		int dx = Math.min(x, w - 1 - x);
		int dy = Math.min(y, h - 1 - y);
		return dx + dy < corner;
	}

	/** The screen as the game will show it: tabs with items, the spread, sample text lines, arrows. */
	static BufferedImage preview(BufferedImage texture) {
		int scale = 3;
		int w = SPREAD_W + 40;
		int h = SPREAD_H + 50;
		BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D g = small.createGraphics();
		g.setColor(new java.awt.Color(0x303030));
		g.fillRect(0, 0, w, h);
		int ox = 20;
		int oy = 26;
		for (int i = 0; i < 4; i++) {
			boolean selected = i == 1;
			int th = selected ? TAB_SELECTED_H : TAB_H;
			int tx = ox + 14 + i * 30;
			int ty = oy - th + 3;
			g.drawImage(texture.getSubimage(TAB_X, selected ? 24 : 0, TAB_W, th), tx, ty, null);
			// Where the item icon goes.
			g.setColor(new java.awt.Color(0xE0E0E0));
			g.fillRect(tx + 5, ty + 4, 16, 14);
		}

		g.drawImage(texture.getSubimage(0, 0, SPREAD_W, SPREAD_H + 8), ox, oy, null);
		g.setColor(new java.awt.Color(0x3F3F3F));
		for (int side = 0; side < 2; side++) {
			int tx = ox + (side == 0 ? LEFT_PAGE_X + 10 : RIGHT_PAGE_X + 14);
			for (int line = 0; line < 16; line++) {
				int len = 130 + (line * 37 + side * 13) % 35;
				g.fillRect(tx, oy + 18 + line * 10, len, 1);
			}
		}

		g.drawImage(texture.getSubimage(ARROW_X, ARROW_Y, ARROW_W, ARROW_H), ox + LEFT_PAGE_X + 10, oy + PAGE_BOTTOM - 16, null);
		g.drawImage(texture.getSubimage(ARROW_X + 22, ARROW_Y, ARROW_W, ARROW_H), ox + SPREAD_W - 40, oy + PAGE_BOTTOM - 16, null);
		g.dispose();

		BufferedImage big = new BufferedImage(w * scale, h * scale, BufferedImage.TYPE_INT_ARGB);
		java.awt.Graphics2D b = big.createGraphics();
		b.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
		b.drawImage(small, 0, 0, w * scale, h * scale, null);
		b.dispose();
		return big;
	}
}
