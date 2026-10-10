package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player signed the petition, or refused it.
 *
 * @param id         the petition
 * @param sign       signed (else refused)
 * @param signature  the strokes the player drew: each point packed as {@code x << 8 | y} on the signature line's
 *                   {@link #WIDTH} x {@link #HEIGHT} grid, with {@link #STROKE} set on the first point of each stroke
 */
public record PetitionAnswerPayload(UUID id, boolean sign, List<Integer> signature) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PetitionAnswerPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("petition_answer"));

	/** The signature line, in GUI pixels. */
	public static final int WIDTH = 140;
	public static final int HEIGHT = 34;
	/** Set on the first point of a stroke. */
	public static final int STROKE = 1 << 16;
	public static final int MAX_POINTS = 800;

	public static final StreamCodec<ByteBuf, List<Integer>> SIGNATURE_CODEC = ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_POINTS));

	public static final StreamCodec<RegistryFriendlyByteBuf, PetitionAnswerPayload> CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, PetitionAnswerPayload::id,
		ByteBufCodecs.BOOL, PetitionAnswerPayload::sign,
		SIGNATURE_CODEC, PetitionAnswerPayload::signature,
		PetitionAnswerPayload::new
	);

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

	@Override
	public CustomPacketPayload.Type<PetitionAnswerPayload> type() {
		return TYPE;
	}
}
