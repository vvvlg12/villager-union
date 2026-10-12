package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.PriceFloor;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: how the price of each offer of the open trade comes about, for the tooltip on the offer. Sent
 * when the trade opens and whenever the prices are worked out again during it.
 *
 * @param containerId  the merchant menu it belongs to
 * @param numbers      {@link PriceFloor#pack}: {@link PriceFloor.Breakdown#SIZE} numbers per offer, in the offers' order
 */
public record PriceBreakdownPayload(int containerId, List<Integer> numbers) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PriceBreakdownPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("price_breakdown"));
	/** Far more offers than a villager has. */
	private static final int MAX_NUMBERS = 64 * PriceFloor.Breakdown.SIZE;

	public static final StreamCodec<RegistryFriendlyByteBuf, PriceBreakdownPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, PriceBreakdownPayload::containerId,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(MAX_NUMBERS)), PriceBreakdownPayload::numbers,
		PriceBreakdownPayload::new
	);

	public static PriceBreakdownPayload of(int containerId, List<PriceFloor.Breakdown> breakdowns) {
		List<Integer> numbers = PriceFloor.pack(breakdowns);
		return new PriceBreakdownPayload(containerId, numbers.size() > MAX_NUMBERS ? numbers.subList(0, MAX_NUMBERS) : numbers);
	}

	public List<PriceFloor.Breakdown> breakdowns() {
		return PriceFloor.unpack(this.numbers);
	}

	@Override
	public CustomPacketPayload.Type<PriceBreakdownPayload> type() {
		return TYPE;
	}
}
