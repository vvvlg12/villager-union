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

import org.jspecify.annotations.Nullable;

/**
 * What the ghost still needs, in the top right corner of the screen, with nothing round it: the item, how many the
 * player carries of how many it takes, its name. The rows come in one by one; the first time a ghost is put down
 * they chime, the sound of an enchanting table and then an experience chime a little higher for each row, like a
 * count. Later counts, for another layer, are silent. M slides it out and back in.
 */
public final class MaterialsPanel {
	private static final int WIDTH = 170;
	private static final int MAX_ROWS = 9;
	private static final int ROW_H = 18;
	private static final int MARGIN = 6;
	private static final int SLIDE_TICKS = 5;
	private static final int REVEAL_TICKS = 3;

	private static boolean hidden;
	/** How far the panel is out, 0 to 1, now and a tick ago. */
	private static float out;
	private static float outBefore;
	/** The ghost and layers the rows were counted for; "" while there is no panel. */
	private static String countedFor = "";
	/** The ghost whose first count chimed; later counts are silent. */
	private static @Nullable BlueprintGhost chimedFor;
	private static boolean chiming;
	private static int age;
	private static int revealed;
	private static List<BlueprintMaterials.Material> rows = List.of();

	private MaterialsPanel() {
	}

	static void toggle() {
		hidden = !hidden;
	}

	/** Counts the rows again. */
	static void restart() {
		countedFor = "";
	}

	/** The panel is on the screen, for tests. */
	public static boolean shown() {
		return !countedFor.isEmpty() && out > 0.0F;
	}

	/** Rows shown so far, for tests. */
	public static int revealed() {
		return revealed;
	}

	static void tick(Minecraft minecraft) {
		BlueprintGhost ghost = BlueprintGhost.current();
		outBefore = out;
		if (ghost == null || ghost.following()) {
			countedFor = "";
			out = 0.0F;
			outBefore = 0.0F;
			return;
		}

		out = Math.clamp(out + (hidden ? -1.0F : 1.0F) / SLIDE_TICKS, 0.0F, 1.0F);
		String key = ghost.panelKey();
		if (!key.equals(countedFor)) {
			countedFor = key;
			age = 0;
			revealed = 0;
			chiming = chimedFor != ghost;
			chimedFor = ghost;
			if (chiming) {
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ENCHANTMENT_TABLE_USE, 1.0F, 0.6F));
			}
		}

		rows = ghost.stillNeeded();
		if (out < 1.0F) {
			return;
		}

		age++;
		int target = Math.min(rows.size(), MAX_ROWS);
		if (revealed > target) {
			revealed = target;
		} else if (revealed < target && age % REVEAL_TICKS == 0) {
			revealed++;
			if (chiming) {
				float pitch = Math.min(2.0F, 0.6F + revealed * 0.12F);
				minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, pitch, 0.35F));
			}
		}
	}

	public static void draw(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft minecraft = Minecraft.getInstance();
		float partial = delta.getGameTimeDeltaPartialTick(false);
		float slide = outBefore + (out - outBefore) * partial;
		if (countedFor.isEmpty() || slide <= 0.0F || minecraft.player == null) {
			return;
		}

		Font font = minecraft.font;
		float eased = 1.0F - (1.0F - slide) * (1.0F - slide) * (1.0F - slide);
		int right = graphics.guiWidth() - MARGIN + Math.round((1.0F - eased) * (WIDTH + MARGIN));
		if (rows.isEmpty()) {
			Component nothing = Component.translatable("fairtrade.panel.nothing");
			graphics.text(font, nothing, right - font.width(nothing), MARGIN + 4, 0xFF7CE07C, true);
			return;
		}

		Inventory inventory = minecraft.player.getInventory();
		for (int i = 0; i < Math.min(revealed, rows.size()); i++) {
			BlueprintMaterials.Material material = rows.get(i);
			int rowY = MARGIN + i * ROW_H;
			ItemStack stack = new ItemStack(material.item());
			int carried = carried(inventory, material.item());
			String count = carried + "/" + material.count();
			FormattedCharSequence name = fit(font, stack.getHoverName(), WIDTH - 26 - font.width(count));
			// Right-aligned: the name, then the count, then the item at the edge.
			int itemX = right - 16;
			int countX = itemX - 4 - font.width(count);
			graphics.item(stack, itemX, rowY);
			graphics.text(font, count, countX, rowY + 4, carried >= material.count() ? 0xFF7CE07C : 0xFFFF8A80, true);
			graphics.text(font, name, countX - 4 - font.width(name), rowY + 4, 0xFFFFFFFF, true);
		}

		if (rows.size() > MAX_ROWS && revealed >= MAX_ROWS) {
			Component more = Component.translatable("fairtrade.panel.more", rows.size() - MAX_ROWS);
			graphics.text(font, more, right - font.width(more), MARGIN + MAX_ROWS * ROW_H + 4, 0xFFC8CCD2, true);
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
