package com.vvvlg.fairtrade.network;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.speech.SpeechStyle;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A villager says something, server to client: the client shows it over the villager's head, in chat, or both, as the
 * player chose (client.speech). Players without the mod get {@link #line} the way it falls back to, chat or action bar.
 *
 * @param entity  the villager's entity id
 * @param text    the words, for the bubble
 * @param line    the whole line, "[Librarian] words", as chat or the action bar shows it
 * @param note    what goes to the action bar with the bubble (a price, say); empty for nothing
 * @param style   the {@link SpeechStyle.Look}'s ordinal, times two, plus one if the line falls back to the action bar
 * @param ticks   how long the bubble stays
 */
public record SpeechPayload(int entity, Component text, Component line, Component note, int style, int ticks) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<SpeechPayload> TYPE = new CustomPacketPayload.Type<>(FairTrade.id("speech"));
	public static final StreamCodec<RegistryFriendlyByteBuf, SpeechPayload> CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, SpeechPayload::entity,
		ComponentSerialization.TRUSTED_STREAM_CODEC, SpeechPayload::text,
		ComponentSerialization.TRUSTED_STREAM_CODEC, SpeechPayload::line,
		ComponentSerialization.TRUSTED_STREAM_CODEC, SpeechPayload::note,
		ByteBufCodecs.VAR_INT, SpeechPayload::style,
		ByteBufCodecs.VAR_INT, SpeechPayload::ticks,
		SpeechPayload::new
	);

	public static SpeechPayload of(int entity, Component text, Component line, Component note, SpeechStyle.Look look, boolean overlay, int ticks) {
		return new SpeechPayload(entity, text, line, note, look.ordinal() * 2 + (overlay ? 1 : 0), ticks);
	}

	public SpeechStyle.Look look() {
		return SpeechStyle.Look.byOrdinal(this.style >> 1);
	}

	/** Whether the line goes to the action bar rather than chat, when it isn't only a bubble. */
	public boolean overlay() {
		return (this.style & 1) != 0;
	}

	@Override
	public CustomPacketPayload.Type<SpeechPayload> type() {
		return TYPE;
	}
}
