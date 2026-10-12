package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player pressed "More" on the union tablet; the server answers with the journal of the bell's
 * village with them ({@link UnionJournalPayload}).
 *
 * @param bell  the bell the tablet shows
 */
public record UnionJournalRequestPayload(BlockPos bell) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UnionJournalRequestPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("union_journal_request"));

	public static final StreamCodec<RegistryFriendlyByteBuf, UnionJournalRequestPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, UnionJournalRequestPayload::bell,
		UnionJournalRequestPayload::new
	);

	@Override
	public CustomPacketPayload.Type<UnionJournalRequestPayload> type() {
		return TYPE;
	}
}
