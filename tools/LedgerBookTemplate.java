import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

import javax.imageio.ImageIO;

/**
 * Draws the stencil for the ledger book's GUI texture: where the artist draws what, at the real size
 * (ledger_book_template.png, 512x256, the size of the texture itself) and three times larger with labels
 * (ledger_book_guide.png). The layout here is the one the book screen uses; change both together.
 *
 * <p>Run: {@code java tools/LedgerBookTemplate.java docs/art/ledger_book}
 */
public final class LedgerBookTemplate {
	static final int WIDTH = 512;
	static final int HEIGHT = 256;
	static final int SCALE = 3;

	/** A region of the texture: x, y, width, height, what goes there. */
	record Zone(int x, int y, int w, int h, Color color, String label) {
	}

	static final Color BOOK = new Color(0xC8A36B);
	static final Color PAGE = new Color(0xF2E6C9);
	static final Color TEXT = new Color(0x7FB3E6);
	static final Color SPINE = new Color(0x8C5A2B);
	static final Color TAB = new Color(0xD9534F);
	static final Color ICON = new Color(0x5CB85C);
	static final Color BUTTON = new Color(0xB07CD6);

	static final Zone[] ZONES = {
		new Zone(0, 0, 396, 200, BOOK, "Разворот альбома 396×200 (обложка)"),
		new Zone(8, 7, 186, 186, PAGE, "Левая страница 186×186"),
		new Zone(202, 7, 186, 186, PAGE, "Правая страница 186×186"),
		new Zone(194, 3, 8, 194, SPINE, "Корешок"),
		new Zone(20, 17, 164, 157, TEXT, "Текст слева 164×157"),
		new Zone(218, 17, 164, 157, TEXT, "Текст справа 164×157"),
		new Zone(204, 7, 5, 201, ICON, "Закладка (свисает ниже обложки)"),
		new Zone(370, 0, 26, 26, SPINE, "Золотой уголок"),
		new Zone(404, 0, 26, 20, TAB, "Вкладка"),
		new Zone(404, 24, 26, 23, TAB, "Вкладка выбрана"),
		new Zone(404, 52, 18, 11, BUTTON, "Назад"),
		new Zone(404, 66, 18, 11, BUTTON, "Назад, наведено"),
		new Zone(426, 52, 18, 11, BUTTON, "Вперёд"),
		new Zone(426, 66, 18, 11, BUTTON, "Вперёд, наведено"),
		new Zone(450, 52, 18, 18, ICON, "Ячейка предмета"),
		new Zone(436, 0, 40, 16, BUTTON, "Кнопка"),
		new Zone(436, 18, 40, 16, BUTTON, "Кнопка, наведено"),
		new Zone(436, 36, 40, 16, BUTTON, "Кнопка недоступна"),
		new Zone(404, 84, 64, 80, TEXT, "Фото жителя 64×80"),
	};

	public static void main(String[] args) throws IOException {
		File dir = new File(args.length > 0 ? args[0] : ".");
		dir.mkdirs();
		ImageIO.write(template(), "png", new File(dir, "ledger_book_template.png"));
		ImageIO.write(guide(), "png", new File(dir, "ledger_book_guide.png"));
	}

	/** Real size, transparent where nothing goes: the artist paints over it. */
	static BufferedImage template() {
		BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		for (Zone zone : ZONES) {
			g.setColor(alpha(zone.color, 110));
			g.fillRect(zone.x, zone.y, zone.w, zone.h);
			g.setColor(alpha(zone.color.darker(), 255));
			g.drawRect(zone.x, zone.y, zone.w - 1, zone.h - 1);
		}

		g.dispose();
		return image;
	}

