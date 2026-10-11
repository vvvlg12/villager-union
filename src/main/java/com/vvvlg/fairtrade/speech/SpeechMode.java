package com.vvvlg.fairtrade.speech;

/** How a player with the mod sees what villagers say: in bubbles over their heads, in chat, or both. */
public enum SpeechMode {
	BUBBLES,
	CHAT,
	BOTH;

	public boolean bubbles() {
		return this != CHAT;
	}

	public boolean chat() {
		return this != BUBBLES;
	}
}
