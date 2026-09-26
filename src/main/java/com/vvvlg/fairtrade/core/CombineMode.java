package com.vvvlg.fairtrade.core;

/** How the multipliers of several simultaneous penalty states are combined. */
public enum CombineMode {
	/** Use the largest multiplier among the active penalties. */
	MAX,
	/** Multiply all active penalties together, capped by {@link PricingSettings#multiplyCap()}. */
	MULTIPLY
}
