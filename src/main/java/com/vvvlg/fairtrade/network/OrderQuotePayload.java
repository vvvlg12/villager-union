package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.PriceFloor;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: the master behind the open trade takes special orders. The trading screen shows the Special order
 * button; it opens the order's form with these terms ({@link OrderFormPayload#draft}).
 *
 * @param containerId  the merchant menu it belongs to
 * @param villager     the master's entity id
 * @param available    it can take one now; else the button is greyed out, with the reason as its tooltip
 * @param reason       why it can't (no store, a key station missing); empty if it can
 * @param numbers      deposit, remainder, days of work, then the price's {@link PriceFloor.Breakdown} ({@link PriceFloor#pack})
 * @param master       who makes it: the profession, and the name if it has one
 * @param goods        what it makes
 */
public record OrderQuotePayload(int containerId, int villager, boolean available, Component reason, List<Integer> numbers, Component master,
	Component goods) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OrderQuotePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("order_quote"));
	private static final int HEAD = 3;

	public static final StreamCodec<RegistryFriendlyByteBuf, OrderQuotePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, OrderQuotePayload::containerId,
		ByteBufCodecs.VAR_INT, OrderQuotePayload::villager,
		ByteBufCodecs.BOOL, OrderQuotePayload::available,
		ComponentSerialization.TRUSTED_STREAM_CODEC, OrderQuotePayload::reason,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(HEAD + PriceFloor.Breakdown.SIZE)), OrderQuotePayload::numbers,
		ComponentSerialization.TRUSTED_STREAM_CODEC, OrderQuotePayload::master,
		ComponentSerialization.TRUSTED_STREAM_CODEC, OrderQuotePayload::goods,
		OrderQuotePayload::new
	);

	public static OrderQuotePayload of(int containerId, int villager, Component reason, int deposit, int remainder, int days, PriceFloor.Breakdown breakdown,
		Component master, Component goods) {
		List<Integer> numbers = new ArrayList<>(List.of(deposit, remainder, days));
		numbers.addAll(PriceFloor.pack(List.of(breakdown)));
		return new OrderQuotePayload(containerId, villager, reason.getString().isEmpty(), reason, numbers, master, goods);
	}

	private int number(int index) {
		return index < this.numbers.size() ? this.numbers.get(index) : 0;
	}

	public int deposit() {
		return this.number(0);
	}

	public int remainder() {
		return this.number(1);
	}

	public int days() {
		return this.number(2);
	}

	public PriceFloor.Breakdown breakdown() {
		List<PriceFloor.Breakdown> breakdowns = PriceFloor.unpack(this.numbers.subList(Math.min(HEAD, this.numbers.size()), this.numbers.size()));
		return breakdowns.isEmpty() ? new PriceFloor.Breakdown(this.deposit() + this.remainder(), 0, 0, 0, 0, 0, 0) : breakdowns.getFirst();
	}

	@Override
	public CustomPacketPayload.Type<OrderQuotePayload> type() {
		return TYPE;
	}
}
