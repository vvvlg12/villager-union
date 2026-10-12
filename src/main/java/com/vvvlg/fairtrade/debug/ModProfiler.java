package com.vvvlg.fairtrade.debug;

import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;

import org.jspecify.annotations.Nullable;

/**
 * Measures how much of the server tick the mod takes, per part, for {@code /fairtrade debug perf}. Costs one
 * boolean check per call while it isn't running. Server thread only.
 */
public final class ModProfiler {
	public enum Section {
		/** Fatigue, leisure and the laws' schedule, every villager. */
		LAWS("laws"),
		/** Stay-at-shop behavior, working villagers. */
		STAY_AT_SHOP("stay_at_shop"),
		/** Hired villagers following their employer. */
		FOLLOW_EMPLOYER("follow_employer"),
		/** Shop signs refreshing themselves. */
		SHOP_SIGNS("shop_signs"),
		/** Shop evaluation (block scans). Always runs inside one of the other parts, so it is not added to the total. */
		SHOP_EVALUATION("shop_evaluation"),
		/** Everything that happens when a trade opens. */
		TRADE_START("trade_start"),
		/** Market board surveys. */
		MARKET_BOARD("market_board"),
		/** Crafting what sold out and special orders, every villager. */
		CRAFTING("crafting"),
		/** The villagers' union: grievances, rallies, petitions, thanks, the golem's warning; and the rallying villagers' walks. */
		UNION("union");

		private final String key;

		Section(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	private static final Map<Section, long[]> totals = new EnumMap<>(Section.class);
	private static boolean running;
	private static int ticksLeft;
	private static int ticksMeasured;
	private static @Nullable CommandSourceStack reportTo;

	private ModProfiler() {
	}

	/** @return a start time to pass to {@link #stop}, or 0 while not measuring */
	public static long start() {
		return running ? System.nanoTime() : 0L;
	}

	/** Runs a behavior body and counts its time. */
	public static boolean time(Section section, BooleanSupplier body) {
		long started = start();
		try {
			return body.getAsBoolean();
		} finally {
			stop(section, started);
		}
	}

	public static void stop(Section section, long started) {
		if (started != 0L && running) {
			long[] total = totals.computeIfAbsent(section, s -> new long[2]);
			total[0] += System.nanoTime() - started;
			total[1]++;
		}
	}

	/** Starts measuring for the given number of ticks; the report goes to {@code source}, if any. */
	public static void begin(int ticks, @Nullable CommandSourceStack source) {
		totals.clear();
		running = true;
		ticksLeft = ticks;
		ticksMeasured = 0;
		reportTo = source;
	}

	public static boolean isRunning() {
		return running;
	}

	/** Milliseconds per tick the section took during the last measurement. */
	public static double millisPerTick(Section section) {
		long[] total = totals.get(section);
		return total == null || ticksMeasured == 0 ? 0.0 : total[0] / 1.0E6 / ticksMeasured;
	}

	public static double totalMillisPerTick() {
		double sum = 0.0;
		for (Section section : Section.values()) {
			if (section != Section.SHOP_EVALUATION) {
				sum += millisPerTick(section);
			}
		}

		return sum;
	}

	public static List<Component> report(MinecraftServer server) {
		List<Component> lines = new ArrayList<>();
		lines.add(ServerText.tr("fairtrade.perf.header", ticksMeasured,
			String.format(Locale.ROOT, "%.3f", totalMillisPerTick()),
			String.format(Locale.ROOT, "%.2f", server.getAverageTickTimeNanos() / 1.0E6)));
		for (Section section : Section.values()) {
			long[] total = totals.get(section);
			long calls = total == null ? 0 : total[1];
			lines.add(Component.literal(String.format(Locale.ROOT, "  %s: %.3f ms/tick, %d calls", section.key(), millisPerTick(section), calls)));
		}

		return lines;
	}

	public static void onTick(MinecraftServer server) {
		if (!running) {
			return;
		}

		ticksMeasured++;
		if (--ticksLeft > 0) {
			return;
		}

		running = false;
		CommandSourceStack source = reportTo;
		reportTo = null;
		if (source != null) {
			for (Component line : report(server)) {
				source.sendSuccess(() -> line, false);
			}
		}
	}
}
