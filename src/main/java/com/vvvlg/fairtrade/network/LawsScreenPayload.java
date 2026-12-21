package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;

import io.netty.buffer.ByteBuf;

import java.util.List;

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
 * @param bell             the bell, or the village's bell for a villager; {@link BlockPos#ZERO} without one
 * @param entityId         the villager's entity id, or -1 for the bell's own screen
 * @param title            bell or villager name
 * @param schedule         the working day in force
 * @param villageSchedule  the working day the village laws would give (vanilla's without laws)
 * @param source           {@link Laws.Source} ordinal
 * @param rights           who owns the bell and what the viewer may do
 * @param fatigue          the villager's fatigue, or {@link Fatigue#NONE} for a bell
 * @param fatigueMath      the server's fatigue rates, to show what a schedule will do while it is being edited

 * @param calendar         the village keeps the calendar (days off, market days); a bell without laws would get it
 * @param quiet            the village forbids singing fish at night
 */
public record LawsScreenPayload(
	BlockPos bell,
	int entityId,
	Component title,
	WorkSchedule schedule,
	WorkSchedule villageSchedule,
	int source,
	Rights rights,
	Fatigue fatigue,
	FatigueMath fatigueMath,
	boolean calendar,
	boolean quiet
) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<LawsScreenPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("laws_screen"));

	/** A day as one letter an hour; a broken one arrives as a day without work, which the server refuses. */
	public static final StreamCodec<ByteBuf, WorkSchedule> SCHEDULE_CODEC = ByteBufCodecs.stringUtf8(WorkSchedule.HOURS_PER_DAY)
		.map(WorkSchedule::decode, WorkSchedule::encode);

	public static final StreamCodec<ByteBuf, FatigueMath> FATIGUE_MATH_CODEC = StreamCodec.composite(
		ByteBufCodecs.DOUBLE, FatigueMath::workRate,
		ByteBufCodecs.DOUBLE, FatigueMath::awakeRate,
		ByteBufCodecs.DOUBLE, FatigueMath::restRate,
		ByteBufCodecs.DOUBLE, FatigueMath::sleepRate,
		ByteBufCodecs.DOUBLE, FatigueMath::tiredAt,
		ByteBufCodecs.DOUBLE, FatigueMath::exhaustedAt,
		ByteBufCodecs.DOUBLE, FatigueMath::recoveredAt,
		FatigueMath::new
	);

	/**
	 * @param owner      name of the bell's owner, empty if nobody claimed it
	 * @param council    names of the council members
	 * @param canEdit    the viewer may change the schedule
	 * @param canManage  the viewer may change the council, hand the bell over or give it up (owner, operator)
	 * @param solo       a single player world nobody else can join: no council, no ownership talk
	 */
	/**
	 * @param locked  why the player may not take this free bell (the village does not know them well enough); empty for none
	 * @param slate   the village's elder is about: the screen offers its slate
	 * @param call    the free bell is the player's to take once the elder is by it: the screen offers to call it
	 */
	public record Rights(String owner, List<String> council, boolean canEdit, boolean canManage, boolean solo, String locked, boolean slate, boolean call) {
		public static final StreamCodec<ByteBuf, Rights> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, Rights::owner,
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), Rights::council,
			ByteBufCodecs.BOOL, Rights::canEdit,
			ByteBufCodecs.BOOL, Rights::canManage,
			ByteBufCodecs.BOOL, Rights::solo,
			ByteBufCodecs.STRING_UTF8, Rights::locked,
			ByteBufCodecs.BOOL, Rights::slate,
			ByteBufCodecs.BOOL, Rights::call,
			Rights::new
		);
	}

	/**
	 * @param value      0-100, or -1 for a bell
	 * @param level      {@link FatigueMath.Level} ordinal
	 * @param sickHours  in-game hours of sick leave left, 0 when not on sick leave
	 * @param cleric     a cleric looks after it, so sick leave passes faster
	 */
	public record Fatigue(int value, int level, int sickHours, boolean cleric) {
		public static final Fatigue NONE = new Fatigue(-1, 0, 0, false);

		public static final StreamCodec<ByteBuf, Fatigue> CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, Fatigue::value,
			ByteBufCodecs.VAR_INT, Fatigue::level,
			ByteBufCodecs.VAR_INT, Fatigue::sickHours,
			ByteBufCodecs.BOOL, Fatigue::cleric,
			Fatigue::new
		);

		public FatigueMath.Level fatigueLevel() {
			FatigueMath.Level[] levels = FatigueMath.Level.values();
			return this.level >= 0 && this.level < levels.length ? levels[this.level] : FatigueMath.Level.RESTED;
		}
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, LawsScreenPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, LawsScreenPayload::bell,
		ByteBufCodecs.VAR_INT, LawsScreenPayload::entityId,
		ComponentSerialization.TRUSTED_STREAM_CODEC, LawsScreenPayload::title,
		SCHEDULE_CODEC, LawsScreenPayload::schedule,
		SCHEDULE_CODEC, LawsScreenPayload::villageSchedule,
		ByteBufCodecs.VAR_INT, LawsScreenPayload::source,
		Rights.CODEC, LawsScreenPayload::rights,
		Fatigue.CODEC, LawsScreenPayload::fatigue,
		FATIGUE_MATH_CODEC, LawsScreenPayload::fatigueMath,
		ByteBufCodecs.BOOL, LawsScreenPayload::calendar,
		ByteBufCodecs.BOOL, LawsScreenPayload::quiet,
		LawsScreenPayload::new
	);

	public boolean isBell() {
		return this.entityId < 0;
	}

	public Laws.Source lawSource() {
		Laws.Source[] sources = Laws.Source.values();
		return this.source >= 0 && this.source < sources.length ? sources[this.source] : Laws.Source.DEFAULT;
	}

	@Override
	public CustomPacketPayload.Type<LawsScreenPayload> type() {
		return TYPE;
	}
}
