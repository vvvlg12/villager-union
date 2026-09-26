package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.market.MarketListing;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the market board screen with these traders.
 *
 * @param board   the board that was used; sent back with {@link LocateTraderPayload}
 * @param radius  search radius, for the title
 */
public record MarketBoardPayload(BlockPos board, int radius, List<MarketListing> listings) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<MarketBoardPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("market_board"));

	public static final StreamCodec<RegistryFriendlyByteBuf, MarketBoardPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, MarketBoardPayload::board,
		ByteBufCodecs.VAR_INT, MarketBoardPayload::radius,
		MarketListing.STREAM_CODEC.apply(ByteBufCodecs.list()), MarketBoardPayload::listings,
		MarketBoardPayload::new
	);

	@Override
	public CustomPacketPayload.Type<MarketBoardPayload> type() {
		return TYPE;
	}
}
