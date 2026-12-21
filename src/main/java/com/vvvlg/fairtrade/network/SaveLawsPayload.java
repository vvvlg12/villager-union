package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.WorkSchedule;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player saved the laws screen.
 *
 * @param bell      the bell of a bell screen
 * @param entityId  the villager of a villager screen, or -1 for a bell
 * @param schedule  the new working day
 * @param reset     villager screen only: drop its own schedule and follow the village laws again
 * @param calendar  bell screen only: the village keeps the calendar
 * @param quiet     bell screen only: singing fish are against the law at night
 */
public record SaveLawsPayload(BlockPos bell, int entityId, WorkSchedule schedule, boolean reset, boolean calendar, boolean quiet)
	implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SaveLawsPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("save_laws"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SaveLawsPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SaveLawsPayload::bell,
		ByteBufCodecs.VAR_INT, SaveLawsPayload::entityId,
		LawsScreenPayload.SCHEDULE_CODEC, SaveLawsPayload::schedule,
		ByteBufCodecs.BOOL, SaveLawsPayload::reset,
		ByteBufCodecs.BOOL, SaveLawsPayload::calendar,
		ByteBufCodecs.BOOL, SaveLawsPayload::quiet,
		SaveLawsPayload::new
	);

	/** Without the quiet nights. */
	public SaveLawsPayload(BlockPos bell, int entityId, WorkSchedule schedule, boolean reset, boolean calendar) {
		this(bell, entityId, schedule, reset, calendar, false);
	}

	@Override
	public CustomPacketPayload.Type<SaveLawsPayload> type() {
		return TYPE;
	}
}
