package com.vvvlg.fairtrade.client.blueprint;

import com.vvvlg.fairtrade.network.SelectionFramePayload;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;

/**
 * The area this player picked with a stick to save as a blueprint, as the server sent it: {@link GhostDrawing} draws a
 * frame round it, in the colour the server chose (green when it fits a blueprint, red when it is too big).
 */
public final class SelectionFrame {
	private static @Nullable SelectionFramePayload current;

	private SelectionFrame() {
	}

	public static void receive(SelectionFramePayload payload) {
		current = payload.shown() ? payload : null;
	}

	public static void clear() {
		current = null;
	}

	/** The frame to draw in this level, if there is one. */
	public static Optional<Frame> drawn(Level level) {
		SelectionFramePayload payload = current;
		if (payload == null || !level.dimension().identifier().equals(payload.dimension())) {
			return Optional.empty();
		}

		return Optional.of(new Frame(BlockPos.min(payload.from(), payload.to()), BlockPos.max(payload.from(), payload.to()), payload.color()));
	}

	/** @param color  ARGB */
	public record Frame(BlockPos min, BlockPos max, int color) {
	}
}
