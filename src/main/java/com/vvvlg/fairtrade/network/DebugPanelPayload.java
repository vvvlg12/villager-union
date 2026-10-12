package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Server to client: open (or bring up to date) the operator's debug panel, /fairtrade debug.
 *
 * @param open    opens the panel; else it only brings an open one up to date (an answer may come once it is closed)
 * @param status  the time, the nearest bell and what its union is up to
 * @param log     what the last command run from the panel said
 */
public record DebugPanelPayload(boolean open, List<Component> status, List<Component> log) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<DebugPanelPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("debug_panel"));

	public static final StreamCodec<RegistryFriendlyByteBuf, DebugPanelPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, DebugPanelPayload::open,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), DebugPanelPayload::status,
		ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), DebugPanelPayload::log,
		DebugPanelPayload::new
	);

	@Override
	public CustomPacketPayload.Type<DebugPanelPayload> type() {
		return TYPE;
	}
}
