package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.client.paper.PaperSheet;
import com.vvvlg.fairtrade.client.paper.SignaturePad;
import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.network.OrderAnswerPayload;
import com.vvvlg.fairtrade.network.OrderFormPayload;
import com.vvvlg.fairtrade.network.OrderReceivePayload;
import com.vvvlg.fairtrade.network.Signature;
import com.vvvlg.fairtrade.order.OrderForm;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * A special order as a form on paper, in the petition's style: the master and what it makes, the price now and on
 * collection (with the floor), the days of work and the terms, and the customer's signature at the bottom. From the
 * trading screen it is to sign (Sign, Clear; Refuse at the top right): signing places the order. A ticket opens it to
 * read, with the days left or "ready"; handed to the master once ready, it has a Received line to sign for the order.
 * Collected, it wears a DONE stamp and both signatures.
 */
public class OrderFormScreen extends Screen {
	private static final int SHEET_W = 320;
	private static final int MARGIN = 14;
	private static final int BUTTON_W = 64;
	private static final int BUTTON_H = 16;
	/** The signature lines (side by side), their labels, and the buttons under them. */
	private static final int SIGNATURES = PaperSheet.LINE + Signature.HEIGHT + 4 + BUTTON_H;

	private final OrderFormPayload form;
	private final OrderForm.Stage stage;
	private final OrderForm.Mode mode;
	private final SignaturePad customer;
	private final SignaturePad received;
	private boolean sent;
	private @Nullable Button sign;
	/** Where the price line is, to explain it on hover: x, y, width. */
	private int priceX;
	private int priceY;
	private int priceW;

	public OrderFormScreen(OrderFormPayload form) {
		super(Component.translatable("fairtrade.order.form.title"));
		this.form = form;
		this.stage = form.stage();
		this.mode = form.mode();
		this.customer = new SignaturePad(form.signature());
		this.received = new SignaturePad(form.received());
	}

	/** The line being signed now; null if the form is only to read. */
	private @Nullable SignaturePad signing() {
		if (this.sent || !OrderForm.signing(this.stage, this.mode)) {
			return null;
		}

		return this.mode == OrderForm.Mode.SIGN_RECEIPT ? this.received : this.customer;
	}

	private boolean receipt() {
		return OrderForm.showsReceipt(this.stage, this.mode);
	}

	// ---- What it says -----------------------------------------------------------------------------------------------

	private int textWidth() {
		return SHEET_W - MARGIN * 2;
	}

	/** The lines above the signatures, each with its colour. */
	private List<Line> lines() {
		List<Line> lines = new ArrayList<>();
		lines.add(new Line(Component.translatable("fairtrade.order.form.master", this.form.master()), PaperSheet.INK, 2, false));
		lines.add(new Line(Component.translatable("fairtrade.order.form.goods", this.form.goods()), PaperSheet.INK, 6, false));
		int price = this.form.deposit() + this.form.remainder();
		lines.add(new Line(Component.translatable("fairtrade.order.form.price", price, this.form.deposit(), this.form.remainder()), PaperSheet.INK, 2, true));
		PriceFloor.Breakdown breakdown = this.form.breakdown();
		if (breakdown != null && breakdown.floor() > 0) {
			lines.add(new Line(breakdown.raised() > 0 ? Component.translatable("fairtrade.order.form.floor_raised", breakdown.floor())
				: Component.translatable("fairtrade.order.form.floor", breakdown.floor()), PaperSheet.FADED, 2, false));
		}

		lines.add(new Line(Component.translatable("fairtrade.order.form.term", this.form.days()), PaperSheet.INK, 6, false));
		lines.add(new Line(Component.translatable("fairtrade.order.form.terms"), PaperSheet.FADED, 1, false));
		for (String term : List.of("quality", "breaks", "surprise")) {
			lines.add(new Line(Component.translatable("fairtrade.order.form.terms." + term), PaperSheet.FADED, 1, false));
		}

		if (this.stage != OrderForm.Stage.DRAFT) {
			lines.add(new Line(this.status(), this.stage == OrderForm.Stage.GONE || this.stage == OrderForm.Stage.CANCELLED ? PaperSheet.STAMP
				: PaperSheet.INK, 0, false));
		}

		return lines;
	}

	/** @param price  the price line, which explains itself on hover */
	private record Line(Component text, int color, int gap, boolean price) {
	}

	private Component status() {
		return switch (this.stage) {
			case WAITING -> Component.translatable("fairtrade.order.form.status.waiting", this.form.daysLeft());
			case READY -> Component.translatable(this.mode == OrderForm.Mode.SIGN_RECEIPT ? "fairtrade.order.form.status.sign_for"
				: "fairtrade.order.form.status.ready");
			case DONE -> Component.translatable("fairtrade.order.form.status.done");
			case GONE -> Component.translatable("fairtrade.order.form.status.gone");
			case CANCELLED -> Component.translatable("fairtrade.order.form.status.cancelled");
			case DRAFT -> Component.empty();
		};
	}

	private int headHeight() {
		return 10 + 12 + (this.form.id() != 0 ? PaperSheet.LINE : 0) + 6;
	}

	private int sheetHeight() {
		int height = this.headHeight();
		for (Line line : this.lines()) {
			height += PaperSheet.height(this.font, line.text(), this.textWidth()) + line.gap();
		}

		return height + 8 + SIGNATURES + 10;
	}

	private int left() {
		return (this.width - SHEET_W) / 2;
	}

	private int top() {
		return Math.max(4, (this.height - this.sheetHeight()) / 2);
	}

	/** The customer's signature line (top left), for tests too. */
	public int customerX() {
		return this.left() + MARGIN;
	}

