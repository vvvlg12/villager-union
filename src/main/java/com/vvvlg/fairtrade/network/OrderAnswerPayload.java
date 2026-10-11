package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player signed the master's special order form (refusing sends nothing).
 *
 * @param villager   the master's entity id
 * @param signature  the customer's signature, see {@link Signature}
 */
public record OrderAnswerPayload(int villager, List<Integer> signature) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OrderAnswerPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("order_answer"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OrderAnswerPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, OrderAnswerPayload::villager,
		Signature.CODEC, OrderAnswerPayload::signature,
		OrderAnswerPayload::new
	);

	@Override
	public CustomPacketPayload.Type<OrderAnswerPayload> type() {
		return TYPE;
	}
}
