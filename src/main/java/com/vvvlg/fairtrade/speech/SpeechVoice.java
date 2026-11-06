package com.vvvlg.fairtrade.speech;

/**
 * How villagers speak on this server (messages.speech_style). Villagers in Minecraft speak no language, so by default
 * they don't: they make sounds, and the player reads what happens in a neutral line over the hotbar.
 */
public enum SpeechVoice {
	/** Villagers say their lines: in bubbles, in chat, over the hotbar. */
	NORMAL,
	/** Sounds and particles instead of words; neutral lines over the hotbar where the player needs to know; rally chants are a rhythm. */
	IMMERSIVE
}
