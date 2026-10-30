package com.vvvlg.fairtrade.calendar;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.core.BellPhase;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A bell's comparator signal: the phase of its village's day (see {@link BellPhase}), by its laws' schedule and
 * calendar, or vanilla's day at a bell without laws. Every second each bell looks whether the phase changed and tells
 * its comparators.
 */
public final class BellSignal {
	private static final int CHECK_TICKS = 20;
	/** The phase each bell last told its comparators. */
	private static final Map<GlobalPos, Integer> TOLD = new HashMap<>();

	private BellSignal() {
	}

	public static boolean enabled() {
		return ConfigManager.get().enabled && ConfigManager.get().calendar.bellSignal;
	}

	/** The phase now, 0 with the signal off. */
	public static int phase(Level level, BlockPos bell) {
		if (!enabled() || !(level instanceof ServerLevel server)) {
			return 0;
		}

		VillageLaws village = ConfigManager.get().laws.enabled ? Laws.villageLaws(server, bell) : null;
		WorkSchedule schedule = village != null ? village.schedule() : WorkSchedule.VANILLA;
		return BellPhase.signal(schedule.slotAt(server.getOverworldClockTime()), Laws.dayType(server, village));
	}

	/** From the bell's own tick: a changed phase updates the comparators round it. */
	public static void tick(Level level, BlockPos pos, BlockState state) {
		if ((level.getGameTime() + pos.asLong()) % CHECK_TICKS != 0 || !enabled()) {
			return;
		}

		int now = phase(level, pos);
		Integer told = TOLD.put(GlobalPos.of(level.dimension(), pos.immutable()), now);
		if (told == null || told != now) {
			level.updateNeighbourForOutputSignal(pos, state.getBlock());
		}
	}

	/** Forgets what the bells told: a new world. */
	public static void clear() {
		TOLD.clear();
	}
}
