package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player signed for a ready special order on its form (the Received line), its ticket handed to
 * the master. The master then hands it over.
 *
 * @param villager   the master's entity id
 * @param id         the order's number, from the ticket
 * @param signature  the Received signature, see {@link Signature}
 */
public record OrderReceivePayload(int villager, int id, List<Integer> signature) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OrderReceivePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("order_receive"));

	public static final StreamCodec<RegistryFriendlyByteBuf, OrderReceivePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, OrderReceivePayload::villager,
		ByteBufCodecs.VAR_INT, OrderReceivePayload::id,
		Signature.CODEC, OrderReceivePayload::signature,
		OrderReceivePayload::new
	);

	@Override
	public CustomPacketPayload.Type<OrderReceivePayload> type() {
		return TYPE;
	}
}
