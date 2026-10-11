package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

/** Client to server: every block of the blueprint's ghost is in place. The server looks for itself before it believes it. */
public record GhostDonePayload(Identifier id, BlockPos origin, Rotation rotation) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<GhostDonePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("ghost_done"));

	public static final StreamCodec<RegistryFriendlyByteBuf, GhostDonePayload> CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, GhostDonePayload::id,
		BlockPos.STREAM_CODEC, GhostDonePayload::origin,
		Rotation.STREAM_CODEC, GhostDonePayload::rotation,
		GhostDonePayload::new
	);

	@Override
	public CustomPacketPayload.Type<GhostDonePayload> type() {
		return TYPE;
	}
}
