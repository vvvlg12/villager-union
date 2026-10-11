package com.vvvlg.fairtrade.client.paper;

import com.mojang.blaze3d.platform.InputConstants;
import com.vvvlg.fairtrade.network.Signature;

import java.util.ArrayList;
import java.util.List;

/**
 * A signature line to sign on with the mouse: press the left button on it and draw. It keeps the strokes as
 * {@link Signature} points; the screen it is on says where it is and passes the mouse on.
 */
public final class SignaturePad {
	private final List<Integer> points;
	private int x;
	private int y;
	private boolean drawing;

	/** @param signature  what is on the line already: an empty list to sign, or the signature to show */
	public SignaturePad(List<Integer> signature) {
		this.points = new ArrayList<>(signature);
	}

	/** Puts the line's top left here (the screen lays it out). */
	public void moveTo(int x, int y) {
		this.x = x;
		this.y = y;
	}

	public int x() {
		return this.x;
	}

	public int y() {
		return this.y;
	}

	public List<Integer> points() {
		return List.copyOf(this.points);
	}

	public boolean valid() {
		return Signature.valid(this.points);
	}

	public void clear() {
		this.points.clear();
	}

	public boolean over(double mouseX, double mouseY) {
		return mouseX >= this.x && mouseX < this.x + Signature.WIDTH && mouseY >= this.y && mouseY < this.y + Signature.HEIGHT;
	}

	/** A mouse button pressed: the left one on the line starts a stroke. True if the pad took it. */
	public boolean press(double mouseX, double mouseY, int button) {
		if (button != InputConstants.MOUSE_BUTTON_LEFT || !this.over(mouseX, mouseY)) {
			return false;
		}

		this.drawing = true;
		this.add(mouseX, mouseY, true);
		return true;
	}

	/** The mouse dragged: the stroke goes on. True if the pad took it. */
	public boolean drag(double mouseX, double mouseY) {
		if (this.drawing) {
			this.add(mouseX, mouseY, false);
		}

		return this.drawing;
	}

	/** The mouse button released: the stroke ends. True if the pad took it. */
	public boolean release() {
		boolean was = this.drawing;
		this.drawing = false;
		return was;
	}

	private void add(double mouseX, double mouseY, boolean stroke) {
		if (this.points.size() >= Signature.MAX_POINTS) {
			return;
		}

		int px = Math.clamp((int) Math.floor(mouseX) - this.x, 0, Signature.WIDTH - 1);
		int py = Math.clamp((int) Math.floor(mouseY) - this.y, 0, Signature.HEIGHT - 1);
		int point = Signature.point(px, py, stroke);
		if (!stroke && !this.points.isEmpty() && (this.points.getLast() & ~Signature.STROKE) == point) {
			return;
		}

		this.points.add(point);
	}
}
