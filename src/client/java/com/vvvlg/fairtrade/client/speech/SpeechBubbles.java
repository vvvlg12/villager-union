package com.vvvlg.fairtrade.client.speech;

import com.mojang.blaze3d.vertex.PoseStack;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.network.SpeechPayload;
import com.vvvlg.fairtrade.speech.BubbleMath;
import com.vvvlg.fairtrade.speech.SpeechMode;
import com.vvvlg.fairtrade.speech.SpeechStyle;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What villagers say, over their heads: a bubble drawn like a name tag (it turns to the camera, walls hide it), about
 * three seconds, fading in and out; a chant bigger, red and shaking. Or in chat, as the player chose (client.speech).
 */
public final class SpeechBubbles {
	private static final Map<Integer, Bubble> BUBBLES = new HashMap<>();
	/** A bubble's widest line, in a name tag's pixels. */
	private static final int WIDTH = 140;
	private static final int LINE = 10;
	/** A name tag's size in the world: a pixel of its text this many blocks. */
	private static final float PIXEL = 0.025F;
	/** Blocks over the head; more over a name tag. */
	private static final double OVER_HEAD = 0.55;
	private static final double OVER_NAME = 0.35;
	private static final int FULL_BRIGHT = 0xF000F0;
	/** The bubble a little see-through, as a name tag's background. */
	private static final double BACKGROUND_ALPHA = 0.85;
	private static final String TAIL = "▼";

	private SpeechBubbles() {
	}

	/**
	 * A bubble.
	 *
	 * @param start  when it came, milliseconds
	 * @param life   how long it stays, milliseconds
	 */
	private record Bubble(Component text, SpeechStyle.Look look, long start, long life) {
	}

	/** A villager said something: a bubble over it, a line in chat, or both. */
	public static void receive(SpeechPayload payload) {
		Minecraft minecraft = Minecraft.getInstance();
		SpeechMode mode = ConfigManager.get().client.speech;
		if (mode.bubbles()) {
			BUBBLES.put(payload.entity(), new Bubble(payload.text(), payload.look(), now(), payload.ticks() * 50L));
			if (!mode.chat() && !payload.note().getString().isEmpty()) {
				minecraft.gui.hud.setOverlayMessage(payload.note(), false);
			}
		}

		if (mode.chat()) {
			if (payload.overlay()) {
				minecraft.gui.hud.setOverlayMessage(payload.line(), false);
			} else {
				minecraft.gui.hud.getChat().addClientSystemMessage(payload.line());
			}
		}
	}

	/** Adds the bubbles to the frame; the pose stack is relative to the camera. */
	public static void submit(SubmitNodeCollector collector, PoseStack poseStack, CameraRenderState camera) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (BUBBLES.isEmpty() || level == null) {
			return;
		}

		long now = now();
		float partialTick = minecraft.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Font font = minecraft.font;
		for (Iterator<Map.Entry<Integer, Bubble>> it = BUBBLES.entrySet().iterator(); it.hasNext(); ) {
			Map.Entry<Integer, Bubble> entry = it.next();
			Bubble bubble = entry.getValue();
			Entity speaker = level.getEntity(entry.getKey());
			long age = now - bubble.start();
			if (speaker == null || !speaker.isAlive() || age >= bubble.life()) {
				it.remove();
				continue;
			}

			Vec3 at = speaker.getPosition(partialTick).add(0.0, speaker.getBbHeight() + OVER_HEAD + (speaker.shouldShowName() ? OVER_NAME : 0.0), 0.0);
			double alpha = BubbleMath.alpha(age, bubble.life());
			if (!BubbleMath.heard(at.distanceTo(camera.pos)) || alpha <= 0.03) {
				continue;
			}

			poseStack.pushPose();
			poseStack.translate(at.x - camera.pos.x, at.y - camera.pos.y, at.z - camera.pos.z);
			com.vvvlg.fairtrade.client.version.PoseBridge.rotate(poseStack, camera.orientation);
			float scale = PIXEL * bubble.look().scale();
			poseStack.scale(scale, -scale, scale);
			draw(collector, poseStack, font, bubble, age, alpha);
			poseStack.popPose();
		}
	}

	/** The bubble, its bottom (the tail's tip) at 0, 0: lines of words on the bubble's color, padded to about one width. */
	private static void draw(SubmitNodeCollector collector, PoseStack poseStack, Font font, Bubble bubble, long age, double alpha) {
		SpeechStyle.Look look = bubble.look();
		double[] shake = look.shakes() ? BubbleMath.shake(age) : new double[] {0.0, 0.0};
		int text = SpeechStyle.withAlpha(look.text(), alpha);
		int background = SpeechStyle.withAlpha(look.background(), alpha * BACKGROUND_ALPHA);
		List<FormattedCharSequence> lines = font.split(bubble.text(), WIDTH);
		int widest = 0;
		for (FormattedCharSequence line : lines) {
			widest = Math.max(widest, font.width(line));
		}

		int space = Math.max(1, font.width(" "));
		float top = -lines.size() * LINE - LINE / 2.0F + (float) shake[1];
		for (int i = 0; i < lines.size(); i++) {
			FormattedCharSequence line = padded(lines.get(i), (widest - font.width(lines.get(i))) / 2 / space);
			float x = -font.width(line) / 2.0F + (float) shake[0];
			collector.submitText(poseStack, x, top + i * LINE, line, false, Font.DisplayMode.NORMAL, FULL_BRIGHT, text, background, 0);
		}

		FormattedCharSequence tail = FormattedCharSequence.forward(TAIL, Style.EMPTY);
		collector.submitText(poseStack, -font.width(tail) / 2.0F + (float) shake[0], top + lines.size() * LINE - 2.0F, tail, false,
			Font.DisplayMode.NORMAL, FULL_BRIGHT, background, 0, 0);
	}

	/** The line with this many spaces on either side, so that the lines of a bubble are about as wide. */
	private static FormattedCharSequence padded(FormattedCharSequence line, int spaces) {
		if (spaces <= 0) {
			return line;
		}

		FormattedCharSequence pad = FormattedCharSequence.forward(" ".repeat(spaces), Style.EMPTY);
		return FormattedCharSequence.composite(List.of(pad, line, pad));
	}

	private static long now() {
		return System.nanoTime() / 1_000_000L;
	}

	/** The looks of the bubbles showing now, for the tests. */
	public static List<SpeechStyle.Look> showing() {
		List<SpeechStyle.Look> looks = new ArrayList<>();
		long now = now();
		for (Bubble bubble : BUBBLES.values()) {
			if (now - bubble.start() < bubble.life()) {
				looks.add(bubble.look());
			}
		}

		return looks;
	}

	/** The player left the world or the server. */
	public static void clear() {
		BUBBLES.clear();
	}
}
