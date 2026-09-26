package com.vvvlg.fairtrade.core;

import java.util.Locale;

/**
 * Trader states, declared from worst to best. When several penalty states apply at once,
 * the first one in declaration order is the one reported to the player.
 */
public enum TraderState {
	IN_VEHICLE,
	CONFINED,
	NO_SHOP,
	OFF_HOURS,
	AWAY,
	AT_SHOP;

	/** Lower-case name used in translation keys and config. */
	public String key() {
		return this.name().toLowerCase(Locale.ROOT);
	}

	public boolean isPenalty() {
		return this != AT_SHOP;
	}
}
