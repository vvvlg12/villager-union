package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player accepted the master's special order (declining sends nothing).
 *
 * @param villager  the master's entity id
 */
public record OrderAnswerPayload(int villager) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OrderAnswerPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("order_answer"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OrderAnswerPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, OrderAnswerPayload::villager,
		OrderAnswerPayload::new
	);

	@Override
	public CustomPacketPayload.Type<OrderAnswerPayload> type() {
		return TYPE;
	}
}
