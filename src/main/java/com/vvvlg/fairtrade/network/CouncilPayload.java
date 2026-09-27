package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the owner of a bell changes who rules the village.
 *
 * @param bell    the bell
 * @param action  {@link Action} ordinal
 * @param name    the player the action is about; unused for {@link Action#RELEASE}
 */
public record CouncilPayload(BlockPos bell, int action, String name) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<CouncilPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("council"));

	public static final StreamCodec<RegistryFriendlyByteBuf, CouncilPayload> CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, CouncilPayload::bell,
		ByteBufCodecs.VAR_INT, CouncilPayload::action,
		ByteBufCodecs.stringUtf8(16), CouncilPayload::name,
		CouncilPayload::new
	);

	public enum Action {
		/** Add an online player to the council. */
		ADD,
		/** Remove a council member. */
		REMOVE,
		/** Hand the bell to another online player; the old owner stays on the council. */
		TRANSFER,
		/** Give the bell up: nobody owns it, the laws stay. */
		RELEASE
	}

	public CouncilPayload(BlockPos bell, Action action, String name) {
		this(bell, action.ordinal(), name);
	}

	public Action councilAction() {
		Action[] actions = Action.values();
		return this.action >= 0 && this.action < actions.length ? actions[this.action] : Action.ADD;
	}

	@Override
	public CustomPacketPayload.Type<CouncilPayload> type() {
		return TYPE;
	}
}
