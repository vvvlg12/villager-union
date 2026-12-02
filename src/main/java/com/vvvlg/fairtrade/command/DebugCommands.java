package com.vvvlg.fairtrade.command;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.network.DebugPanelPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/**
 * The operator's debug panel and its commands, to try the union out without waiting days for it. {@code /fairtrade
 * debug} opens the panel (with the mod on the client); its buttons run the commands below through {@code debug run}, so
 * what they say shows in the panel.
 *
 * <ul>
 * <li>{@code time hours|days N}, {@code time morning|work|evening|night|rally}: the clock moved on (as /time add moves
 * it), so the days pass for the union, the fatigue and the orders the way they pass when players sleep;</li>
 * <li>{@code union points REASON N|threshold|ignored N|boycott|golem|reset}: the nearest bell's union set up
 * directly;</li>
 * <li>{@code scene village|cage|boat|hit|kill|overwork|bed}: the real thing done near the player (see
 * {@link DebugScenes});</li>
 * <li>{@code order finish}: the nearest villager's special order made now.</li>
 * </ul>
 */
final class DebugCommands {
	private static final int MAX_HOURS = 240;
	private static final int MAX_DAYS = 30;
	/** A moment into the hour skipped to, so the schedule has surely turned over. */
	private static final int MARGIN_TICKS = 10;
	private static final int DAY_TICKS = WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR;
	/** What the last command run from each player's panel said, till the panel's refresh takes it (not saved). */
	private static final Map<UUID, List<Component>> ANSWERS = new HashMap<>();

	private DebugCommands() {
	}

