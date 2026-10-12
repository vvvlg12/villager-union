package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.core.PriceFloor;
import com.vvvlg.fairtrade.order.OrderForm;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import org.jspecify.annotations.Nullable;

/**
 * A special order's form, to show: server to client for a ticket (to read, or to sign for the order at its master);
 * the client builds one itself from the master's quote to sign the order ({@link #draft}).
 *
 * @param villager   the master's entity id; -1 if it isn't about
 * @param id         the order's number; 0 for one not placed yet
 * @param master     who makes it: the profession, and the name if it has one
 * @param goods      what it makes
 * @param numbers    the {@link OrderForm.Stage} and {@link OrderForm.Mode} ordinals, the deposit, the remainder, the days of
 *                   work, the days left; then, while drawing it up, the price's {@link PriceFloor.Breakdown}
 * @param signature  the customer's signature, see {@link Signature}; empty if not signed
 * @param received   the Received signature; empty if not signed for
 */
public record OrderFormPayload(int villager, int id, Component master, Component goods, List<Integer> numbers, List<Integer> signature,
	List<Integer> received) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OrderFormPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("order_form"));
	private static final int HEAD = 6;

	public static final StreamCodec<RegistryFriendlyByteBuf, OrderFormPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, OrderFormPayload::villager,
		ByteBufCodecs.VAR_INT, OrderFormPayload::id,
		ComponentSerialization.TRUSTED_STREAM_CODEC, OrderFormPayload::master,
		ComponentSerialization.TRUSTED_STREAM_CODEC, OrderFormPayload::goods,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(HEAD + PriceFloor.Breakdown.SIZE)), OrderFormPayload::numbers,
		Signature.CODEC, OrderFormPayload::signature,
		Signature.CODEC, OrderFormPayload::received,
		OrderFormPayload::new
	);

	public static OrderFormPayload of(int villager, int id, Component master, Component goods, OrderForm.Stage stage, OrderForm.Mode mode, int deposit,
		int remainder, int days, int daysLeft, List<Integer> signature, List<Integer> received) {
		return new OrderFormPayload(villager, id, master, goods, List.of(stage.ordinal(), mode.ordinal(), deposit, remainder, days, daysLeft),
			signature, received);
	}

	/** The form of the order the master quoted, to sign. */
	public static OrderFormPayload draft(OrderQuotePayload quote) {
		List<Integer> numbers = new ArrayList<>(List.of(OrderForm.Stage.DRAFT.ordinal(), OrderForm.Mode.SIGN_ORDER.ordinal(), quote.deposit(),
			quote.remainder(), quote.days(), quote.days()));
		numbers.addAll(PriceFloor.pack(List.of(quote.breakdown())));
		return new OrderFormPayload(quote.villager(), 0, quote.master(), quote.goods(), numbers, List.of(), List.of());
	}

	private int number(int index) {
		return index < this.numbers.size() ? this.numbers.get(index) : 0;
	}

	public OrderForm.Stage stage() {
		OrderForm.Stage[] stages = OrderForm.Stage.values();
		int stage = this.number(0);
		return stage >= 0 && stage < stages.length ? stages[stage] : OrderForm.Stage.GONE;
	}

	public OrderForm.Mode mode() {
		OrderForm.Mode[] modes = OrderForm.Mode.values();
		int mode = this.number(1);
		return mode >= 0 && mode < modes.length ? modes[mode] : OrderForm.Mode.READ;
	}

	public int deposit() {
		return this.number(2);
	}

	public int remainder() {
		return this.number(3);
	}

	public int days() {
		return this.number(4);
	}

	public int daysLeft() {
		return this.number(5);
	}

	/** How the price comes about; null on a ticket's form (it keeps only what was agreed). */
	public PriceFloor.@Nullable Breakdown breakdown() {
		if (this.numbers.size() <= HEAD) {
			return null;
		}

		List<PriceFloor.Breakdown> breakdowns = PriceFloor.unpack(this.numbers.subList(HEAD, this.numbers.size()));
		return breakdowns.isEmpty() ? null : breakdowns.getFirst();
	}

	@Override
	public CustomPacketPayload.Type<OrderFormPayload> type() {
		return TYPE;
	}
}
