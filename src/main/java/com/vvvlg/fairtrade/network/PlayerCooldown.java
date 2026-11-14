package com.vvvlg.fairtrade.network;

import java.util.Map;
import java.util.WeakHashMap;

import net.minecraft.server.level.ServerPlayer;

/**
 * A short wait between two uses of the same thing by one player: clicks and packets a client could repeat every tick
 * (an edited client, a held key) each do their work once per wait at most. Kept in memory only.
 */
public final class PlayerCooldown {
	private final long ticks;
	private final Map<ServerPlayer, Long> lastUse = new WeakHashMap<>();

	public PlayerCooldown(long ticks) {
		this.ticks = ticks;
	}

	/** True if the player used it less than the wait ago; otherwise counts this use and returns false. */
	public boolean busy(ServerPlayer player) {
		long now = player.level().getGameTime();
		Long last = this.lastUse.get(player);
		if (waiting(now, last, this.ticks)) {
			return true;
		}

		this.lastUse.put(player, now);
		return false;
	}

	/** Whether a use at {@code now} comes too soon after {@code last}; a clock that went back never makes one wait. */
	static boolean waiting(long now, Long last, long ticks) {
		return last != null && now >= last && now - last < ticks;
	}
}
