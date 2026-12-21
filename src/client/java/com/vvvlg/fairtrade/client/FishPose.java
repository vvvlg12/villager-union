package com.vvvlg.fairtrade.client;

import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.FishScore;
import com.vvvlg.fairtrade.fish.FishKind;
import com.vvvlg.fairtrade.fish.SingingFish;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

/**
 * How a singing fish stands at a moment, for its renderer (each game version has its own, this part they share): how
 * far it has turned out from the plaque, how wide its mouth is open, its tail's beat, how puffed up a pufferfish is, all
 * worked out from the song the server sent ({@link FishScore}). And the item stacks that draw its parts.
 *
 * @param turn  0 flat on the plaque, 1 turned out
 * @param jaw   0 shut, 1 wide open
 * @param tail  -1 to 1
 * @param puff  0 to 1
 */
public record FishPose(float turn, float jaw, float tail, float puff) {
	/**
	 * How far each move goes, in degrees: the body stirs on the board (it stays on it), the head turns out from it, the jaw
	 * drops, the tail beats.
	 */
	public static final float TURN_DEGREES = 5.0F;
	public static final float HEAD_DEGREES = 30.0F;
	public static final float NOD_DEGREES = 8.0F;
	public static final float JAW_DEGREES = 32.0F;
	public static final float TAIL_DEGREES = 30.0F;
	/** A pufferfish at its fullest, as a scale. */
	public static final float PUFF_SCALE = 0.3F;
	/** The fish's back on the board, in sixteenths: it turns out about there. */
	public static final float BACK = 14.5F;
	/** How far out from the board the head turns about (its back corner sinks into the board, its seam stays shut). */
	public static final float NECK = 12.75F;
	/** Its parts in the item model's custom model data (items/singing_fish.json). */
	public static final int BODY = 1;
	public static final int HEAD = 2;
	public static final int JAW = 3;
	public static final int TAIL = 4;
	public static final int HAT = 5;
	public static final List<Integer> PARTS = List.of(BODY, HEAD, JAW, TAIL, HAT);
	private static final Map<FishKind, Map<Integer, ItemStack>> STACKS = new EnumMap<>(FishKind.class);

	public static final FishPose REST = new FishPose(0.0F, 0.0F, 0.0F, 0.0F);

	/** The fish at this game time (with the partial tick). */
	public static FishPose of(SingingFish.Show show, double time, FishKind kind) {
		float turn = 0.0F;
		float jaw = 0.0F;
		float tail = 0.0F;
		float puff = 0.0F;
		if (show.start >= 0) {
			float ticks = (float) (time - show.start);
			if (ticks < FishScore.showTicks(show.steps, show.stepTicks)) {
				int[] voice = show.voiceSteps();
				turn = FishScore.turn(ticks, show.steps, show.stepTicks);
				jaw = FishScore.mouth(voice, show.stepTicks, ticks);
				tail = FishScore.tail(voice, show.chorus, show.stepTicks, ticks);
				puff = kind.puffs() ? FishScore.puff(show.chorus, show.stepTicks, ticks) : 0.0F;
			}
		}

		if (show.twitch >= 0) {
			float ticks = (float) (time - show.twitch);
			turn = Math.max(turn, FishScore.twitchTurn(ticks));
			tail += FishScore.twitchTail(ticks);
		}

		return new FishPose(turn, jaw, tail, puff);
	}

	/**
	 * The tail's turn about its root, in degrees: it keeps level with the board while the fish is turned out (or it
	 * would sink into the board), and beats outwards, away from it.
	 */
	/** The head's turn out from the board, in degrees: out while it sings, a little further with each note. */
	public static float headDegrees(FishPose pose) {
		return pose.turn() * HEAD_DEGREES + pose.jaw() * NOD_DEGREES;
	}

	public static float tailDegrees(FishPose pose) {
		return pose.turn() * TURN_DEGREES + Math.abs(pose.tail()) * TAIL_DEGREES;
	}

	/** The stack that draws a part of a kind of fish (one of {@link #PARTS}); EMPTY with the mod's content off. */
	public static ItemStack part(FishKind kind, int part) {
		return STACKS.computeIfAbsent(kind, k -> new java.util.HashMap<>()).computeIfAbsent(part, p -> {
			ItemStack stack = FairTradeContent.singingFish(kind, true);
			if (!stack.isEmpty()) {
				stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) p), List.of(), List.of(), List.of()));
			}

			return stack;
		});
	}
}
