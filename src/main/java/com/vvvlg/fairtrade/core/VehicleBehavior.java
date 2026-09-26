package com.vvvlg.fairtrade.core;

/** What a villager sitting in a vehicle does when a player tries to trade. */
public enum VehicleBehavior {
	/** No trading screen at all. */
	REFUSE,
	/** Trades, but with the IN_VEHICLE multiplier. */
	PENALTY
}
