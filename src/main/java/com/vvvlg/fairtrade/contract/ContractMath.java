package com.vvvlg.fairtrade.contract;

/** Pure rules of labor contracts, free of Minecraft classes so they can be unit tested. */
public final class ContractMath {
	private ContractMath() {
	}

	/**
	 * Whether the employer has been gone so long that the contract lapses, so a villager whose employer never comes
	 * back (left the server, died in another world) isn't left jobless for good. Never before the employer was seen once.
	 */
	public static boolean lapsed(long lastSeen, long now, int absentDays) {
		return lastSeen > 0 && absentDays > 0 && now - lastSeen >= absentDays * 24000L;
	}
}
