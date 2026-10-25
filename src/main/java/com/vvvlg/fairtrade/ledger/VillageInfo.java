package com.vvvlg.fairtrade.ledger;

import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.market.MarketListing;
import com.vvvlg.fairtrade.market.MarketView;
import com.vvvlg.fairtrade.network.LawsScreenPayload;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * The village around the player as the ledger book shows it, taken when the book opens.
 *
 * @param bell       the nearest bell, if there is one in reach
 * @param owner      the bell's owner, "" if nobody owns it
 * @param council    names of the council members
 * @param laws       the working day set at the bell, if any
 * @param market     the bell's warehouse, if the market is on
 * @param union      what the union at the bell is up to: its rally, what it holds against whom
 * @param villagers  the traders around the player, nearest first
 * @param calendar   today in the village calendar: the date, and at a bell that keeps it the kind of day and the news
 */
public record VillageInfo(Optional<BlockPos> bell, String owner, List<String> council, Optional<WorkSchedule> laws, Optional<MarketView> market,
	List<Component> union, List<Villager> villagers, List<Component> calendar) {
	public static final StreamCodec<RegistryFriendlyByteBuf, VillageInfo> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.optional(BlockPos.STREAM_CODEC), VillageInfo::bell,
		ByteBufCodecs.STRING_UTF8, VillageInfo::owner,
		ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), VillageInfo::council,
		ByteBufCodecs.optional(LawsScreenPayload.SCHEDULE_CODEC), VillageInfo::laws,
		ByteBufCodecs.optional(MarketView.STREAM_CODEC), VillageInfo::market,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), VillageInfo::union,
		Villager.STREAM_CODEC.apply(ByteBufCodecs.list()), VillageInfo::villagers,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), VillageInfo::calendar,
		VillageInfo::new
	);

	public static final VillageInfo EMPTY = new VillageInfo(Optional.empty(), "", List.of(), Optional.empty(), Optional.empty(), List.of(), List.of(), List.of());

	/**
	 * One trader.
	 *
	 * @param listing  what the market board knows: profession, level, shop, state, fatigue, offers
	 * @param mood     {@code LeisureMath.Mood} ordinal
	 * @param bored    days without going out
	 * @param report   the same report as /fairtrade inspect
	 */
	public record Villager(MarketListing listing, int mood, int bored, List<Component> report) {
		public static final StreamCodec<RegistryFriendlyByteBuf, Villager> STREAM_CODEC = StreamCodec.composite(
			MarketListing.STREAM_CODEC, Villager::listing,
			ByteBufCodecs.VAR_INT, Villager::mood,
			ByteBufCodecs.VAR_INT, Villager::bored,
			ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Villager::report,
			Villager::new
		);
	}
}
