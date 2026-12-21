package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Client to server: the player wrote a song on the composer screen. The server checks it all again (the blank sheet in
 * hand, the length, the notes, the title) before it writes anything on the sheet.
 *
 * @param title the name
 * @param step  game ticks a step lasts
 * @param voice a note 0 to 24 or "." for each step
 */
public record SaveSongPayload(String title, int step, String voice) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SaveSongPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("save_song"));

	public static final StreamCodec<RegistryFriendlyByteBuf, SaveSongPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.stringUtf8(96), SaveSongPayload::title,
		ByteBufCodecs.VAR_INT, SaveSongPayload::step,
		ByteBufCodecs.stringUtf8(1024), SaveSongPayload::voice,
		SaveSongPayload::new
	);

	@Override
	public CustomPacketPayload.Type<SaveSongPayload> type() {
		return TYPE;
	}
}
