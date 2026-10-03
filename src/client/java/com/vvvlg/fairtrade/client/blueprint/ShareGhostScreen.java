package com.vvvlg.fairtrade.client.blueprint;

import com.vvvlg.fairtrade.network.ShareGhostPayload;

import java.util.List;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

/**
 * Who sees the player's blueprint ghost (key J): only the player, everyone, or the players it picks from those in the
 * game. A button per player; a ticked one sees the ghost.
 */
public class ShareGhostScreen extends Screen {
	private static final int WHITE = 0xFFFFFFFF;
	private static final int GRAY = 0xFFA0A0A0;
	private static final int BUTTON_WIDTH = 140;
	private static final int MAX_ROWS = 8;

	public ShareGhostScreen() {
		super(Component.translatable("fairtrade.ghost.share.title"));
	}

	private int top() {
		return Math.max(10, this.height / 2 - 110);
	}

	@Override
	protected void init() {
		int center = this.width / 2;
		int top = this.top();
		int audience = GhostSharing.audience();
		this.addRenderableWidget(Button.builder(mark(Component.translatable("fairtrade.ghost.share.only_me"), audience == ShareGhostPayload.ONLY_ME),
			button -> {
				GhostSharing.onlyMe();
				this.rebuildWidgets();
			}).bounds(center - BUTTON_WIDTH - 4, top + 24, BUTTON_WIDTH, 20).build());
		this.addRenderableWidget(Button.builder(mark(Component.translatable("fairtrade.ghost.share.everyone"), audience == ShareGhostPayload.EVERYONE),
			button -> {
				GhostSharing.everyone();
				this.rebuildWidgets();
			}).bounds(center + 4, top + 24, BUTTON_WIDTH, 20).build());

		List<PlayerInfo> others = GhostSharing.others(this.minecraft);
		// As many rows as fit above the Done button on this screen, two columns of them.
		int rows = Math.clamp((this.height - top - 64 - 36) / 22, 1, MAX_ROWS);
		int shown = Math.min(others.size(), 2 * rows);
		for (int i = 0; i < shown; i++) {
			PlayerInfo info = others.get(i);
			int x = i < rows ? center - BUTTON_WIDTH - 4 : center + 4;
			int y = top + 64 + (i % rows) * 22;
			this.addRenderableWidget(Button.builder(mark(Component.literal(info.getProfile().name()), GhostSharing.chosen(info.getProfile().id())),
				button -> {
					GhostSharing.toggle(info.getProfile().id(), info.getProfile().name());
					this.rebuildWidgets();
				}).bounds(x, y, BUTTON_WIDTH, 20).build());
		}

		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
			.bounds(center - 60, top + 64 + Math.max(1, Math.min(shown, rows)) * 22 + 8, 120, 20).build());
	}

	/** "[x] Alex" for the one chosen, "[ ] Alex" for the others. */
	private static Component mark(Component label, boolean on) {
		return Component.literal(on ? "[x] " : "[ ] ").append(label);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int top = this.top();
		graphics.centeredText(this.font, this.title, this.width / 2, top, WHITE);
		graphics.centeredText(this.font, GhostSharing.describe(), this.width / 2, top + 12, GRAY);
		boolean nobody = GhostSharing.others(this.minecraft).isEmpty();
		graphics.centeredText(this.font, Component.translatable(nobody ? "fairtrade.ghost.share.nobody_else" : "fairtrade.ghost.share.players"),
			this.width / 2, top + 50, GRAY);
	}

	@Override
	public void onClose() {
		super.onClose();
		if (this.minecraft != null) {
			this.minecraft.gui.hud.setOverlayMessage(GhostSharing.describe(), false);
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
