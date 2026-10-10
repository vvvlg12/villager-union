package com.vvvlg.fairtrade.client.union;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.network.PetitionAnswerPayload;
import com.vvvlg.fairtrade.network.PetitionScreenPayload;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import org.jspecify.annotations.Nullable;

/**
 * A petition as a sheet of paper: the demands, the deadline, and a line at the bottom to sign on with the mouse. The
 * player signs, or refuses at the top right (Refuse, Sure? Yes). Answered or somebody else's, it is only to read, with
 * the signature on it.
 */
public class PetitionScreen extends Screen {
	private static final int SHEET_W = 230;
	private static final int SHEET_H = 220;
	private static final int MARGIN = 14;
	private static final int PAPER = 0xFFF1E4C3;
	private static final int PAPER_EDGE = 0xFFD8C392;
	private static final int SHADOW = 0x55000000;
	private static final int INK = 0xFF2E2418;
	private static final int FADED = 0xFF7A6A52;
	private static final int PEN = 0xFF1D2C78;
	private static final int STAMP = 0xFFB3261E;
	private static final int BUTTON_W = 64;
	private static final int BUTTON_H = 16;

	private final PetitionScreenPayload data;
	private final PetitionScreenPayload.State state;
	/** The signature: drawn now, or the one on the sheet. See {@link PetitionAnswerPayload}. */
	private final List<Integer> signature;
	private boolean drawing;
	private boolean confirming;
	private boolean answered;
	private @Nullable Button sign;

	public PetitionScreen(PetitionScreenPayload data) {
		super(Component.translatable("fairtrade.petition.title"));
		this.data = data;
		this.state = data.sheetState();
		this.signature = new ArrayList<>(data.signature());
	}

	private int left() {
		return (this.width - SHEET_W) / 2;
	}

	private int top() {
		return Math.max(4, (this.height - SHEET_H) / 2);
	}

	/** Where the signature line is (its top left), for tests too. */
	public int canvasX() {
		return this.left() + MARGIN;
	}

	public int canvasY() {
		return this.top() + SHEET_H - MARGIN - PetitionAnswerPayload.HEIGHT;
	}

	private boolean open() {
		return this.state == PetitionScreenPayload.State.OPEN && !this.answered;
	}

	@Override
	protected void init() {
		int right = this.left() + SHEET_W - MARGIN;
		int buttonsY = this.canvasY() + PetitionAnswerPayload.HEIGHT - BUTTON_H * 2 - 4;
		if (!this.open()) {
			this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.bounds(right - BUTTON_W, buttonsY + BUTTON_H + 4, BUTTON_W, BUTTON_H).build());
			return;
		}

