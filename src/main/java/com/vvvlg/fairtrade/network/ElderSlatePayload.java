package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.market.MarketView;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/**
 * Server to client: open the elder's slate, a chalk board. "The village": what it lacks today and what is in demand,
 * who keeps its laws. "You": the player's step there and what moves it. The figures come as they are; the board shows
 * words in survival and numbers in creative.
 *
 * @param where   which village: its bell
 * @param elder   the elder's name, or its profession
 * @param exact   creative: the numbers are shown
 * @param keeper  who keeps the village's laws; empty if nobody does, or in single player
 * @param needs   the goods the village's market lacks today; while it takes parcels of them ({@code gifts} above zero),
 *                each as many as a parcel holds
 * @param demand  the goods dearer for being bought a lot
 * @param you      the player's standing
 * @param penance  for an outcast, the goods still asked of them to be taken back (the count is what is missing)
 * @param scarDays game days left before a player taken back is fully forgiven; 0 for none
 * @param gifts    the parcels the elder still takes from the player today
 *                 ({@link com.vvvlg.fairtrade.trust.ElderGifts#left}; below zero, none are taken or the deeds are full)
 */
public record ElderSlatePayload(Component where, Component elder, boolean exact, Component keeper, List<ItemStack> needs, List<MarketView.Hot> demand,
	You you, List<ItemStack> penance, int scarDays, int gifts) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ElderSlatePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("elder_slate"));
	public static final int MAX_GOODS = 16;

	public static final StreamCodec<RegistryFriendlyByteBuf, ElderSlatePayload> CODEC = StreamCodec.composite(
		ComponentSerialization.TRUSTED_STREAM_CODEC, ElderSlatePayload::where,
		ComponentSerialization.TRUSTED_STREAM_CODEC, ElderSlatePayload::elder,
		ByteBufCodecs.BOOL, ElderSlatePayload::exact,
		ComponentSerialization.TRUSTED_STREAM_CODEC, ElderSlatePayload::keeper,
		ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(MAX_GOODS)), ElderSlatePayload::needs,
		MarketView.Hot.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_GOODS)), ElderSlatePayload::demand,
		You.CODEC, ElderSlatePayload::you,
		ItemStack.OPTIONAL_STREAM_CODEC.apply(ByteBufCodecs.list(MAX_GOODS)), ElderSlatePayload::penance,
		ByteBufCodecs.VAR_INT, ElderSlatePayload::scarDays,
		ByteBufCodecs.VAR_INT, ElderSlatePayload::gifts,
		ElderSlatePayload::new
	);

	public ElderSlatePayload {
		needs = List.copyOf(needs.size() > MAX_GOODS ? needs.subList(0, MAX_GOODS) : needs);
		demand = List.copyOf(demand.size() > MAX_GOODS ? demand.subList(0, MAX_GOODS) : demand);
		penance = List.copyOf(penance.size() > MAX_GOODS ? penance.subList(0, MAX_GOODS) : penance);
	}

	/**
	 * The player's standing with the village.
	 *
	 * @param step       the step ({@link com.vvvlg.fairtrade.core.TrustMath.Step#key})
	 * @param progress   how far to the next step, in percent
	 * @param trust      trust itself (creative only; else 0)
	 * @param nextAt     the trust the next step starts from (creative only; else 0)
	 * @param friends    the villagers that are the player's friends
	 * @param of         how many friends the village asks for (trust.friends_min to trust.friends_max)
	 * @param deeds      the player's deeds for the village, rounded
	 * @param deedsCap   the most deeds count for
	 * @param grievance  what the village's union holds against the player
	 * @param threshold  the points from which the union plans a rally
	 * @param remembered the village still counts that the player kept its bell before it kept standings
	 */
	public record You(String step, int progress, int trust, int nextAt, int friends, int of, int deeds, int deedsCap, int grievance, int threshold,
		boolean remembered) {
		public static final StreamCodec<RegistryFriendlyByteBuf, You> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, You::step,
			ByteBufCodecs.VAR_INT, You::progress,
			ByteBufCodecs.VAR_INT, You::trust,
			ByteBufCodecs.VAR_INT, You::nextAt,
			ByteBufCodecs.VAR_INT, You::friends,
			ByteBufCodecs.VAR_INT, You::of,
			ByteBufCodecs.VAR_INT, You::deeds,
			ByteBufCodecs.VAR_INT, You::deedsCap,
			ByteBufCodecs.VAR_INT, You::grievance,
			ByteBufCodecs.VAR_INT, You::threshold,
			ByteBufCodecs.BOOL, You::remembered,
			You::new
		);
	}

	@Override
	public CustomPacketPayload.Type<ElderSlatePayload> type() {
		return TYPE;
	}
}
