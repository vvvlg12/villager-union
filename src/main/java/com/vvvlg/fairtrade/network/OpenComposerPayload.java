package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the composer, where a blank sheet of music in the player's hand gets a song written on it. Sent
 * when the player right-clicks in the air with a blank sheet; what comes back is a {@link SaveSongPayload}.
 *
 * @param steps the most steps a song may have
 */
public record OpenComposerPayload(int steps) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<OpenComposerPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("open_composer"));
	public static final StreamCodec<ByteBuf, OpenComposerPayload> CODEC = net.minecraft.network.codec.ByteBufCodecs.VAR_INT.map(OpenComposerPayload::new, OpenComposerPayload::steps);

	@Override
	public CustomPacketPayload.Type<OpenComposerPayload> type() {
		return TYPE;
	}
}
