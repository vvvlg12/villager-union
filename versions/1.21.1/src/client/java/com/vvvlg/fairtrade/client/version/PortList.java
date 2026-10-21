package com.vvvlg.fairtrade.client.version;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;

/**
 * 26.x's ObjectSelectionList on 1.21.1's: entries of their own height ({@code addEntry(entry, height)}) and the
 * entry's content box ({@code getContentX/Y/Right/Bottom}, {@code extractContent}), laid out as 26.x lays them out
 * (2 px of padding around the list, 2 px around each entry). 1.21.1's list has one row height for all entries, so
 * what depends on the row height is done here again: drawing, the entry under the mouse, the scroll range and
 * keeping the focused entry in view. The port rules put this class in place of ObjectSelectionList (see
 * versions/1.21.1/port.java.replace).
 */
public abstract class PortList<E extends PortList.Entry<E>> extends ObjectSelectionList<E> {
	/** Space between the edge of the list or of an entry and what is drawn in it, as on 26.x. */
	private static final int PADDING = 2;

	private E hoveredEntry;

	protected PortList(Minecraft minecraft, int width, int height, int y, int defaultEntryHeight) {
		super(minecraft, width, height, y, defaultEntryHeight);
	}

	@Override
	protected int addEntry(E entry) {
		return this.addEntry(entry, this.itemHeight);
	}

	/** An entry that is {@code height} tall with its padding, as 26.x's addEntry(entry, height). */
	protected int addEntry(E entry, int height) {
		entry.owner = this;
		entry.height = height;
		return super.addEntry(entry);
	}

	/** Top of the entry, with its padding: 26.x's Entry#getY. */
	private int entryY(E target) {
		int y = this.getY() + PADDING - (int) this.getScrollAmount();
		for (E child : this.children()) {
			if (child == target) {
				break;
			}

			y += child.height;
		}

		return y;
	}

	/** What 1.21.1's getEntryAtPosition does, for entries of different heights. */
	private E entryAt(double mouseX, double mouseY) {
		int left = this.getRowLeft() - PADDING;
		if (mouseX < left || mouseX >= left + this.getRowWidth()) {
			return null;
		}

		int y = this.getY() + PADDING - (int) this.getScrollAmount();
		for (E child : this.children()) {
			if (mouseY >= y && mouseY < y + child.height) {
				return child;
			}

			y += child.height;
		}

		return null;
	}

	@Override
	protected int getMaxPosition() {
		int total = this.headerHeight;
		for (E child : this.children()) {
			total += child.height;
		}

		return total;
	}

	@Override
	protected int getRowTop(int index) {
		return this.entryY(this.children().get(index)) + PADDING;
	}

	@Override
	protected int getRowBottom(int index) {
		return this.getRowTop(index) + this.children().get(index).height;
	}

	@Override
	protected void renderListItems(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		Gfx gfx = Gfx.of(graphics);
		this.hoveredEntry = this.isMouseOver(mouseX, mouseY) ? this.entryAt(mouseX, mouseY) : null;
		int y = this.getY() + PADDING - (int) this.getScrollAmount();
		for (E child : this.children()) {
			if (y + child.height >= this.getY() && y <= this.getBottom()) {
				if (this.getSelected() == child) {
					int outline = this.isFocused() ? -1 : -8355712;
					this.renderSelection(graphics, y + PADDING, this.getRowWidth(), child.height - 2 * PADDING, outline, -16777216);
				}

				child.extractContent(gfx, mouseX, mouseY, child == this.hoveredEntry, partialTick);
			}

			y += child.height;
		}
	}

	@Override
	protected E getHovered() {
		return this.hoveredEntry;
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		E entry = this.isValidMouseClick(button) && this.isMouseOver(mouseX, mouseY) ? this.entryAt(mouseX, mouseY) : null;
		if (entry == null) {
			// Outside the rows (the scroll bar, below the last row): 1.21.1's own answer is the same for any heights.
			return super.mouseClicked(mouseX, mouseY, button);
		}

		if (entry.mouseClicked(mouseX, mouseY, button)) {
			this.setFocused(entry);
			this.setDragging(true);
			return true;
		}

		return false;
	}

	@Override
	protected void ensureVisible(E entry) {
		int top = this.entryY(entry);
		int topDelta = top - this.getY() - PADDING;
		if (topDelta < 0) {
			this.setScrollAmount(this.getScrollAmount() + topDelta);
		}

		int bottomDelta = this.getBottom() - top - entry.height - PADDING;
		if (bottomDelta < 0) {
			this.setScrollAmount(this.getScrollAmount() - bottomDelta);
		}
	}

	/** 26.x's list entry: its own height, a content box inside the padding, drawn through {@link Gfx}. */
	public abstract static class Entry<E extends Entry<E>> extends ObjectSelectionList.Entry<E> {
		// Package-private: the list reads them through its own type parameter, which cannot reach private fields.
		PortList<E> owner;
		int height;

		public abstract void extractContent(Gfx graphics, int mouseX, int mouseY, boolean hovered, float a);

		/** The list draws its entries itself (see {@link PortList#renderListItems}), through extractContent. */
		@Override
		public final void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX,
			int mouseY, boolean hovered, float partialTick) {
		}

		@Override
		public final boolean mouseClicked(double mouseX, double mouseY, int button) {
			return this.mouseClicked(new MouseButtonEvent(mouseX, mouseY, button), false);
		}

		public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
			return true;
		}

		@Override
		public boolean isMouseOver(double mouseX, double mouseY) {
			return this.owner != null && this.owner.entryAt(mouseX, mouseY) == this;
		}

		public int getX() {
			return this.owner.getRowLeft() - PADDING;
		}

		@SuppressWarnings("unchecked")
		public int getY() {
			return this.owner.entryY((E) this);
		}

		public int getWidth() {
			return this.owner.getRowWidth();
		}

		public int getHeight() {
			return this.height;
		}

		public int getContentX() {
			return this.getX() + PADDING;
		}

		public int getContentY() {
			return this.getY() + PADDING;
		}

		public int getContentWidth() {
			return this.getWidth() - 2 * PADDING;
		}

		public int getContentHeight() {
			return this.getHeight() - 2 * PADDING;
		}

		public int getContentXMiddle() {
			return this.getContentX() + this.getContentWidth() / 2;
		}

		public int getContentYMiddle() {
			return this.getContentY() + this.getContentHeight() / 2;
		}

		public int getContentRight() {
			return this.getContentX() + this.getContentWidth();
		}

		public int getContentBottom() {
			return this.getContentY() + this.getContentHeight();
		}
	}
}
