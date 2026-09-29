package com.vvvlg.fairtrade.client.blueprint;

import com.vvvlg.fairtrade.blueprint.BlueprintMaterials;

import java.util.List;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What the ghost still needs, in a panel at the right edge of the screen: it slides in with the sound of an
 * enchanting table, then its rows come one by one, each with an experience chime a little higher than the last,
 * like a count. It counts again for another layer or blueprint. M hides and shows it.
 */
public final class MaterialsPanel {
	private static final int WIDTH = 150;
	private static final int MAX_ROWS = 9;
	private static final int ROW_H = 18;
	private static final int TOP = 24;
	private static final int SLIDE_TICKS = 6;
	private static final int REVEAL_TICKS = 3;

	private static boolean hidden;
	/** The ghost and layers the rows were counted for; "" while there is no panel. */
	private static String shownFor = "";
	private static int age;
	private static int revealed;
	private static List<BlueprintMaterials.Material> rows = List.of();

	private MaterialsPanel() {
	}

	static void toggle() {
		hidden = !hidden;
		restart();
	}

	/** Counts the rows again, with the sounds. */
	static void restart() {
		shownFor = "";
	}

	/** The panel is on the screen, for tests. */
	public static boolean shown() {
		return !shownFor.isEmpty();
	}

	/** Rows shown so far, for tests. */
	public static int revealed() {
		return revealed;
	}

	static void tick(Minecraft minecraft) {
		BlueprintGhost ghost = BlueprintGhost.current();
		if (ghost == null || ghost.following() || hidden) {
			shownFor = "";
			return;
		}

		String key = ghost.panelKey();
		if (!key.equals(shownFor)) {
			shownFor = key;
			age = 0;
			revealed = 0;
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ENCHANTMENT_TABLE_USE, 1.0F, 0.6F));
		}

		rows = ghost.stillNeeded();
		age++;
		int target = Math.min(rows.size(), MAX_ROWS);
		if (revealed > target) {
			revealed = target;
		} else if (age > SLIDE_TICKS && revealed < target && (age - SLIDE_TICKS) % REVEAL_TICKS == 0) {
			revealed++;
			float pitch = Math.min(2.0F, 0.6F + revealed * 0.12F);
			minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.35F));
		}
	}

	public static void draw(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		BlueprintGhost ghost = BlueprintGhost.current();
		Minecraft minecraft = Minecraft.getInstance();
		if (shownFor.isEmpty() || ghost == null || minecraft.player == null) {
			return;
		}

		Font font = minecraft.font;
		float slide = Math.min(1.0F, (age + delta.getGameTimeDeltaPartialTick(false)) / SLIDE_TICKS);
		float eased = 1.0F - (1.0F - slide) * (1.0F - slide) * (1.0F - slide);
		int listed = Math.max(1, Math.min(rows.size(), MAX_ROWS)) + (rows.size() > MAX_ROWS ? 1 : 0);
		int height = TOP + listed * ROW_H + 4;
		int screenW = graphics.guiWidth();
		int x = screenW - Math.round(eased * (WIDTH + 6));
		int y = Math.max(4, graphics.guiHeight() / 2 - height / 2);

		graphics.fill(x, y, x + WIDTH, y + height, 0xC0141A22);
		graphics.fill(x, y, x + 2, y + height, 0xFFD4A020);
		graphics.text(font, Component.translatable("fairtrade.panel.title"), x + 8, y + 4, 0xFFF0D080, true);
		graphics.text(font, fit(font, ghost.layersText(), WIDTH - 12), x + 8, y + 13, 0xFFA8B0BC, false);

		if (rows.isEmpty()) {
			graphics.text(font, Component.translatable("fairtrade.panel.nothing"), x + 8, y + TOP + 5, 0xFF7CE07C, true);
			return;
		}

		Inventory inventory = minecraft.player.getInventory();
		for (int i = 0; i < Math.min(revealed, rows.size()); i++) {
			BlueprintMaterials.Material material = rows.get(i);
			int rowY = y + TOP + i * ROW_H;
			ItemStack stack = new ItemStack(material.item());
			graphics.item(stack, x + 6, rowY);
			int carried = carried(inventory, material.item());
			String count = carried + "/" + material.count();
			graphics.text(font, count, x + 26, rowY + 4, carried >= material.count() ? 0xFF7CE07C : 0xFFFF8A80, true);
			int nameX = x + 30 + font.width(count);
			graphics.text(font, fit(font, stack.getHoverName(), x + WIDTH - 4 - nameX), nameX, rowY + 4, 0xFFE0E4EA, false);
		}

		if (rows.size() > MAX_ROWS && revealed >= MAX_ROWS) {
			graphics.text(font, Component.translatable("fairtrade.panel.more", rows.size() - MAX_ROWS), x + 8, y + TOP + MAX_ROWS * ROW_H + 4,
				0xFFA8B0BC, false);
		}
	}

	/** The text cut to a width, with "..." when it doesn't fit. */
	private static FormattedCharSequence fit(Font font, Component text, int width) {
		if (font.width(text) <= width) {
			return text.getVisualOrderText();
		}

		String plain = text.getString();
		while (!plain.isEmpty() && font.width(plain + "...") > width) {
			plain = plain.substring(0, plain.length() - 1);
		}

		return Component.literal(plain + "...").withStyle(text.getStyle()).getVisualOrderText();
	}

	private static int carried(Inventory inventory, Item item) {
		int count = 0;
		for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
			ItemStack stack = inventory.getItem(slot);
			if (stack.is(item)) {
				count += stack.getCount();
			}
		}

		return count;
	}
}
