package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: a button of the bell screen that is about the village's elder.
 *
 * @param bell    the bell
 * @param action  {@link Action} ordinal
 */
public record ElderAskPayload(BlockPos bell, int action) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<ElderAskPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("elder_ask"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ElderAskPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, ElderAskPayload::bell,
		ByteBufCodecs.VAR_INT, ElderAskPayload::action,
		ElderAskPayload::new
	);

	public enum Action {
		/** Show the elder's slate. */
		SLATE,
		/** Call the elder to a free bell, to hand it over. */
		CALL
	}

	public ElderAskPayload(BlockPos bell, Action action) {
		this(bell, action.ordinal());
	}

	/** What was asked; an unknown number asks for the slate, which changes nothing. */
	public Action elderAction() {
		Action[] actions = Action.values();
		return this.action >= 0 && this.action < actions.length ? actions[this.action] : Action.SLATE;
	}

	@Override
	public CustomPacketPayload.Type<ElderAskPayload> type() {
		return TYPE;
	}
}
