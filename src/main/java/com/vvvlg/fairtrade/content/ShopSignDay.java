package com.vvvlg.fairtrade.content;

import net.minecraft.util.StringRepresentable;

/** What the village calendar puts on a shop sign: nothing on a working day, BUY on a market day, OFF on a day off. */
public enum ShopSignDay implements StringRepresentable {
	WORK("work"),
	MARKET("market"),
	DAY_OFF("day_off");

	private final String name;

	ShopSignDay(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return this.name;
	}
}
