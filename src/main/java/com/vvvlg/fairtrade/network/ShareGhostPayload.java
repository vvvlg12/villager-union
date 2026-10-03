package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;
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
 * Client to server: who sees the player's blueprint ghost besides the player, and where it stands. Sent when the ghost
 * is put down, moved, turned or shows other layers, and with {@link #ONLY_ME} when it goes or is no longer shared.
 *
 * @param audience {@link #ONLY_ME}, {@link #EVERYONE} or {@link #CHOSEN} (the players in {@code chosen})
 * @param layers   which layers it shows (the ghost's Layers by number) and {@code layer} the one they go by
 */
public record ShareGhostPayload(Identifier id, BlockPos origin, Rotation rotation, int layers, int layer, int audience, List<UUID> chosen)
	implements CustomPacketPayload {
	public static final int ONLY_ME = 0;
	public static final int EVERYONE = 1;
	public static final int CHOSEN = 2;
	/** More than any server has online at once and wants to pick by hand. */
	private static final int MAX_CHOSEN = 64;

	public static final CustomPacketPayload.Type<ShareGhostPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("share_ghost"));

	public static final StreamCodec<RegistryFriendlyByteBuf, ShareGhostPayload> CODEC = StreamCodec.composite(
		Identifier.STREAM_CODEC, ShareGhostPayload::id,
		BlockPos.STREAM_CODEC, ShareGhostPayload::origin,
		Rotation.STREAM_CODEC, ShareGhostPayload::rotation,
		ByteBufCodecs.VAR_INT, ShareGhostPayload::layers,
		ByteBufCodecs.VAR_INT, ShareGhostPayload::layer,
		ByteBufCodecs.VAR_INT, ShareGhostPayload::audience,
		UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs.list(MAX_CHOSEN)), ShareGhostPayload::chosen,
		ShareGhostPayload::new
	);

	public ShareGhostPayload {
		chosen = List.copyOf(chosen);
	}

	@Override
	public CustomPacketPayload.Type<ShareGhostPayload> type() {
		return TYPE;
	}
}
