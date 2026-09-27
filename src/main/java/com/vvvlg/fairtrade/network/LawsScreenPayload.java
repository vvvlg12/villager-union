package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;

import io.netty.buffer.ByteBuf;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the laws screen of a bell (entityId -1) or of one villager.
 *
 * @param bell            the bell, or the village's bell for a villager; {@link BlockPos#ZERO} without one
 * @param entityId        the villager's entity id, or -1 for the bell's own screen
 * @param title           bell or villager name
 * @param schedule        the working day in force
 * @param villageSchedule the working day the village laws would give (vanilla's without laws)
 * @param source          {@link Laws.Source} ordinal
 * @param owner           name of the bell's owner, empty if nobody claimed it
 * @param canEdit         the player may change the schedule
 * @param fatigue         the villager's fatigue, 0-100, or -1 for a bell
 * @param fatigueLevel    {@link FatigueMath.Level} ordinal
 * @param fatigueMath     the server's fatigue rates, to show what a schedule will do while it is being edited
 */
public record LawsScreenPayload(
	BlockPos bell,
	int entityId,
	Component title,
	WorkSchedule schedule,
	WorkSchedule villageSchedule,
	int source,
	String owner,
	boolean canEdit,
	int fatigue,
	int fatigueLevel,
	FatigueMath fatigueMath
) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<LawsScreenPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("laws_screen"));

	public static final StreamCodec<ByteBuf, WorkSchedule> SCHEDULE_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, WorkSchedule::wakeUp,
		ByteBufCodecs.VAR_INT, WorkSchedule::workStart,
		ByteBufCodecs.VAR_INT, WorkSchedule::workEnd,
		ByteBufCodecs.VAR_INT, WorkSchedule::bedtime,
		WorkSchedule::new
	);

	public static final StreamCodec<ByteBuf, FatigueMath> FATIGUE_CODEC = StreamCodec.composite(
		ByteBufCodecs.DOUBLE, FatigueMath::workRate,
		ByteBufCodecs.DOUBLE, FatigueMath::awakeRate,
		ByteBufCodecs.DOUBLE, FatigueMath::restRate,
		ByteBufCodecs.DOUBLE, FatigueMath::sleepRate,
		ByteBufCodecs.DOUBLE, FatigueMath::tiredAt,
		ByteBufCodecs.DOUBLE, FatigueMath::exhaustedAt,
		ByteBufCodecs.DOUBLE, FatigueMath::recoveredAt,
		FatigueMath::new
	);

	public static final StreamCodec<RegistryFriendlyByteBuf, LawsScreenPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, LawsScreenPayload::bell,
		ByteBufCodecs.VAR_INT, LawsScreenPayload::entityId,
		ComponentSerialization.TRUSTED_STREAM_CODEC, LawsScreenPayload::title,
		SCHEDULE_CODEC, LawsScreenPayload::schedule,
		SCHEDULE_CODEC, LawsScreenPayload::villageSchedule,
		ByteBufCodecs.VAR_INT, LawsScreenPayload::source,
		ByteBufCodecs.STRING_UTF8, LawsScreenPayload::owner,
		ByteBufCodecs.BOOL, LawsScreenPayload::canEdit,
		ByteBufCodecs.VAR_INT, LawsScreenPayload::fatigue,
		ByteBufCodecs.VAR_INT, LawsScreenPayload::fatigueLevel,
		FATIGUE_CODEC, LawsScreenPayload::fatigueMath,
		LawsScreenPayload::new
	);

	public boolean isBell() {
		return this.entityId < 0;
	}

	public Laws.Source lawSource() {
		Laws.Source[] sources = Laws.Source.values();
		return this.source >= 0 && this.source < sources.length ? sources[this.source] : Laws.Source.DEFAULT;
	}

	public FatigueMath.Level level() {
		FatigueMath.Level[] levels = FatigueMath.Level.values();
		return this.fatigueLevel >= 0 && this.fatigueLevel < levels.length ? levels[this.fatigueLevel] : FatigueMath.Level.RESTED;
	}

	@Override
	public CustomPacketPayload.Type<LawsScreenPayload> type() {
		return TYPE;
	}
}
