package com.vvvlg.fairtrade.market;

import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.TraderState;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffers;

/**
 * One trader on the market board.
 *
 * @param entityId       the villager's entity id, sent back when the player picks it
 * @param profession     profession name, e.g. "Librarian"
 * @param customName     the villager's own name, if it has one
 * @param villagerLevel  1 (novice) to 5 (master)
 * @param tier           shop tier, 0 without a valid shop
 * @param state          {@link TraderState} ordinal: what trading with it right now would be like
 * @param pos            where the villager stands
 * @param icon           the profession's workstation
 * @param offers         the villager's offers at base price (no reputation, no Fair Trade modifier)
 * @param fatigue        {@link FatigueMath.Level} ordinal
 * @param striking       its village is rallying (see Union): it trades with nobody
 */
public record MarketListing(
	int entityId,
	Component profession,
	Optional<Component> customName,
	int villagerLevel,
	int tier,
	int state,
	BlockPos pos,
	ItemStack icon,
	MerchantOffers offers,
	int fatigue,
	boolean striking
) {
	public static final StreamCodec<RegistryFriendlyByteBuf, MarketListing> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, MarketListing::entityId,
		ComponentSerialization.STREAM_CODEC, MarketListing::profession,
		ComponentSerialization.OPTIONAL_STREAM_CODEC, MarketListing::customName,
		ByteBufCodecs.VAR_INT, MarketListing::villagerLevel,
		ByteBufCodecs.VAR_INT, MarketListing::tier,
		ByteBufCodecs.VAR_INT, MarketListing::state,
		BlockPos.STREAM_CODEC, MarketListing::pos,
		ItemStack.OPTIONAL_STREAM_CODEC, MarketListing::icon,
		MerchantOffers.STREAM_CODEC, MarketListing::offers,
		ByteBufCodecs.VAR_INT, MarketListing::fatigue,
		ByteBufCodecs.BOOL, MarketListing::striking,
		MarketListing::new
	);

	public TraderState traderState() {
		TraderState[] states = TraderState.values();
		return this.state >= 0 && this.state < states.length ? states[this.state] : TraderState.NO_SHOP;
	}

	public FatigueMath.Level fatigueLevel() {
		FatigueMath.Level[] levels = FatigueMath.Level.values();
		return this.fatigue >= 0 && this.fatigue < levels.length ? levels[this.fatigue] : FatigueMath.Level.RESTED;
	}

	/** Open for business: the villager is at its shop in working hours. */
	public boolean open() {
		return this.traderState() == TraderState.AT_SHOP && !this.striking;
	}
}
