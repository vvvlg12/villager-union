package com.vvvlg.fairtrade.client.speech;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * What villagers say, over their heads, on 1.21.1: the same bubble as 26.x's (a name tag's look, about three seconds,
 * fading in and out, a chant bigger, red and shaking), drawn straight into the level's buffers after the entities
 * (1.21.1 has no SubmitNodeCollector); or in chat, as the player chose (client.speech).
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
	/** The tail under the bubble: half its width and its height, in a name tag's pixels. */
	private static final float TAIL_HALF = 3.0F;
	private static final float TAIL_HIGH = 4.0F;
	/** Depth of the bubble behind its text, as a name tag's background. */
	private static final float BEHIND = -0.01F;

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
				minecraft.gui.setOverlayMessage(payload.note(), false);
			}
		}

		if (mode.chat()) {
			if (payload.overlay()) {
				minecraft.gui.setOverlayMessage(payload.line(), false);
			} else {
				minecraft.gui.getChat().addMessage(payload.line());
			}
		}
	}

	/**
	 * Draws the bubbles; the pose stack is relative to the camera (the level's own after the entities), the buffers are
	 * the level's, which the game ends later in the frame.
	 */
	public static void render(PoseStack poseStack, MultiBufferSource buffers, Camera camera, float partialTick) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientLevel level = minecraft.level;
		if (BUBBLES.isEmpty() || level == null) {
			return;
		}

		long now = now();
		Vec3 eye = camera.getPosition();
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
			if (!BubbleMath.heard(at.distanceTo(eye)) || alpha <= 0.03) {
				continue;
			}

			poseStack.pushPose();
			poseStack.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
			poseStack.mulPose(camera.rotation());
			float scale = PIXEL * bubble.look().scale();
			poseStack.scale(scale, -scale, scale);
			draw(buffers, poseStack, font, bubble, age, alpha);
			poseStack.popPose();
		}
	}

	/** The bubble, its bottom (the tail's tip) at 0, 0: lines of words on the bubble's color, padded to about one width. */
	private static void draw(MultiBufferSource buffers, PoseStack poseStack, Font font, Bubble bubble, long age, double alpha) {
		SpeechStyle.Look look = bubble.look();
		double[] shake = look.shakes() ? BubbleMath.shake(age) : new double[] {0.0, 0.0};
		int text = SpeechStyle.withAlpha(look.text(), alpha);
		int background = SpeechStyle.withAlpha(look.background(), alpha * BACKGROUND_ALPHA);
		List<FormattedCharSequence> lines = font.split(bubble.text(), WIDTH);
		int widest = 0;
		for (FormattedCharSequence line : lines) {
			widest = Math.max(widest, font.width(line));
		}

		float dx = (float) shake[0];
		float top = -lines.size() * LINE - LINE / 2.0F + (float) shake[1];
		for (int i = 0; i < lines.size(); i++) {
			FormattedCharSequence line = lines.get(i);
			font.drawInBatch(line, -font.width(line) / 2.0F + dx, top + i * LINE, text, false, poseStack.last().pose(), buffers,
				Font.DisplayMode.NORMAL, 0, FULL_BRIGHT);
		}

		// The bubble and its tail are our own quads, not the text's background, as on 26.x: in the name tag's background
		// layer (position, color, light), so walls hide it as they hide the text.
		float left = -widest / 2.0F - 1.0F + dx;
		float right = widest / 2.0F + 1.0F + dx;
		float bottom = top + lines.size() * LINE - 1.0F;
		VertexConsumer buffer = buffers.getBuffer(RenderType.textBackground());
		PoseStack.Pose pose = poseStack.last();
		quad(pose, buffer, left, top - 1.0F, right, top - 1.0F, right, bottom, left, bottom, background);
		// A quad with two corners at the tip is the tail's triangle.
		quad(pose, buffer, dx - TAIL_HALF, bottom, dx + TAIL_HALF, bottom, dx, bottom + TAIL_HIGH, dx, bottom + TAIL_HIGH, background);
	}

	/** A quad of one color, a little behind the text as a name tag's background is; corners clockwise from the top left. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float x1, float y1, float x2, float y2,
		float x3, float y3, int color) {
		buffer.addVertex(pose, x0, y0, BEHIND).setColor(color).setLight(FULL_BRIGHT);
		buffer.addVertex(pose, x3, y3, BEHIND).setColor(color).setLight(FULL_BRIGHT);
		buffer.addVertex(pose, x2, y2, BEHIND).setColor(color).setLight(FULL_BRIGHT);
		buffer.addVertex(pose, x1, y1, BEHIND).setColor(color).setLight(FULL_BRIGHT);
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
