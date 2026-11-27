package com.vvvlg.fairtrade.union;

/** How the picketers free a prisoner (rallies.jailbreak_mode). */
public enum JailbreakMode {
	/** It slips out while nobody watches: it turns up at the bell, a note left in the cell. No block is broken. */
	ESCAPE,
	/**
	 * They break an opening in the cell: only blocks tagged fairtrade:cage_breakable, and only where mobs may break
	 * blocks (the mobGriefing game rule; on NeoForge also other mods' say).
	 */
	BREAK
}
