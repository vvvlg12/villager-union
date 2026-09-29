package com.vvvlg.fairtrade.blueprint;

/** Who may build a blueprint at once, from its ghost; always in creative mode only. */
public enum InstantBuild {
	/** Anyone in creative mode. */
	CREATIVE,
	/** Operators in creative mode. */
	OPERATORS,
	NEVER
}