	/** Adds the panel and its commands to /fairtrade debug. */
	static LiteralArgumentBuilder<CommandSourceStack> extend(LiteralArgumentBuilder<CommandSourceStack> debug) {
		LiteralArgumentBuilder<CommandSourceStack> points = Commands.literal("points");
		for (UnionState.Reason reason : UnionState.Reason.values()) {
			points.then(Commands.literal(reason.getSerializedName())
				.then(Commands.argument("points", IntegerArgumentType.integer(1, 100))
					.executes(ctx -> points(ctx.getSource(), reason, IntegerArgumentType.getInteger(ctx, "points")))));
		}

		return debug
			.executes(ctx -> panel(ctx.getSource(), true))
			.then(Commands.literal("panel")
				.executes(ctx -> panel(ctx.getSource(), true))
				.then(Commands.literal("refresh")
					.executes(ctx -> panel(ctx.getSource(), false))))
			.then(Commands.literal("run")
				.then(Commands.argument("command", StringArgumentType.greedyString())
					.executes(ctx -> run(ctx.getSource(), StringArgumentType.getString(ctx, "command")))))
			.then(Commands.literal("time")
				.then(Commands.literal("hours")
					.then(Commands.argument("hours", IntegerArgumentType.integer(1, MAX_HOURS))
						.executes(ctx -> skip(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "hours") * (long) WorkSchedule.TICKS_PER_HOUR))))
				.then(Commands.literal("days")
					.then(Commands.argument("days", IntegerArgumentType.integer(1, MAX_DAYS))
						.executes(ctx -> skip(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "days") * (long) DAY_TICKS))))
				.then(Commands.literal("morning")
					.executes(ctx -> skipTo(ctx.getSource(), schedule(ctx.getSource()).wakeUp())))
				.then(Commands.literal("work")
					.executes(ctx -> skipTo(ctx.getSource(), schedule(ctx.getSource()).workStart())))
				.then(Commands.literal("evening")
					.executes(ctx -> skipTo(ctx.getSource(), schedule(ctx.getSource()).workEnd())))
				.then(Commands.literal("night")
					.executes(ctx -> skipTo(ctx.getSource(), schedule(ctx.getSource()).bedtime())))
				.then(Commands.literal("rally")
					.executes(ctx -> skipToRally(ctx.getSource())))
				.then(Commands.literal("market")
					.executes(ctx -> skipToDay(ctx.getSource(), VillageCalendar.DayType.MARKET)))
				.then(Commands.literal("day_off")
					.executes(ctx -> skipToDay(ctx.getSource(), VillageCalendar.DayType.DAY_OFF))))
			.then(Commands.literal("union")
				.then(points)
				.then(Commands.literal("threshold")
					.executes(ctx -> threshold(ctx.getSource())))
				.then(Commands.literal("ignored")
					.then(Commands.argument("rallies", IntegerArgumentType.integer(0, 10))
						.executes(ctx -> ignored(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "rallies")))))
				.then(Commands.literal("boycott")
					.executes(ctx -> boycott(ctx.getSource())))
				.then(Commands.literal("golem")
					.executes(ctx -> golem(ctx.getSource())))
				.then(Commands.literal("reset")
					.executes(ctx -> reset(ctx.getSource()))))
			.then(Commands.literal("scene")
				.then(Commands.literal("village")
					.executes(ctx -> DebugScenes.village(ctx.getSource(), false))
					.then(Commands.literal("force")
						.executes(ctx -> DebugScenes.village(ctx.getSource(), true))))
				.then(Commands.literal("cage")
					.executes(ctx -> DebugScenes.cage(ctx.getSource())))
				.then(Commands.literal("boat")
					.executes(ctx -> DebugScenes.boat(ctx.getSource())))
				.then(Commands.literal("hit")
					.executes(ctx -> DebugScenes.hit(ctx.getSource(), false)))
				.then(Commands.literal("kill")
					.executes(ctx -> DebugScenes.hit(ctx.getSource(), true)))
				.then(Commands.literal("overwork")
					.executes(ctx -> DebugScenes.overwork(ctx.getSource())))
				.then(Commands.literal("bed")
					.executes(ctx -> DebugScenes.bed(ctx.getSource()))))
			.then(Commands.literal("order")
				.then(Commands.literal("finish")
					.executes(ctx -> DebugScenes.finishOrder(ctx.getSource()))))
			.then(Commands.literal("affinity")
				.executes(ctx -> DebugScenes.affinity(ctx.getSource(), null))
				.then(Commands.literal("set")
					.then(Commands.argument("points", DoubleArgumentType.doubleArg(0.0, 1000.0))
						.executes(ctx -> DebugScenes.affinity(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "points")))))
				.then(Commands.literal("idle")
					.then(Commands.argument("days", IntegerArgumentType.integer(1, 1000))
						.executes(ctx -> DebugScenes.affinityIdle(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "days"))))))
			.then(Commands.literal("trust")
				.executes(ctx -> DebugScenes.trust(ctx.getSource(), null))
				.then(Commands.literal("deeds")
					.then(Commands.argument("amount", DoubleArgumentType.doubleArg(-200.0, 200.0))
						.executes(ctx -> DebugScenes.trust(ctx.getSource(), DoubleArgumentType.getDouble(ctx, "amount")))))
				.then(grant()));
	}

	// ---- The panel ---------------------------------------------------------------------------------------------------

	/** Opens the panel on the player's client, or brings the open one up to date, with what the last command said. */
	/** {@code trust grant <step>}: the village at once thinks of you as that step, with no friends or deeds needed. */
	private static LiteralArgumentBuilder<CommandSourceStack> grant() {
		LiteralArgumentBuilder<CommandSourceStack> grant = Commands.literal("grant");
		for (TrustMath.Step step : TrustMath.Step.values()) {
			if (step != TrustMath.Step.OUTCAST) {
				grant.then(Commands.literal(step.key()).executes(ctx -> DebugScenes.grant(ctx.getSource(), step)));
			}
		}

		return grant;
	}

	private static int panel(CommandSourceStack source, boolean open) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		List<Component> log = ANSWERS.getOrDefault(player.getUUID(), List.of());
		ANSWERS.remove(player.getUUID());
		if (!Platform.INSTANCE.canSend(player, DebugPanelPayload.TYPE)) {
			source.sendFailure(ServerText.tr("fairtrade.debug.no_client"));
			return 0;
		}

		Platform.INSTANCE.send(player, new DebugPanelPayload(open, status(source, player), List.copyOf(log)));
		return 1;
	}

	/**
	 * Runs a command for the panel: what it says goes to the panel as well as to the chat. Run from a command, it is
	 * queued to run after this one: so is the panel's refresh that carries its answer.
	 */
	private static int run(CommandSourceStack source, String command) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		List<Component> log = new ArrayList<>();
		ANSWERS.put(player.getUUID(), log);
		String line = command.startsWith("/") ? command.substring(1) : command;
		source.getServer().getCommands().performPrefixedCommand(source.withSource(new Capture(player, log)), line);
		source.getServer().getCommands().performPrefixedCommand(source, "fairtrade debug panel refresh");
		return 1;
	}

	/** Passes what a command says on to the player, keeping a copy for the panel. */
	private record Capture(ServerPlayer player, List<Component> lines) implements CommandSource {
		@Override
		public void sendSystemMessage(Component message) {
			this.lines.add(message);
			this.player.sendSystemMessage(message);
		}

		@Override
		public boolean acceptsSuccess() {
			return true;
		}

		@Override
		public boolean acceptsFailure() {
			return true;
		}

		@Override
		public boolean shouldInformAdmins() {
			return true;
		}
	}

	/** The time, the nearest bell, and what its union is up to. */
	private static List<Component> status(CommandSourceStack source, ServerPlayer player) {
		ServerLevel level = source.getLevel();
		List<Component> lines = new ArrayList<>();
		long clock = level.getOverworldClockTime();
		lines.add(ServerText.tr("fairtrade.debug.status.time", Days.today(level), clockText(clock), slotName(schedule(source).slotAt(clock)))
			.withStyle(ChatFormatting.WHITE));
		Optional<BlockPos> bell = FairTradeCommand.nearestBell(source);
		if (bell.isEmpty()) {
			lines.add(ServerText.tr("fairtrade.debug.status.no_bell").withStyle(ChatFormatting.GRAY));
		} else if (!Union.enabled()) {
			lines.add(ServerText.tr("fairtrade.debug.no_union").withStyle(ChatFormatting.GRAY));
		} else {
			BlockPos pos = bell.get();
			lines.add(ServerText.tr("fairtrade.debug.status.bell", pos.getX(), pos.getY(), pos.getZ(), Union.villagersOf(level, pos).size())
				.withStyle(ChatFormatting.WHITE));
			List<Component> report = Union.report(level, pos);
			lines.addAll(report.isEmpty() ? List.of(ServerText.tr("fairtrade.union.report.none").withStyle(ChatFormatting.GRAY)) : report);
			lines.addAll(Union.debug(level, pos));
		}

		if (player.isCreative()) {
			lines.add(ServerText.tr("fairtrade.debug.status.creative").withStyle(ChatFormatting.GRAY));
		}

		return lines;
	}

	/** "08:30": the hour of the day, sunrise at six. */
	private static String clockText(long clock) {
		long tick = Math.floorMod(clock, (long) DAY_TICKS);
		long hour = (tick / WorkSchedule.TICKS_PER_HOUR + WorkSchedule.SUNRISE_HOUR) % WorkSchedule.HOURS_PER_DAY;
		long minute = tick % WorkSchedule.TICKS_PER_HOUR * 60 / WorkSchedule.TICKS_PER_HOUR;
		return String.format(Locale.ROOT, "%02d:%02d", hour, minute);
	}

	private static Component slotName(WorkSchedule.Slot slot) {
		return ServerText.tr(switch (slot) {
			case WORK -> "fairtrade.debug.slot.work";
			case MEET -> "fairtrade.debug.slot.meet";
			case REST -> "fairtrade.debug.slot.rest";
			case IDLE -> "fairtrade.debug.slot.idle";
		});
	}

	// ---- Time ----------------------------------------------------------------------------------------------------------

	/** The working day of the nearest bell's laws, vanilla's without them. */
	private static WorkSchedule schedule(CommandSourceStack source) {
		Optional<BlockPos> bell = FairTradeCommand.nearestBell(source);
		VillageLaws laws = bell.isPresent() && ConfigManager.get().laws.enabled ? Laws.villageLaws(source.getLevel(), bell.get()) : null;
		return laws != null ? laws.schedule() : WorkSchedule.VANILLA;
	}

	/** The ticks into a day (from sunrise) at which the hour of the day starts. */
	private static long hourTick(int hour) {
		return Math.floorMod((long) (hour - WorkSchedule.SUNRISE_HOUR) * WorkSchedule.TICKS_PER_HOUR, (long) DAY_TICKS);
	}

	/** Moves the clock on to the next time the hour of the day comes (tomorrow's, if it is that hour now). */
	private static int skipTo(CommandSourceStack source, int hour) {
		long clock = source.getLevel().getOverworldClockTime();
		long ticks = Math.floorMod(hourTick(hour) - Math.floorMod(clock, (long) DAY_TICKS), (long) DAY_TICKS);
		return skip(source, (ticks <= 0 ? DAY_TICKS : ticks) + MARGIN_TICKS);
	}

	/**
	 * Moves the clock on by /time add: everything that goes by the clock sees the time pass. Run from a command, it runs
	 * right after this one, so the time it comes to is worked out here.
	 */
	private static int skip(CommandSourceStack source, long ticks) {
		long clock = source.getLevel().getOverworldClockTime() + ticks;
		source.getServer().getCommands().performPrefixedCommand(source.withSuppressedOutput(), "time add " + ticks);
		String hours = ticks % WorkSchedule.TICKS_PER_HOUR == 0 ? Long.toString(ticks / WorkSchedule.TICKS_PER_HOUR)
			: String.format(Locale.ROOT, "%.1f", ticks / (double) WorkSchedule.TICKS_PER_HOUR);
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.time.skipped", hours, Days.ahead(source.getLevel()) + LeisureMath.day(clock), clockText(clock)), false);
		return 1;
	}

	/**
	 * Moves the clock on to the start of the working hours of the nearest bell's next market day or day off (today's, if
	 * its working hours haven't begun yet).
	 */
	private static int skipToDay(CommandSourceStack source, VillageCalendar.DayType type) {
		ServerLevel level = source.getLevel();
		Optional<BlockPos> bell = FairTradeCommand.nearestBell(source);
		VillageLaws laws = bell.map(pos -> Laws.villageLaws(level, pos)).orElse(null);
		if (laws == null || !laws.calendar() || !ConfigManager.get().calendar.enabled) {
			source.sendFailure(ServerText.tr("fairtrade.debug.time.no_calendar"));
			return 0;
		}

		VillageCalendar calendar = ConfigManager.get().calendar.math();
		long clock = level.getOverworldClockTime();
		long today = Days.today(level);
		long start = hourTick(laws.schedule().workStart()) + MARGIN_TICKS;
		long day = calendar.type(today) == type && Math.floorMod(clock, (long) DAY_TICKS) < start ? today : calendar.next(today, type);
		if (day < 0) {
			source.sendFailure(ServerText.tr("fairtrade.debug.time.no_such_day"));
			return 0;
		}

		return skip(source, (day - Days.ahead(level)) * DAY_TICKS + start - clock);
	}

	/** Moves the clock on to the start of the working day the rally planned at the nearest bell begins on. */
	private static int skipToRally(CommandSourceStack source) {
		ServerLevel level = source.getLevel();
		Optional<BlockPos> bell = FairTradeCommand.nearestBell(source);
		UnionState state = bell.isPresent() && Union.enabled() ? Union.at(level, bell.get()) : null;
		if (state == null) {
			source.sendFailure(ServerText.tr("fairtrade.debug.no_union"));
			return 0;
		}

		Optional<UnionState.Rally> planned = state.rally();
		if (planned.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.time.no_rally"));
			return 0;
		}

		UnionState.Rally rally = planned.get();
		if (rally.active()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.time.rally_on"));
			return 0;
		}

		if (level.getServer().getPlayerList().getPlayer(rally.culprit()) == null) {
			source.sendFailure(ServerText.tr("fairtrade.debug.time.culprit_away", rally.culpritName()));
			return 0;
		}

		WorkSchedule schedule = schedule(source);
		long clock = level.getOverworldClockTime();
		if (Days.today(level) >= rally.day() && schedule.slotAt(clock) == WorkSchedule.Slot.WORK) {
			source.sendSuccess(() -> ServerText.tr("fairtrade.debug.time.rally_now"), false);
			return 1;
		}

		long day = Math.max(rally.day(), Days.today(level)) - Days.ahead(level);
		long start = day * DAY_TICKS + hourTick(schedule.workStart());
		if (start <= clock) {
			start += DAY_TICKS;
		}

		return skip(source, start - clock + MARGIN_TICKS);
	}

	// ---- The union -----------------------------------------------------------------------------------------------------

	/** The nearest bell, if its union is on; says why not otherwise. */
	static Optional<BlockPos> unionBell(CommandSourceStack source) {
		Optional<BlockPos> bell = Union.enabled() ? FairTradeCommand.nearestBell(source) : Optional.empty();
		if (bell.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.debug.no_union"));
		}

		return bell;
	}

	private static int points(CommandSourceStack source, UnionState.Reason reason, int points) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<BlockPos> bell = unionBell(source);
		if (bell.isEmpty() || !Union.debugOffend(source.getLevel(), bell.get(), player, reason, cause(reason), points, null)) {
			return 0;
		}

		tellPoints(source, bell.get(), player, reason, points);
		return 1;
	}

	/** As much more held against the player as brings them to the threshold, for a killing: a rally nothing can call off. */
	private static int threshold(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<BlockPos> bell = unionBell(source);
		UnionState state = bell.isPresent() ? Union.at(source.getLevel(), bell.get()) : null;
		if (state == null) {
			return 0;
		}

		int threshold = Math.max(1, ConfigManager.get().rallies.threshold);
		int missing = threshold - state.grievance(player.getUUID()).points();
		if (missing <= 0) {
			source.sendSuccess(() -> ServerText.tr("fairtrade.debug.union.at_threshold", threshold), false);
			return 1;
		}

		Union.debugOffend(source.getLevel(), bell.get(), player, UnionState.Reason.KILLING, UnionState.Cause.KILLING, missing, null);
		tellPoints(source, bell.get(), player, UnionState.Reason.KILLING, missing);
		return 1;
	}

	private static void tellPoints(CommandSourceStack source, BlockPos bell, ServerPlayer player, UnionState.Reason reason, int points) {
		UnionState state = Union.at(source.getLevel(), bell);
		int now = state != null ? state.grievance(player.getUUID()).points() : 0;
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.union.points", points, Union.demands(Set.of(reason)), now,
			ConfigManager.get().rallies.threshold), false);
	}

	/** What each reason is held as when it comes of the panel rather than of something done. */
	private static UnionState.Cause cause(UnionState.Reason reason) {
		return switch (reason) {
			case PRISONERS -> UnionState.Cause.CELLS;
			case KILLING -> UnionState.Cause.KILLING;
			case OVERWORK -> UnionState.Cause.OVERWORK;
			case CHILDREN -> UnionState.Cause.CHILDREN;
			case HOMES -> UnionState.Cause.HOMES;
			case HITS -> UnionState.Cause.HIT;
		};
	}

	private static int ignored(CommandSourceStack source, int rallies) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<BlockPos> bell = unionBell(source);
		if (bell.isEmpty() || !Union.debugEscalate(source.getLevel(), bell.get(), player, rallies, false)) {
			return 0;
		}

		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.union.ignored", rallies, config.jailbreakAfter, config.golemAfter, config.boycottAfter), false);
		return 1;
	}

	private static int boycott(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<BlockPos> bell = unionBell(source);
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		if (bell.isEmpty() || !Union.debugEscalate(source.getLevel(), bell.get(), player, Math.max(1, config.boycottAfter), true)) {
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.union.boycott", Math.max(1, config.boycottDays)), false);
		return 1;
	}

	/** The golem's warning due now: as many rallies ignored as it takes. */
	private static int golem(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<BlockPos> bell = unionBell(source);
		UnionState state = bell.isPresent() ? Union.at(source.getLevel(), bell.get()) : null;
		if (state == null) {
			return 0;
		}

		int ignored = Math.max(state.grievance(player.getUUID()).ignored(), Math.max(1, ConfigManager.get().rallies.golemAfter));
		Union.debugEscalate(source.getLevel(), bell.get(), player, ignored, state.grievance(player.getUUID()).boycotted(state.day()));
		source.sendSuccess(() -> ServerText.tr(ConfigManager.get().rallies.golemWarning ? "fairtrade.debug.union.golem" : "fairtrade.debug.union.golem_off"),
			false);
		return 1;
	}

	private static int reset(CommandSourceStack source) {
		Optional<BlockPos> bell = unionBell(source);
		if (bell.isEmpty() || !Union.debugReset(source.getLevel(), bell.get())) {
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.debug.union.reset"), true);
		return 1;
	}
}
