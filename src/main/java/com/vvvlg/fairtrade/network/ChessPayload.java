package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: a game of chess against the Stalefish, as it stands. Opens the chess screen, or brings it up to
 * date. The player is white.
 *
 * @param fish     the Stalefish played against
 * @param fen      the position
 * @param lastMove the last move made (see {@link com.vvvlg.fairtrade.core.ChessBoard#move}), or -1
 * @param result   {@link #PLAYING}, {@link #WON} (the player), {@link #LOST} or {@link #DRAWN}
 * @param line     what the fish says
 * @param eval     how the fish sees the position, in hundredths of a pawn for white
 * @param cat      what the ginger cat playing for the player says; empty with no cat at the board
 */
public record ChessPayload(BlockPos fish, String fen, int lastMove, int result, Component line, int eval, Component cat) implements CustomPacketPayload {
	public static final int PLAYING = 0;
	public static final int WON = 1;
	public static final int LOST = 2;
	public static final int DRAWN = 3;
	/** The fish was taken down: the game is off. */
	public static final int GONE = 4;
	public static final CustomPacketPayload.Type<ChessPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("chess"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ChessPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, ChessPayload::fish,
		ByteBufCodecs.stringUtf8(128), ChessPayload::fen,
		ByteBufCodecs.VAR_INT, ChessPayload::lastMove,
		ByteBufCodecs.VAR_INT, ChessPayload::result,
		ComponentSerialization.TRUSTED_STREAM_CODEC, ChessPayload::line,
		ByteBufCodecs.VAR_INT, ChessPayload::eval,
		ComponentSerialization.TRUSTED_STREAM_CODEC, ChessPayload::cat,
		ChessPayload::new
	);

	@Override
	public CustomPacketPayload.Type<ChessPayload> type() {
		return TYPE;
	}
}
