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

	public Gfx(GuiGraphics graphics) {
		this.graphics = graphics;
		this.pose = new Pose(graphics);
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

	public void centeredText(Font font, FormattedCharSequence text, int x, int y, int color) {
		this.graphics.drawString(font, text, x - font.width(text) / 2, y, color, false);
	}

	/** 26.x's blit with the GUI_TEXTURED pipeline, which the port rules drop from the call. */
	public void blit(ResourceLocation texture, int x, int y, float u, float v, int width, int height, int textureWidth,
		int textureHeight) {
		this.graphics.blit(texture, x, y, u, v, width, height, textureWidth, textureHeight);
	}

	public void item(ItemStack stack, int x, int y) {
		this.graphics.renderItem(stack, x, y);
	}

	public void itemDecorations(Font font, ItemStack stack, int x, int y) {
		this.graphics.renderItemDecorations(font, stack, x, y);
	}

	/** 1.21.1 draws the tooltip at once; the screens ask for it last, so it is over everything. */
	public void setComponentTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
		this.graphics.renderComponentTooltip(font, lines, x, y);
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
