package com.vvvlg.fairtrade.laws;

/**
 * On a client, who a bell gives way to (see {@link BellLocks#lock}). Kept on the bell block entity by a mixin and sent
 * with its update; not saved, the server works it out from the bell's laws.
 */
public interface KeptBell {
	String fairtrade$keepers();
}
