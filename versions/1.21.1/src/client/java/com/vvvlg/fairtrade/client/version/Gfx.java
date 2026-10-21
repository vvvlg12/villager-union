package com.vvvlg.fairtrade.client.version;

import com.mojang.math.Axis;

import java.util.List;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * The drawing calls the mod's screens make, as 26.x's GuiGraphicsExtractor names them, on 1.21.1's GuiGraphics (the
 * port rules put this class in its place, see versions/1.21.1/port.java.replace). Text is drawn without a shadow
 * unless asked for, centred text too, as on 26.x's papers and chalk boards.
 */
public final class Gfx {
	private final GuiGraphics graphics;
	private final Pose pose;
	private Font tooltipFont;
	private List<Component> tooltipLines;
	private int tooltipX;
	private int tooltipY;

	/** The one {@link PortScreen} is drawing with, so that widgets drawing themselves can reach its deferred tooltip. */
	private static Gfx active;

	public Gfx(GuiGraphics graphics) {
		this.graphics = graphics;
		this.pose = new Pose(graphics);
	}

	static Gfx open(GuiGraphics graphics) {
		active = new Gfx(graphics);
		return active;
	}

	static void close() {
		active = null;
	}

	/** The Gfx of the screen being drawn when it draws on these graphics, else a new one (nothing defers then). */
	public static Gfx of(GuiGraphics graphics) {
		return active != null && active.graphics == graphics ? active : new Gfx(graphics);
	}

	/** The 1.21.1 graphics underneath, for what draws itself (widgets). */
	public GuiGraphics graphics() {
		return this.graphics;
	}

	public void fill(int x0, int y0, int x1, int y1, int color) {
		this.graphics.fill(x0, y0, x1, y1, color);
	}

	public void outline(int x, int y, int width, int height, int color) {
		this.graphics.renderOutline(x, y, width, height, color);
	}

	/** With a shadow, as 26.x's text() without the flag. */
	public void text(Font font, Component text, int x, int y, int color) {
		this.text(font, text, x, y, color, true);
	}

	public void text(Font font, FormattedCharSequence text, int x, int y, int color) {
		this.text(font, text, x, y, color, true);
	}

	public void text(Font font, String text, int x, int y, int color) {
		this.text(font, text, x, y, color, true);
	}

	public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
		this.graphics.drawString(font, text, x, y, color, shadow);
	}

	public void text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		this.graphics.drawString(font, text, x, y, color, shadow);
	}

	public void text(Font font, String text, int x, int y, int color, boolean shadow) {
		this.graphics.drawString(font, text, x, y, color, shadow);
	}

	public void centeredText(Font font, Component text, int x, int y, int color) {
		this.graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
	}

	public void centeredText(Font font, String text, int x, int y, int color) {
		this.graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
	}

	public void centeredText(Font font, FormattedCharSequence text, int x, int y, int color) {
		this.graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
	}

	/** 26.x's blit with the GUI_TEXTURED pipeline, which the port rules drop from the call. */
	public void blit(ResourceLocation texture, int x, int y, float u, float v, int width, int height, int textureWidth,
		int textureHeight) {
		this.graphics.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
	}

	/** The width of the screen in GUI pixels (the HUD's materials panel sits at its right edge). */
	public int guiWidth() {
		return this.graphics.guiWidth();
	}

	public void item(ItemStack stack, int x, int y) {
		this.graphics.renderItem(stack, x, y);
	}

	public void itemDecorations(Font font, ItemStack stack, int x, int y) {
		this.graphics.renderItemDecorations(font, stack, x, y);
	}

	/**
	 * Kept until the screen is drawn (see {@link #flushTooltip}), as on 26.x: the screens ask for it in screen
	 * coordinates from inside their own translated and scaled pose, which 1.21.1 would apply a second time.
	 */
	public void setComponentTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
		this.tooltipFont = font;
		this.tooltipLines = lines;
		this.tooltipX = x;
		this.tooltipY = y;
	}

	/** Draws the tooltip asked for, over everything; called by {@link PortScreen} when the screen is done. */
	public void flushTooltip() {
		if (this.tooltipLines != null) {
			this.graphics.renderComponentTooltip(this.tooltipFont, this.tooltipLines, this.tooltipX, this.tooltipY);
			this.tooltipLines = null;
		}
	}

	public Pose pose() {
		return this.pose;
	}

	/** 26.x's 2D pose stack (Matrix3x2fStack) on 1.21.1's PoseStack. */
	public static final class Pose {
		private final GuiGraphics graphics;

		Pose(GuiGraphics graphics) {
			this.graphics = graphics;
		}

		public void pushMatrix() {
			this.graphics.pose().pushPose();
		}

		public void popMatrix() {
			this.graphics.pose().popPose();
		}

		public void translate(float x, float y) {
			this.graphics.pose().translate(x, y, 0.0F);
		}

		/** Radians, clockwise on screen as on 26.x. */
		public void rotate(float angle) {
			this.graphics.pose().mulPose(Axis.ZP.rotation(angle));
		}

		public void scale(float x, float y) {
			this.graphics.pose().scale(x, y, 1.0F);
		}
	}
}
