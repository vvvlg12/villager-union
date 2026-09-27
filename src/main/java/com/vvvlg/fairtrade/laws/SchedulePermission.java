package com.vvvlg.fairtrade.laws;

/** Who may set a villager's own schedule when its village has no owned bell. Operators always may. */
public enum SchedulePermission {
	/** Any player with a work schedule. */
	ANYONE,
	/** Whoever set the villager's schedule first; anyone while it has none. */
	FIRST_SETTER,
	/** Operators only. */
	OPERATORS
}
