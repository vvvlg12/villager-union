package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

/**
 * Client to server: a player in creative mode builds the blueprint where its ghost stands.
 *
 * @param animated block by block, as the player chose (client.animated_build), or all at once
 */
public record BuildBlueprintPayload(Identifier id, BlockPos origin, Rotation rotation, boolean animated) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<BuildBlueprintPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("build_blueprint"));

	public static final StreamCodec<RegistryFriendlyByteBuf, BuildBlueprintPayload> CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, BuildBlueprintPayload::id,
		BlockPos.STREAM_CODEC, BuildBlueprintPayload::origin,
		Rotation.STREAM_CODEC, BuildBlueprintPayload::rotation,
		ByteBufCodecs.BOOL, BuildBlueprintPayload::animated,
		BuildBlueprintPayload::new
	);

	@Override
	public CustomPacketPayload.Type<BuildBlueprintPayload> type() {
		return TYPE;
	}
}
