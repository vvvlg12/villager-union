package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client: the area this player picked with a stick to save as a blueprint, to draw a frame round, or that
 * there is none any more ({@code shown} false).
 *
 * @param dimension the level it is in; drawn only there
 * @param color     the frame's colour, ARGB: the server knows whether the area fits a blueprint
 */
public record SelectionFramePayload(boolean shown, Identifier dimension, BlockPos from, BlockPos to, int color) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SelectionFramePayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("selection_frame"));
	public static final SelectionFramePayload HIDDEN = new SelectionFramePayload(false, FairTrade.id("none"), BlockPos.ZERO, BlockPos.ZERO, 0);

	public static final StreamCodec<RegistryFriendlyByteBuf, SelectionFramePayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.BOOL, SelectionFramePayload::shown,
		Identifier.STREAM_CODEC, SelectionFramePayload::dimension,
		BlockPos.STREAM_CODEC, SelectionFramePayload::from,
		BlockPos.STREAM_CODEC, SelectionFramePayload::to,
		ByteBufCodecs.INT, SelectionFramePayload::color,
		SelectionFramePayload::new
	);

	@Override
	public CustomPacketPayload.Type<SelectionFramePayload> type() {
		return TYPE;
	}
}
