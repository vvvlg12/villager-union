package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.client.paper.PaperSheet;
import com.vvvlg.fairtrade.client.paper.SignaturePad;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.network.PetitionAnswerPayload;
import com.vvvlg.fairtrade.network.PetitionScreenPayload;
import com.vvvlg.fairtrade.network.Signature;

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
	private static final int INK = PaperSheet.INK;
	private static final int FADED = PaperSheet.FADED;
	private static final int BUTTON_W = 64;
	private static final int BUTTON_H = 16;

	private final PetitionScreenPayload data;
	private final PetitionScreenPayload.State state;
	/** The signature: drawn now, or the one on the sheet. */
	private final SignaturePad signature;
	private boolean confirming;
	private boolean answered;
	private @Nullable Button sign;

	public PetitionScreen(PetitionScreenPayload data) {
		super(Component.translatable("fairtrade.petition.title"));
		this.data = data;
		this.state = data.sheetState();
		this.signature = new SignaturePad(data.signature());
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
		return this.top() + SHEET_H - MARGIN - Signature.HEIGHT;
	}

	private boolean open() {
		return this.state == PetitionScreenPayload.State.OPEN && !this.answered;
	}

	@Override
	protected void init() {
		this.signature.moveTo(this.canvasX(), this.canvasY());
		int right = this.left() + SHEET_W - MARGIN;
		int buttonsY = this.canvasY() + Signature.HEIGHT - BUTTON_H * 2 - 4;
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
			this.sign.active = this.signature.valid();
		}
	}

	private void answer(boolean sign) {
		if (sign && !this.signature.valid() || !ClientPlatform.INSTANCE.canSend(PetitionAnswerPayload.TYPE)) {
			return;
		}

		ClientPlatform.INSTANCE.send(new PetitionAnswerPayload(this.data.id(), sign, sign ? this.signature.points() : List.of()));
		this.answered = true;
		this.onClose();
	}

	// ---- Drawing the sheet ---------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		PaperSheet.sheet(graphics, this.left(), this.top(), SHEET_W, SHEET_H);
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
			graphics.text(this.font, sure, x + SHEET_W - 5 - 30 - 4 - this.font.width(sure), y + 9, PaperSheet.STAMP, false);
		}

		lineY += 8;
		lineY = PaperSheet.paragraph(graphics, this.font, this.data.addressee(), x + MARGIN, lineY, width, INK) + 3;
		for (Component demand : this.data.demands()) {
			lineY = PaperSheet.paragraph(graphics, this.font, demand, x + MARGIN + 4, lineY, width - 4, INK) + 2;
		}

		PaperSheet.paragraph(graphics, this.font, this.data.term(), x + MARGIN, lineY + 6, width, FADED);
		PaperSheet.signature(graphics, this.font, Component.translatable("fairtrade.petition.signature"), this.canvasX(), this.canvasY(),
			this.signature.points(), this.open());
		if (this.state == PetitionScreenPayload.State.REFUSED) {
			// REFUSED in red across the sheet, at a slant, like a rubber stamp.
			PaperSheet.stamp(graphics, this.font, Component.translatable("fairtrade.petition.stamp.refused"), this.left() + SHEET_W / 2.0F,
				this.top() + SHEET_H / 2.0F + 10.0F, PaperSheet.STAMP);
		}
	}

	// ---- Signing -------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.open() && this.signature.press(event.x(), event.y(), event.button())) {
			this.updateSign();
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
		if (this.signature.drag(event.x(), event.y())) {
			this.updateSign();
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		return this.signature.release() || super.mouseReleased(event);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
