package com.vvvlg.fairtrade.client.version;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;

/**
 * 26.x's ContainerObjectSelectionList on 1.21.1's: rows that hold widgets, drawn through {@code extractContent} with
 * the entry's content box ({@code getContentX/Y/Right}, ...). All rows have the list's one height, as 1.21.1's list
 * has, so only the drawing is adapted. The port rules put this class in place of ContainerObjectSelectionList (see
 * versions/1.21.1/port.java.replace).
 */
public abstract class PortContainerList<E extends PortContainerList.Entry<E>> extends ContainerObjectSelectionList<E> {
	/** Space between the edge of an entry and what is drawn in it, as on 26.x. */
	private static final int PADDING = 2;

	protected PortContainerList(Minecraft minecraft, int width, int height, int y, int itemHeight) {
		super(minecraft, width, height, y, itemHeight);
	}

	/** 26.x's container entry: a content box filled in by 1.21.1's render call, drawn through {@link Gfx}. */
	public abstract static class Entry<E extends Entry<E>> extends ContainerObjectSelectionList.Entry<E> {
		private int contentX;
		private int contentY;
		private int contentWidth;
		private int contentHeight;

		public abstract void extractContent(Gfx graphics, int mouseX, int mouseY, boolean hovered, float a);

		@Override
		public final void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX,
			int mouseY, boolean hovered, float partialTick) {
			this.contentX = left;
			this.contentY = top;
			this.contentWidth = width - 2 * PADDING;
			this.contentHeight = height;
			this.extractContent(Gfx.of(graphics), mouseX, mouseY, hovered, partialTick);
		}

		public int getContentX() {
			return this.contentX;
		}

		public int getContentY() {
			return this.contentY;
		}

		public int getContentWidth() {
			return this.contentWidth;
		}

		public int getContentHeight() {
			return this.contentHeight;
		}

		public int getContentXMiddle() {
			return this.contentX + this.contentWidth / 2;
		}

		public int getContentRight() {
			return this.contentX + this.contentWidth;
		}

		public int getContentBottom() {
			return this.contentY + this.contentHeight;
		}
	}
}
