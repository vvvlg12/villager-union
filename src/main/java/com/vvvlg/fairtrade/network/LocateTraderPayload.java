package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player picked a trader on the market board and wants it highlighted.
 *
 * @param board     the board the list came from
 * @param entityId  the villager's entity id
 */
public record LocateTraderPayload(BlockPos board, int entityId) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<LocateTraderPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("locate_trader"));

	public static final StreamCodec<RegistryFriendlyByteBuf, LocateTraderPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, LocateTraderPayload::board,
		ByteBufCodecs.VAR_INT, LocateTraderPayload::entityId,
		LocateTraderPayload::new
	);

	@Override
	public CustomPacketPayload.Type<LocateTraderPayload> type() {
		return TYPE;
	}
}
