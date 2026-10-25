package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player marked a day on the wall calendar, or took the mark off.
 *
 * @param calendar  the calendar block it was done at
 * @param day       the in-game day
 */
public record CalendarMarkPayload(BlockPos calendar, long day) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<CalendarMarkPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("calendar_mark"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CalendarMarkPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, CalendarMarkPayload::calendar,
		ByteBufCodecs.VAR_LONG, CalendarMarkPayload::day,
		CalendarMarkPayload::new
	);

	@Override
	public CustomPacketPayload.Type<CalendarMarkPayload> type() {
		return TYPE;
	}
}
