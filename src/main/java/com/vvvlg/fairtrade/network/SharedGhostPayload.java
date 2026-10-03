package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.BlueprintShape;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Rotation;

/**
 * Server to client: another player's blueprint ghost this player may see, or that it is gone ({@code shown} false).
 * The blocks come with the first message about a blueprint, then only where it stands and the layers it shows.
 *
 * @param name      the blueprint's name (a translation key or plain text)
 * @param dimension the level it stands in; shown only there
 */
public record SharedGhostPayload(UUID owner, String ownerName, boolean shown, Identifier id, String name, Optional<BlueprintShape> shape,
	Identifier dimension, BlockPos origin, Rotation rotation, int layers, int layer) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SharedGhostPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("shared_ghost"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SharedGhostPayload> CODEC = StreamCodec.composite(
		UUIDUtil.STREAM_CODEC, SharedGhostPayload::owner,
		ByteBufCodecs.STRING_UTF8, SharedGhostPayload::ownerName,
		ByteBufCodecs.BOOL, SharedGhostPayload::shown,
		Identifier.STREAM_CODEC, SharedGhostPayload::id,
		ByteBufCodecs.STRING_UTF8, SharedGhostPayload::name,
		ByteBufCodecs.optional(BlueprintShape.STREAM_CODEC), SharedGhostPayload::shape,
		Identifier.STREAM_CODEC, SharedGhostPayload::dimension,
		BlockPos.STREAM_CODEC, SharedGhostPayload::origin,
		Rotation.STREAM_CODEC, SharedGhostPayload::rotation,
		ByteBufCodecs.VAR_INT, SharedGhostPayload::layers,
		ByteBufCodecs.VAR_INT, SharedGhostPayload::layer,
		SharedGhostPayload::new
	);

	/** That the owner's ghost is gone for this player. */
	public static SharedGhostPayload gone(UUID owner) {
		return new SharedGhostPayload(owner, "", false, FairTrade.id("none"), "", Optional.empty(), FairTrade.id("none"), BlockPos.ZERO,
			Rotation.NONE, 0, 0);
	}

	@Override
	public CustomPacketPayload.Type<SharedGhostPayload> type() {
		return TYPE;
	}
}
