package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.PriceMath;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.trader.TradeSession;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: state of the trader behind the trading screen that was just opened.
 * Only sent to clients that have the mod; vanilla clients never see it.
 *
 * @param containerId   id of the merchant menu this status belongs to
 * @param state         {@link TraderState} ordinal
 * @param tier          shop tier, 0 without a shop
 * @param pricePercent  price change in percent, e.g. 25 or -5
 * @param xpPercent     experience bonus in percent, e.g. 25
 * @param fatigue       {@link FatigueMath.Level} ordinal
 * @param mood          {@link LeisureMath.Mood} ordinal
 * @param calendar      what the village calendar adds to the price: {@link #MARKET} and/or {@link #NIGHT_SHIFT}, and
 *                      {@link #VILLAGE_HOUSE} when the shop's tier gives no discount, and from bit {@link #RIVALS_SHIFT} on
 *                      how many rival shops bring the price down, and from bit {@link #BOND_SHIFT} on the discount the
 *                      player's bond with the villager brings, in tenths of a percent (an older client reads the low
 *                      bits only)
 */
public record TraderStatusPayload(int containerId, int state, int tier, int pricePercent, int xpPercent, int fatigue, int mood, int calendar) implements CustomPacketPayload {
	/** Bits of {@link #calendar}. */
	public static final int MARKET = 1;
	public static final int NIGHT_SHIFT = 2;
	/** The shop's tier comes from the village house only: its experience, not its discount. */
	public static final int VILLAGE_HOUSE = 4;
	/** The rival shops' count sits in {@link #calendar} from this bit on. */
	public static final int RIVALS_SHIFT = 8;
	private static final int MAX_RIVALS = 255;
	/** The discount for the player's bond with the villager sits in {@link #calendar} from this bit on, in tenths of a percent. */
	public static final int BOND_SHIFT = 16;
	private static final int MAX_BOND = 1023;

	public static final CustomPacketPayload.Type<TraderStatusPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("trader_status"));

	public static final StreamCodec<RegistryFriendlyByteBuf, TraderStatusPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, TraderStatusPayload::containerId,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::state,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::tier,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::pricePercent,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::xpPercent,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::fatigue,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::mood,
		ByteBufCodecs.VAR_INT, TraderStatusPayload::calendar,
		TraderStatusPayload::new
	);

	public static TraderStatusPayload of(int containerId, TradeSession session, int calendar) {
		return of(containerId, session, calendar, 0);
	}

	public static TraderStatusPayload of(int containerId, TradeSession session, int calendar, int rivals) {
		return of(containerId, session, calendar, rivals, 0);
	}

	/**
	 * @param rivals  rival shops that bring the price down
	 * @param bond    the discount the player's bond with the villager brings, in tenths of a percent
	 */
	public static TraderStatusPayload of(int containerId, TradeSession session, int calendar, int rivals, int bond) {
		return new TraderStatusPayload(
			containerId,
			session.assessment().primary().ordinal(),
			session.assessment().shopTier(),
			PriceMath.percent(session.multiplier()),
			PriceMath.percent(session.xpMultiplier()),
			session.fatigue().ordinal(),
			session.mood().ordinal(),
			calendar | (session.assessment().villageHousePrice() ? VILLAGE_HOUSE : 0) | Math.clamp(rivals, 0, MAX_RIVALS) << RIVALS_SHIFT | Math.clamp(bond, 0, MAX_BOND) << BOND_SHIFT
		);
	}

	/** Rival shops that bring the price down, 0 if none. */
	public int rivals() {
		return this.calendar >>> RIVALS_SHIFT & MAX_RIVALS;
	}

	/** The discount the player's bond with the villager brings, in tenths of a percent; 0 if none. */
	public int bond() {
		return this.calendar >>> BOND_SHIFT & MAX_BOND;
	}

	public FatigueMath.Level fatigueLevel() {
		FatigueMath.Level[] levels = FatigueMath.Level.values();
		return this.fatigue >= 0 && this.fatigue < levels.length ? levels[this.fatigue] : FatigueMath.Level.RESTED;
	}

	public LeisureMath.Mood moodLevel() {
		LeisureMath.Mood[] moods = LeisureMath.Mood.values();
		return this.mood >= 0 && this.mood < moods.length ? moods[this.mood] : LeisureMath.Mood.FINE;
	}

	public TraderState traderState() {
		TraderState[] states = TraderState.values();
		return this.state >= 0 && this.state < states.length ? states[this.state] : TraderState.AT_SHOP;
	}

	@Override
	public CustomPacketPayload.Type<TraderStatusPayload> type() {
		return TYPE;
	}
}