	/** Three times larger, with labels, how the tabs sit on the book, and the sizes. */
	static BufferedImage guide() {
		int margin = 90;
		BufferedImage image = new BufferedImage(WIDTH * SCALE, HEIGHT * SCALE + margin + 560, BufferedImage.TYPE_INT_RGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		g.setColor(new Color(0x2B2B2B));
		g.fillRect(0, 0, image.getWidth(), image.getHeight());
		g.setColor(Color.WHITE);
		g.setFont(new Font("Arial", Font.BOLD, 30));
		g.drawString("Гроссбух-альбом: текстура ledger_book.png, 512×256 (клетка = 1 пиксель игры, здесь ×3)", 20, 45);
		g.setFont(new Font("Arial", Font.PLAIN, 20));
		g.drawString("Цветные зоны: что где рисовать. Всё вне зон остаётся прозрачным. Числа: левый верхний угол и размер.", 20, 75);

		g.translate(0, margin);
		// Grid every 8 pixels, so sizes can be counted.
		g.setColor(new Color(0x3A3A3A));
		for (int x = 0; x <= WIDTH; x += 8) {
			g.drawLine(x * SCALE, 0, x * SCALE, HEIGHT * SCALE);
		}

		for (int y = 0; y <= HEIGHT; y += 8) {
			g.drawLine(0, y * SCALE, WIDTH * SCALE, y * SCALE);
		}

		g.setStroke(new BasicStroke(2));
		g.setFont(new Font("Arial", Font.PLAIN, 13));
		for (Zone zone : ZONES) {
			g.setColor(alpha(zone.color, 150));
			g.fillRect(zone.x * SCALE, zone.y * SCALE, zone.w * SCALE, zone.h * SCALE);
			g.setColor(zone.color.brighter());
			g.drawRect(zone.x * SCALE, zone.y * SCALE, zone.w * SCALE, zone.h * SCALE);
		}

		// Labels after all fills, so none is painted over. Small zones get a number and a line in the list.
		int number = 0;
		java.util.List<String> legend = new java.util.ArrayList<>();
		for (Zone zone : ZONES) {
			if (zone.w >= 60 && zone.h >= 30) {
				label(g, zone);
			} else {
				number++;
				badge(g, zone, number);
				legend.add(number + ". " + zone.label + ": " + zone.x + "," + zone.y + ", " + zone.w + "×" + zone.h);
			}
		}

		g.translate(0, HEIGHT * SCALE + 20);
		g.setColor(Color.WHITE);
		g.setFont(new Font("Arial", Font.BOLD, 24));
		g.drawString("Все размеры и места берёт экран книги: если нарисовать поверх ledger_book.png, всё встанет само.", 20, 30);
		g.setFont(new Font("Arial", Font.PLAIN, 19));
		g.setColor(Color.WHITE);
		String[] notes = {
			"• Готовый черновик лежит в src/main/resources/assets/fairtrade/textures/gui/ledger_book.png: можно рисовать прямо поверх него.",
			"• Вкладки торчат из верхнего края альбома, шаг 30 пикселей; на вкладках игра рисует предметы, свои иконки не нужны.",
			"• В голубых зонах игра пишет текст тёмным цветом: там нужна светлая бумага без узоров.",
			"• Стрелки листания стоят внизу страниц. Ячейка 18×18 подкладывается под предметы в сделках.",
			"• Кнопки растягиваются по ширине надписи: крайние 4 пикселя остаются как есть, середина тянется.",
			"• В рамку фото игра ставит живую модель жителя: внутри рамки нужен спокойный фон.",
			"• Размеры можно менять, только скажи новые числа: экран и этот трафарет поправятся вместе.",
		};
		for (int i = 0; i < notes.length; i++) {
			g.drawString(notes[i], 20, 80 + i * 32);
		}

		// The numbered small zones, in two columns.
		g.setFont(new Font("Arial", Font.PLAIN, 18));
		int half = (legend.size() + 1) / 2;
		for (int i = 0; i < legend.size(); i++) {
			g.drawString(legend.get(i), i < half ? 20 : 780, 80 + notes.length * 32 + 30 + (i % half) * 26);
		}

		g.dispose();
		return image;
	}

	static void badge(Graphics2D g, Zone zone, int number) {
		int x = zone.x * SCALE + zone.w * SCALE / 2 - 10;
		int y = zone.y * SCALE + zone.h * SCALE / 2 - 10;
		g.setColor(Color.BLACK);
		g.fillOval(x, y, 20, 20);
		g.setColor(Color.WHITE);
		g.setFont(new Font("Arial", Font.BOLD, 13));
		String text = String.valueOf(number);
		g.drawString(text, x + 10 - g.getFontMetrics().stringWidth(text) / 2, y + 15);
	}

	static void label(Graphics2D g, Zone zone) {
		String size = zone.x + "," + zone.y + "  " + zone.w + "×" + zone.h;
		int x = zone.x * SCALE + 4;
		int y = zone.y * SCALE + 15;
		// Small zones get their label below, big ones inside.
		boolean inside = zone.w >= 60 && zone.h >= 30;
		if (!inside) {
			y = (zone.y + zone.h) * SCALE + 14;
		}

		if (zone.label.startsWith("Разворот")) {
			y = (zone.y + zone.h) * SCALE - 6;
		} else if (zone.label.equals("Корешок")) {
			x = zone.x * SCALE - 20;
			y = (zone.y + zone.h) * SCALE + 14;
		}

		g.setColor(Color.BLACK);
		g.drawString(zone.label, x + 1, y + 1);
		g.drawString(size, x + 1, y + 15);
		g.setColor(Color.WHITE);
		g.drawString(zone.label, x, y);
		g.drawString(size, x, y + 14);
	}

	static Color alpha(Color color, int alpha) {
		return new Color(color.getRed(), color.getGreen(), color.getBlue(), alpha);
	}
}
