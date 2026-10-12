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
 * @param signature  the strokes the player drew, see {@link Signature}
 */
public record PetitionAnswerPayload(UUID id, boolean sign, List<Integer> signature) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PetitionAnswerPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("petition_answer"));

	/** The signature line, in GUI pixels: see {@link Signature}. */
	public static final int WIDTH = Signature.WIDTH;
	public static final int HEIGHT = Signature.HEIGHT;
	public static final int STROKE = Signature.STROKE;
	public static final int MAX_POINTS = Signature.MAX_POINTS;

	public static final StreamCodec<ByteBuf, List<Integer>> SIGNATURE_CODEC = Signature.CODEC;

	public static final StreamCodec<RegistryFriendlyByteBuf, PetitionAnswerPayload> CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, PetitionAnswerPayload::id,
		ByteBufCodecs.BOOL, PetitionAnswerPayload::sign,
		SIGNATURE_CODEC, PetitionAnswerPayload::signature,
		PetitionAnswerPayload::new
	);

	public static int point(int x, int y, boolean stroke) {
		return Signature.point(x, y, stroke);
	}

	public static boolean valid(List<Integer> signature) {
		return Signature.valid(signature);
	}

	@Override
	public CustomPacketPayload.Type<PetitionAnswerPayload> type() {
		return TYPE;
	}
}
