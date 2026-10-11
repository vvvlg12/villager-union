package com.vvvlg.fairtrade.network;

import io.netty.buffer.ByteBuf;

import java.util.Arrays;
import java.util.List;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * A signature drawn with the mouse on a signature line (a petition, a special order's form): the strokes as points,
 * each packed as {@code x << 8 | y} on the line's {@link #WIDTH} x {@link #HEIGHT} grid, with {@link #STROKE} set on
 * the first point of each stroke. The server takes one only if it is {@link #valid}.
 */
public final class Signature {
	/** The signature line, in GUI pixels. */
	public static final int WIDTH = 140;
	public static final int HEIGHT = 34;
	/** Set on the first point of a stroke. */
	public static final int STROKE = 1 << 16;
	public static final int MAX_POINTS = 800;

	public static final StreamCodec<ByteBuf, List<Integer>> CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_POINTS));

	private Signature() {
	}

	public static int point(int x, int y, boolean stroke) {
		return (stroke ? STROKE : 0) | x << 8 | y;
	}

	public static int x(int point) {
		return point >> 8 & 0xFF;
	}

	public static int y(int point) {
		return point & 0xFF;
	}

	public static boolean startsStroke(int point) {
		return (point & STROKE) != 0;
	}

	/** Something drawn, every point on the line, and the first starting a stroke. */
	public static boolean valid(List<Integer> signature) {
		if (signature.isEmpty() || signature.size() > MAX_POINTS || !startsStroke(signature.getFirst())) {
			return false;
		}

		for (int point : signature) {
			if ((point & ~(STROKE | 0xFFFF)) != 0 || x(point) >= WIDTH || y(point) >= HEIGHT) {
				return false;
			}
		}

		return true;
	}

	/** The signature as kept on an item, or an empty one if it isn't {@link #valid}. */
	public static int[] stored(List<Integer> signature) {
		return valid(signature) ? signature.stream().mapToInt(Integer::intValue).toArray() : new int[0];
	}

	/** A signature kept on an item, or an empty list if it isn't {@link #valid} (an old or tampered item). */
	public static List<Integer> read(int[] stored) {
		List<Integer> signature = Arrays.stream(stored).boxed().toList();
		return valid(signature) ? signature : List.of();
	}
}