	public int customerY() {
		return this.buttonsY() - 4 - Signature.HEIGHT;
	}

	/** The Received line (top left), beside the customer's on the right, for tests too. */
	public int receivedX() {
		return this.left() + SHEET_W - MARGIN - Signature.WIDTH;
	}

	public int receivedY() {
		return this.customerY();
	}

	private int buttonsY() {
		return this.top() + this.sheetHeight() - 10 - BUTTON_H;
	}

	// ---- Buttons ------------------------------------------------------------------------------------------------------

	@Override
	protected void init() {
		this.customer.moveTo(this.customerX(), this.customerY());
		this.received.moveTo(this.receivedX(), this.receivedY());
		int right = this.left() + SHEET_W - MARGIN;
		int buttonsY = this.buttonsY();
		SignaturePad pad = this.signing();
		if (pad == null) {
			this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.bounds(right - BUTTON_W, buttonsY, BUTTON_W, BUTTON_H).build());
			return;
		}

		// Under the line being signed: Clear, then Sign at its right end.
		int end = pad.x() + Signature.WIDTH;
		this.sign = this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.sign"), button -> this.submit())
			.bounds(end - BUTTON_W, buttonsY, BUTTON_W, BUTTON_H).build());
		this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.clear"), button -> {
			pad.clear();
			this.updateSign();
		}).bounds(end - BUTTON_W * 2 - 4, buttonsY, BUTTON_W, BUTTON_H).build());
		if (OrderForm.refusable(this.stage, this.mode)) {
			this.addRenderableWidget(Button.builder(Component.translatable("fairtrade.petition.refuse"), button -> this.onClose())
				.bounds(this.left() + SHEET_W - 5 - BUTTON_W, this.top() + 5, BUTTON_W, BUTTON_H).build());
		}

		this.updateSign();
	}

	private void updateSign() {
		SignaturePad pad = this.signing();
		if (this.sign != null && pad != null) {
			this.sign.active = pad.valid();
		}
	}

	/** Signed: the order is placed, or signed for (the master hands it over). */
	private void submit() {
		SignaturePad pad = this.signing();
		if (pad == null || !pad.valid()) {
			return;
		}

		if (this.mode == OrderForm.Mode.SIGN_ORDER && ClientPlatform.INSTANCE.canSend(OrderAnswerPayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new OrderAnswerPayload(this.form.villager(), pad.points()));
		} else if (this.mode == OrderForm.Mode.SIGN_RECEIPT && ClientPlatform.INSTANCE.canSend(OrderReceivePayload.TYPE)) {
			ClientPlatform.INSTANCE.send(new OrderReceivePayload(this.form.villager(), this.form.id(), pad.points()));
		}

		this.sent = true;
		this.onClose();
	}

	// ---- Drawing the form -----------------------------------------------------------------------------------------------

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		PaperSheet.sheet(graphics, this.left(), this.top(), SHEET_W, this.sheetHeight());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int x = this.left();
		int y = this.top();
		int width = this.textWidth();
		graphics.centeredText(this.font, this.title.copy().withStyle(ChatFormatting.BOLD), x + SHEET_W / 2, y + 10, PaperSheet.INK);
		int lineY = y + 22;
		if (this.form.id() != 0) {
			graphics.centeredText(this.font, Component.translatable("fairtrade.order.form.number", OrderForm.number(this.form.id())), x + SHEET_W / 2, lineY,
				PaperSheet.FADED);
			lineY += PaperSheet.LINE;
		}

		lineY += 6;
		for (Line line : this.lines()) {
			if (line.price()) {
				this.priceX = x + MARGIN;
				this.priceY = lineY;
				this.priceW = Math.min(width, this.font.width(line.text()));
			}

			lineY = PaperSheet.paragraph(graphics, this.font, line.text(), x + MARGIN, lineY, width, line.color()) + line.gap();
		}

		PaperSheet.signature(graphics, this.font, Component.translatable("fairtrade.order.form.customer"), this.customerX(), this.customerY(),
			this.customer.points(), this.signing() == this.customer);
		if (this.receipt()) {
			PaperSheet.signature(graphics, this.font, Component.translatable("fairtrade.order.form.received"), this.receivedX(), this.receivedY(),
				this.received.points(), this.signing() == this.received);
		}

		if (OrderForm.stamped(this.stage)) {
			// Over the right of the price and the term, where the lines are short.
			PaperSheet.stamp(graphics, this.font, Component.translatable("fairtrade.order.form.stamp"), x + SHEET_W * 0.68F,
				y + this.headHeight() + 46.0F, PaperSheet.STAMP_DONE);
		}

		PriceFloor.Breakdown breakdown = this.form.breakdown();
		if (breakdown != null && mouseX >= this.priceX && mouseX < this.priceX + this.priceW && mouseY >= this.priceY && mouseY < this.priceY + 9) {
			graphics.setComponentTooltipForNextFrame(this.font, PriceLines.lines(breakdown, this.form.deposit() + this.form.remainder()), mouseX, mouseY);
		}
	}

	// ---- Signing --------------------------------------------------------------------------------------------------------

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		SignaturePad pad = this.signing();
		if (pad != null && pad.press(event.x(), event.y(), event.button())) {
			this.updateSign();
			return true;
		}

		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		SignaturePad pad = this.signing();
		if (pad != null && pad.drag(event.x(), event.y())) {
			this.updateSign();
			return true;
		}

		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		SignaturePad pad = this.signing();
		return pad != null && pad.release() || super.mouseReleased(event);
	}

	/** What the form is for, for tests. */
	public OrderForm.Mode mode() {
		return this.mode;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
