package com.vvvlg.fairtrade.ai;

/** Which fence gates villagers open by themselves (vanilla: none, gates keep them in). */
public enum GatePolicy {
	/** Every gate. Pens and farms fenced with gates let villagers out. */
	ALWAYS,
	/** Gates near the villager's own workstation, such as the gate in its counter; any others keep it in. */
	OWN_SHOP,
	/** None, as in vanilla. */
	NEVER
}
