package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open the settings screen. Sent by /fairtrade config, so the screen can be reached without Mod
 * Menu. A client-side command could not share the /fairtrade name with the server's command without breaking it.
 */
public record OpenConfigPayload() implements CustomPacketPayload {
	public static final OpenConfigPayload INSTANCE = new OpenConfigPayload();
	public static final CustomPacketPayload.Type<OpenConfigPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("open_config"));
	public static final StreamCodec<ByteBuf, OpenConfigPayload> CODEC = StreamCodec.unit(INSTANCE);

	@Override
	public CustomPacketPayload.Type<OpenConfigPayload> type() {
		return TYPE;
	}
}
