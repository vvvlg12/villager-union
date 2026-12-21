package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player's move against the Stalefish ({@link com.vvvlg.fairtrade.core.ChessBoard#move}), or
 * {@link #RESIGN}, or {@link #NEW_GAME}. The server checks it is the player's game and a legal move.
 */
public record ChessMovePayload(BlockPos fish, int move) implements CustomPacketPayload {
	public static final int RESIGN = -1;
	public static final int NEW_GAME = -2;
	/** The player closed the chess screen: no more updates till it opens again. */
	public static final int CLOSED = -3;
	public static final int OFFER_DRAW = -4;
	public static final CustomPacketPayload.Type<ChessMovePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("chess_move"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ChessMovePayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, ChessMovePayload::fish,
		ByteBufCodecs.VAR_INT, ChessMovePayload::move,
		ChessMovePayload::new
	);

	@Override
	public CustomPacketPayload.Type<ChessMovePayload> type() {
		return TYPE;
	}
}
