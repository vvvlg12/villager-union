package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.VillageCalendar;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the wall calendar.
 *
 * @param calendar  the calendar block
 * @param today     the in-game day now (0 is the world's first)
 * @param village   the nearest bell keeps the calendar: its days off and market days show
 * @param bell      there is a bell near: days can be marked (the marks are kept on it)
 * @param settings  the server's calendar: days a week, a month, months a year, market every, day off every
 * @param marks     the days marked at that bell
 */
public record CalendarPayload(BlockPos calendar, long today, boolean village, boolean bell, List<Integer> settings, List<Long> marks)
	implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<CalendarPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("calendar"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CalendarPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, CalendarPayload::calendar,
		ByteBufCodecs.VAR_LONG, CalendarPayload::today,
		ByteBufCodecs.BOOL, CalendarPayload::village,
		ByteBufCodecs.BOOL, CalendarPayload::bell,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(8)), CalendarPayload::settings,
		ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list(256)), CalendarPayload::marks,
		CalendarPayload::new
	);

	public static List<Integer> settings(VillageCalendar calendar) {
		return List.of(calendar.daysPerWeek(), calendar.daysPerMonth(), calendar.monthsPerYear(), calendar.marketEvery(), calendar.dayOffEvery());
	}

	/** The server's calendar, as {@link #settings(VillageCalendar)} sent it. */
	public VillageCalendar math() {
		List<Integer> s = this.settings;
		return s.size() < 5 ? new VillageCalendar(7, 30, 12, 0, 0) : new VillageCalendar(s.get(0), s.get(1), s.get(2), s.get(3), s.get(4));
	}

	@Override
	public CustomPacketPayload.Type<CalendarPayload> type() {
		return TYPE;
	}
}
