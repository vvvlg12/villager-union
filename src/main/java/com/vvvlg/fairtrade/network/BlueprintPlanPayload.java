package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server to client: the blocks of a blueprint the player opened in the ledger book. */
public record BlueprintPlanPayload(Identifier id, BlueprintShape shape) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BlueprintPlanPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("blueprint_plan"));

	public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintPlanPayload> CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, BlueprintPlanPayload::id,
		BlueprintShape.STREAM_CODEC, BlueprintPlanPayload::shape,
		BlueprintPlanPayload::new
	);

	@Override
	public CustomPacketPayload.Type<BlueprintPlanPayload> type() {
		return TYPE;
	}
}