		this.sign = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.sign"), button -> this.answer(true))
			.bounds(right - BUTTON_W, buttonsY, BUTTON_W, BUTTON_H).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.clear"), button -> {
			this.signature.clear();
			this.updateSign();
		})
			.bounds(right - BUTTON_W, buttonsY + BUTTON_H + 4, BUTTON_W, BUTTON_H).build());

		int refuseY = this.top() + 5;
		if (this.confirming) {
			int yesW = 30;
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.yes"), button -> this.answer(false))
				.bounds(this.left() + SHEET_W - 5 - yesW, refuseY, yesW, BUTTON_H).build());
		} else {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.refuse"), button -> {
				this.confirming = true;
				this.rebuildWidgets();
			}).bounds(this.left() + SHEET_W - 5 - BUTTON_W, refuseY, BUTTON_W, BUTTON_H).build());
		}

		this.updateSign();
	}

	private void updateSign() {
		if (this.sign != null) {
			this.sign.active = PetitionAnswerPayload.valid(this.signature);
		}
	}

	private void answer(boolean sign) {
		if (sign && !PetitionAnswerPayload.valid(this.signature) || !ClientPlatform.INSTANCE.canSend(PetitionAnswerPayload.TYPE)) {
			return;
		}

		ClientPlatform.INSTANCE.send(new PetitionAnswerPayload(this.data.id(), sign, sign ? List.copyOf(this.signature) : List.of()));
		this.answered = true;
		this.onClose();
	}

	// ---- Drawing the sheet ---------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		int x = this.left();
		int y = this.top();
		graphics.fill(x + 3, y + 3, x + SHEET_W + 3, y + SHEET_H + 3, SHADOW);
		graphics.fill(x, y, x + SHEET_W, y + SHEET_H, PAPER_EDGE);
		graphics.fill(x + 1, y + 1, x + SHEET_W - 1, y + SHEET_H - 1, PAPER);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int x = this.left();
		int y = this.top();
		int width = SHEET_W - MARGIN * 2;

		graphics.centeredText(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), x + SHEET_W / 2, y + 10, INK);
		int lineY = y + 22;
		for (FormattedCharSequence line : this.font.split(this.data.village(), width)) {
			graphics.centeredText(this.font, line, x + SHEET_W / 2, lineY, FADED);
			lineY += 10;
		}

		if (this.confirming && this.open()) {
			Component sure = Component.translatable("fairtrade.petition.sure");
			graphics.text(this.font, sure, x + SHEET_W - 5 - 30 - 4 - this.font.width(sure), y + 9, STAMP, false);
		}

		lineY += 8;
		lineY = this.paragraph(graphics, this.data.addressee(), x + MARGIN, lineY, width, INK) + 3;
		for (Component demand : this.data.demands()) {
			lineY = this.paragraph(graphics, demand, x + MARGIN + 4, lineY, width - 4, INK) + 2;
		}

		this.paragraph(graphics, this.data.term(), x + MARGIN, lineY + 6, width, FADED);
		this.extractSignature(graphics);
		if (this.state == PetitionScreenPayload.State.REFUSED) {
			this.extractStamp(graphics);
		}
	}

	/** Word-wrapped text; returns the y under it. */
	private int paragraph(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
		for (FormattedCharSequence line : this.font.split(text, width)) {
			graphics.text(this.font, line, x, y, color, false);
			y += 10;
		}

		return y;
	}

	private void extractSignature(GuiGraphicsExtractor graphics) {
		int x = this.canvasX();
		int y = this.canvasY();
		int w = PetitionAnswerPayload.WIDTH;
		int h = PetitionAnswerPayload.HEIGHT;
		graphics.text(this.font, Component.translatable("fairtrade.petition.signature"), x, y - 10, FADED, false);
		// The line to sign on, dashed.
		for (int dash = 0; dash < w; dash += 4) {
			graphics.fill(x + dash, y + h - 6, x + Math.min(w, dash + 2), y + h - 5, FADED);
		}

		if (this.signature.isEmpty() && this.open()) {
			graphics.text(this.font, Component.translatable("fairtrade.petition.sign_hint"), x + 4, y + h - 16, 0x807A6A52, false);
		}

		int last = -1;
		for (int point : this.signature) {
			int px = x + PetitionAnswerPayload.x(point);
			int py = y + PetitionAnswerPayload.y(point);
			if (last < 0 || PetitionAnswerPayload.startsStroke(point)) {
				graphics.fill(px, py, px + 1, py + 1, PEN);
			} else {
				this.line(graphics, x + PetitionAnswerPayload.x(last), y + PetitionAnswerPayload.y(last), px, py);
			}

			last = point;
		}
	}

	/** A pen stroke from one point to the next, a pixel at a time. */
	private void line(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1) {
		int dx = Math.abs(x1 - x0);
		int dy = -Math.abs(y1 - y0);
		int sx = x0 < x1 ? 1 : -1;
		int sy = y0 < y1 ? 1 : -1;
		int error = dx + dy;
		while (true) {
			graphics.fill(x0, y0, x0 + 1, y0 + 1, PEN);
			if (x0 == x1 && y0 == y1) {
				return;
			}

			int twice = error * 2;
			if (twice >= dy) {
				error += dy;
				x0 += sx;
			}

			if (twice <= dx) {
				error += dx;
				y0 += sy;
			}
		}
	}

	/** REFUSED in red across the sheet, at a slant, like a rubber stamp. */
	private void extractStamp(GuiGraphicsExtractor graphics) {
		Component stamp = Component.translatable("fairtrade.petition.stamp.refused").withStyle(ChatFormatting.BOLD);
		int w = this.font.width(stamp);
		graphics.pose().pushMatrix();
		graphics.pose().translate(this.left() + SHEET_W / 2.0F, this.top() + SHEET_H / 2.0F + 10.0F);
		graphics.pose().rotate(-0.3F);
		graphics.pose().scale(2.0F, 2.0F);
		graphics.outline(-w / 2 - 4, -8, w + 8, 16, STAMP);
		graphics.text(this.font, stamp, -w / 2, -4, STAMP, false);
		graphics.pose().popMatrix();
	}

	// ---- Signing -------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.open() && event.button() == InputConstants.MOUSE_BUTTON_LEFT && this.overCanvas(event.x(), event.y())) {
			this.drawing = true;
			this.addPoint(event.x(), event.y(), true);
			return true;
		}

		boolean handled = super.mouseClicked(event, doubleClick);
		if (!handled && this.confirming) {
			// A click anywhere else takes the refusal back.
			this.confirming = false;
			this.rebuildWidgets();
			return true;
		}

		return handled;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (this.drawing) {
			this.addPoint(event.x(), event.y(), false);
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (this.drawing) {
			this.drawing = false;
			return true;
		}

		return super.mouseReleased(event);
	}

	private boolean overCanvas(double mouseX, double mouseY) {
		return mouseX >= this.canvasX() && mouseX < this.canvasX() + PetitionAnswerPayload.WIDTH && mouseY >= this.canvasY()
			&& mouseY < this.canvasY() + PetitionAnswerPayload.HEIGHT;
	}

	private void addPoint(double mouseX, double mouseY, boolean stroke) {
		if (this.signature.size() >= PetitionAnswerPayload.MAX_POINTS) {
			return;
		}

		int x = Math.clamp((int) Math.floor(mouseX) - this.canvasX(), 0, PetitionAnswerPayload.WIDTH - 1);
		int y = Math.clamp((int) Math.floor(mouseY) - this.canvasY(), 0, PetitionAnswerPayload.HEIGHT - 1);
		int point = PetitionAnswerPayload.point(x, y, stroke);
		if (!stroke && !this.signature.isEmpty() && (this.signature.getLast() & ~PetitionAnswerPayload.STROKE) == point) {
			return;
		}

		this.signature.add(point);
		this.updateSign();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
