package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: the player opened a blueprint in the ledger book and wants its blocks. */
public record BlueprintRequestPayload(Identifier id) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BlueprintRequestPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("blueprint_request"));

	public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintRequestPayload> CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, BlueprintRequestPayload::id,
		BlueprintRequestPayload::new
	);

	@Override
	public CustomPacketPayload.Type<BlueprintRequestPayload> type() {
		return TYPE;
	}
}
