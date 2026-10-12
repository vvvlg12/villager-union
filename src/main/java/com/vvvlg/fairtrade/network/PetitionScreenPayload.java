package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open a petition sheet.
 *
 * @param id         the petition, to answer it
 * @param village    who it is from: the village at a bell
 * @param addressee  who it is to: "To Steve"
 * @param demands    one line for each demand, ticked off once put right
 * @param term       the deadline, or how things stand: signed, refused, no longer valid
 * @param state      {@link State} ordinal
 * @param signature  see {@link PetitionAnswerPayload}; empty if not signed
 */
public record PetitionScreenPayload(UUID id, Component village, Component addressee, List<Component> demands, Component term, int state,
	List<Integer> signature) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PetitionScreenPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("petition_screen"));

	public static final StreamCodec<RegistryFriendlyByteBuf, PetitionScreenPayload> CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, PetitionScreenPayload::id,
		ComponentSerialization.TRUSTED_STREAM_CODEC, PetitionScreenPayload::village,
		ComponentSerialization.TRUSTED_STREAM_CODEC, PetitionScreenPayload::addressee,
		ComponentSerialization.TRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(16)), PetitionScreenPayload::demands,
		ComponentSerialization.TRUSTED_STREAM_CODEC, PetitionScreenPayload::term,
		ByteBufCodecs.VAR_INT, PetitionScreenPayload::state,
		PetitionAnswerPayload.SIGNATURE_CODEC, PetitionScreenPayload::signature,
		PetitionScreenPayload::new
	);

	/** What the player can do with the sheet. */
	public enum State {
		/** Theirs, not answered yet: sign or refuse. */
		OPEN,
		/** Signed: the signature shows. */
		SIGNED,
		/** Refused. */
		REFUSED,
		/** Not answered, and too late now: the rally came, or is off. */
		CLOSED,
		/** Somebody else's: to read only. */
		FOREIGN
	}

	public State sheetState() {
		State[] states = State.values();
		return this.state >= 0 && this.state < states.length ? states[this.state] : State.CLOSED;
	}

	@Override
	public CustomPacketPayload.Type<PetitionScreenPayload> type() {
		return TYPE;
	}
}
