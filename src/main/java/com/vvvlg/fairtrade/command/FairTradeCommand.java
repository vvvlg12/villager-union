package com.vvvlg.fairtrade.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.blueprint.Blueprint;
import com.vvvlg.fairtrade.blueprint.BlueprintManager;
import com.vvvlg.fairtrade.blueprint.BlueprintSelection;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.VillageNameMath;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.holiday.Fair;
import com.vvvlg.fairtrade.holiday.FairManager;
import com.vvvlg.fairtrade.holiday.HolidayFair;
import com.vvvlg.fairtrade.holiday.TownFairs;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.ledger.RankView;
import com.vvvlg.fairtrade.network.OpenConfigPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Petitions;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.village.Arrivals;
import com.vvvlg.fairtrade.village.RankManager;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.entity.BellBlockEntity;

/**
 * /fairtrade inspect [target], config, reload, demo [fish] [force], fish protest [stop], fish stalefish, laws release|clear &lt;bell&gt;, village name [&lt;name&gt;|reset],
 * village rank [set &lt;rank&gt;], village fair, village title,
 * rally [bell] [start &lt;player&gt;|stop|debug|forgive &lt;player&gt;] (the nearest bell without one), rally petition &lt;player&gt;, rally thanks &lt;player&gt;, rally demo [force], blueprint save &lt;name&gt; [&lt;from&gt; &lt;to&gt;] (without them, the corners picked with a stick), blueprint clear,
 * debug village [radius], debug perf [seconds], and the debug panel's commands (see {@link DebugCommands}).
 */
public final class FairTradeCommand {
	/** How far a rally command given without coordinates looks for a bell, in blocks. */
	private static final int NEAR_BELL = 32;
	/** How far off a bell a command's position may be and still mean it. */
	private static final int BELL_SLACK = 2;

	private FairTradeCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection) {
		dispatcher.register(Commands.literal(FairTrade.MOD_ID)
			.then(Commands.literal("inspect")
				.requires(FairTradeCommand::canInspect)
				.executes(ctx -> inspectLookTarget(ctx.getSource()))
				.then(Commands.argument("target", EntityArgument.entity())
					.executes(ctx -> send(ctx.getSource(), InspectService.inspectEntity(EntityArgument.getEntity(ctx, "target"))))))
			.then(Commands.literal("config")
				.executes(ctx -> openConfig(ctx.getSource())))
			.then(Commands.literal("reload")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> reload(ctx.getSource())))
			.then(Commands.literal("demo")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> demo(ctx.getSource(), false))
				.then(Commands.literal("force")
					.executes(ctx -> demo(ctx.getSource(), true)))
				.then(Commands.literal("fish")
					.executes(ctx -> fishDemo(ctx.getSource(), false))
					.then(Commands.literal("force")
						.executes(ctx -> fishDemo(ctx.getSource(), true)))))
			.then(Commands.literal("fish")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("protest")
					.executes(ctx -> fishProtest(ctx.getSource(), true))
					.then(Commands.literal("stop")
						.executes(ctx -> fishProtest(ctx.getSource(), false))))
				.then(Commands.literal("stalefish")
					.executes(ctx -> stalefish(ctx.getSource()))))
			.then(Commands.literal("laws")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("release")
					.then(Commands.argument("bell", BlockPosArgument.blockPos())
						.executes(ctx -> releaseBell(ctx.getSource(), namedBell(ctx), false))))
				.then(Commands.literal("clear")
					.then(Commands.argument("bell", BlockPosArgument.blockPos())
						.executes(ctx -> releaseBell(ctx.getSource(), namedBell(ctx), true)))))
			.then(Commands.literal("village")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("name")
					.executes(ctx -> nearBell(ctx.getSource(), bell -> villageName(ctx.getSource(), bell)))
					.then(Commands.literal("reset")
						.executes(ctx -> nearBell(ctx.getSource(), bell -> resetVillageName(ctx.getSource(), bell))))
					.then(Commands.argument("name", StringArgumentType.greedyString())
						.executes(ctx -> nearBell(ctx.getSource(), bell -> renameVillage(ctx.getSource(), bell, StringArgumentType.getString(ctx, "name"))))))
				.then(Commands.literal("rank")
					.executes(ctx -> nearBell(ctx.getSource(), bell -> villageRank(ctx.getSource(), bell)))
					.then(Commands.literal("set")
						.then(Commands.argument("rank", StringArgumentType.greedyString())
							.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(RankManager.INSTANCE.ladder().ids(), builder))
							.executes(ctx -> nearBell(ctx.getSource(), bell -> setVillageRank(ctx.getSource(), bell, StringArgumentType.getString(ctx, "rank")))))))
				.then(Commands.literal("fair")
					.executes(ctx -> nearBell(ctx.getSource(), bell -> villageFair(ctx.getSource(), bell))))
				.then(Commands.literal("title")
					.executes(ctx -> nearBell(ctx.getSource(), bell -> villageTitle(ctx.getSource(), bell)))))
			.then(Commands.literal("rally")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				// Without coordinates: the nearest bell.
				.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyStatus(ctx.getSource(), bell)))
				.then(Commands.literal("demo")
					.executes(ctx -> rallyDemo(ctx.getSource(), false))
					.then(Commands.literal("force")
						.executes(ctx -> rallyDemo(ctx.getSource(), true))))
				.then(Commands.literal("start")
					.then(Commands.argument("player", EntityArgument.player())
						.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyStart(ctx.getSource(), bell, EntityArgument.getPlayer(ctx, "player"))))))
				.then(Commands.literal("petition")
					.then(Commands.argument("player", EntityArgument.player())
						.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyPetition(ctx.getSource(), bell, EntityArgument.getPlayer(ctx, "player"))))))
				.then(Commands.literal("thanks")
					.then(Commands.argument("player", EntityArgument.player())
						.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyThanks(ctx.getSource(), bell, EntityArgument.getPlayer(ctx, "player"))))))
				.then(Commands.literal("stop")
					.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyStop(ctx.getSource(), bell))))
				.then(Commands.literal("debug")
					.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyDebug(ctx.getSource(), bell))))
				.then(Commands.literal("forgive")
					.then(Commands.argument("player", EntityArgument.player())
						.executes(ctx -> nearBell(ctx.getSource(), bell -> rallyForgive(ctx.getSource(), bell, EntityArgument.getPlayer(ctx, "player"))))))
				.then(Commands.argument("bell", BlockPosArgument.blockPos())
					.executes(ctx -> rallyStatus(ctx.getSource(), namedBell(ctx)))
					.then(Commands.literal("start")
						.then(Commands.argument("player", EntityArgument.player())
							.executes(ctx -> rallyStart(ctx.getSource(), namedBell(ctx), EntityArgument.getPlayer(ctx, "player")))))
					.then(Commands.literal("petition")
						.then(Commands.argument("player", EntityArgument.player())
							.executes(ctx -> rallyPetition(ctx.getSource(), namedBell(ctx), EntityArgument.getPlayer(ctx, "player")))))
					.then(Commands.literal("thanks")
						.then(Commands.argument("player", EntityArgument.player())
							.executes(ctx -> rallyThanks(ctx.getSource(), namedBell(ctx), EntityArgument.getPlayer(ctx, "player")))))
					.then(Commands.literal("stop")
						.executes(ctx -> rallyStop(ctx.getSource(), namedBell(ctx))))
					.then(Commands.literal("debug")
						.executes(ctx -> rallyDebug(ctx.getSource(), namedBell(ctx))))
					.then(Commands.literal("forgive")
						.then(Commands.argument("player", EntityArgument.player())
							.executes(ctx -> rallyForgive(ctx.getSource(), namedBell(ctx), EntityArgument.getPlayer(ctx, "player")))))))
			.then(Commands.literal("blueprint")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("clear")
					.executes(ctx -> clearSelection(ctx.getSource())))
				.then(Commands.literal("save")
					.then(Commands.argument("name", StringArgumentType.word())
						// Without coordinates: the corners picked with a stick.
						.executes(ctx -> saveSelection(ctx.getSource(), StringArgumentType.getString(ctx, "name")))
						.then(Commands.argument("from", BlockPosArgument.blockPos())
							.then(Commands.argument("to", BlockPosArgument.blockPos())
								.executes(ctx -> saveBlueprint(ctx.getSource(), StringArgumentType.getString(ctx, "name"),
									BlockPosArgument.getLoadedBlockPos(ctx, "from"), BlockPosArgument.getLoadedBlockPos(ctx, "to"))))))))
			.then(DebugCommands.extend(Commands.literal("debug")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)))
				.then(Commands.literal("village")
					.executes(ctx -> VillageSurvey.run(ctx.getSource(), VillageSurvey.DEFAULT_RADIUS))
					.then(Commands.argument("radius", IntegerArgumentType.integer(16, 256))
						.executes(ctx -> VillageSurvey.run(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius")))))
				.then(Commands.literal("perf")
					.executes(ctx -> perf(ctx.getSource(), 10))
					.then(Commands.argument("seconds", IntegerArgumentType.integer(1, 300))
						.executes(ctx -> perf(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "seconds")))))));
	}

	private static boolean canInspect(CommandSourceStack source) {
		return ConfigManager.get().commands.inspectForEveryone || Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source);
	}

	/**
	 * Opens the settings screen on the player's own client, for everyone: it edits that client's config file, which
	 * on a server only matters for the client's own section (the screen says so).
	 */
	private static int openConfig(CommandSourceStack source) {
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.config.player_only"));
			return 0;
		}

		if (!Platform.INSTANCE.canSend(player, OpenConfigPayload.TYPE)) {
			source.sendFailure(ServerText.tr("fairtrade.command.config.needs_client_mod"));
			return 0;
		}

		Platform.INSTANCE.send(player, OpenConfigPayload.INSTANCE);
		return 1;
	}

	private static int reload(CommandSourceStack source) {
		boolean ok = ConfigManager.load();
		ServerText.load(ConfigManager.get().serverLanguage);
		ShopRegistry.INSTANCE.clear();
		BlueprintManager.INSTANCE.reloadOwn();
		// inspect_for_everyone may have changed: resend the command tree so clients see the right commands.
		MinecraftServer server = source.getServer();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			server.getCommands().sendCommands(player);
		}

		if (ok) {
			source.sendSuccess(() -> ServerText.tr("fairtrade.command.reload.success"), true);
			return 1;
		}

		source.sendFailure(ServerText.tr("fairtrade.command.reload.failed"));
		return 0;
	}

	/**
	 * Builds the demo street so that the player stands in it, 3 blocks south of the bell. Refuses when
	 * something would be destroyed, unless forced; forcing also replaces the villagers of a demo built there before.
	 */
	private static int demo(CommandSourceStack source, boolean force) {
		if (!FairTradeContent.isRegistered()) {
			source.sendFailure(ServerText.tr("fairtrade.demo.no_content"));
			return 0;
		}

		BlockPos origin = BlockPos.containing(source.getPosition()).north(3);
		int obstructions = DemoBuilder.obstructions(source.getLevel(), origin);
		if (obstructions > 0 && !force) {
			source.sendFailure(ServerText.tr("fairtrade.demo.occupied", obstructions, DemoBuilder.HALF_X * 2 + 1, DemoBuilder.HALF_Z * 2 + 1));
			return 0;
		}

		DemoBuilder.removeOldDemo(source.getLevel(), origin);
		DemoBuilder.build(source.getLevel(), origin);
		source.sendSuccess(() -> ServerText.tr("fairtrade.demo.built"), true);
		return 1;
	}

	/** Saves a building as a blueprint of the server's own, for the ledger book; signed by whoever saved it. */
	private static int saveBlueprint(CommandSourceStack source, String name, BlockPos from, BlockPos to) {
		try {
			Blueprint blueprint = BlueprintManager.INSTANCE.save(source.getLevel(), from, to, name, source.getTextName());
			String file = BlueprintManager.ownFolder().resolve(name + ".nbt").toString();
			source.sendSuccess(() -> ServerText.tr("fairtrade.command.blueprint.saved", name, blueprint.shape().blockCount(), file), true);
			if (blueprint.profession().isEmpty()) {
				source.sendSuccess(() -> ServerText.tr("fairtrade.command.blueprint.no_workstation"), false);
			}

			return 1;
		} catch (IllegalArgumentException e) {
			source.sendFailure(ServerText.tr("fairtrade.command.blueprint.too_big", e.getMessage(), ConfigManager.get().blueprints.maxSize));
		} catch (Exception e) {
			FairTrade.LOGGER.error("Failed to save blueprint {}", name, e);
			source.sendFailure(ServerText.tr("fairtrade.command.blueprint.failed", e.toString()));
		}

		return 0;
	}

	/** Saves what lies between the two corners the player picked with a stick. */
	private static int saveSelection(CommandSourceStack source, String name) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		Optional<BlueprintSelection.Selection> area = BlueprintSelection.area(player);
		if (area.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.command.blueprint.select_first"));
			return 0;
		}

		BlueprintSelection.Selection selection = area.get();
		BlockPos second = Objects.requireNonNull(selection.second());
		if (!selection.dimension().equals(source.getLevel().dimension())) {
			source.sendFailure(ServerText.tr("fairtrade.command.blueprint.other_level"));
			return 0;
		}

		if (!source.getLevel().isLoaded(selection.first()) || !source.getLevel().isLoaded(second)) {
			source.sendFailure(ServerText.tr("fairtrade.command.blueprint.not_loaded"));
			return 0;
		}

		int saved = saveBlueprint(source, name, selection.first(), second);
		// Saved: the corners go, so the next save can't take the same building again under another name.
		if (saved > 0) {
			BlueprintSelection.clear(player);
			source.sendSuccess(() -> ServerText.tr("fairtrade.command.blueprint.pick_next"), false);
		}

		return saved;
	}

	private static int clearSelection(CommandSourceStack source) throws CommandSyntaxException {
		boolean had = BlueprintSelection.clear(source.getPlayerOrException());
		source.sendSuccess(() -> ServerText.tr(had ? "fairtrade.command.blueprint.cleared" : "fairtrade.command.blueprint.nothing_selected"), false);
		return had ? 1 : 0;
	}

	/** Measures the mod's share of the server tick for a while and reports it to whoever asked. */
	private static int perf(CommandSourceStack source, int seconds) {
		ModProfiler.begin(seconds * 20, source);
		source.sendSuccess(() -> ServerText.tr("fairtrade.perf.started", seconds), false);
		return 1;
	}

	private static int villageName(CommandSourceStack source, BlockPos bell) {
		Component name = Villages.name(source.getLevel(), bell);
		if (name == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.village.none"));
			return 0;
		}

		VillageNameMath.Village village = Villages.kept(source.getLevel(), bell);
		source.sendSuccess(() -> village != null && Villages.showsGiven(village.name()) ? ServerText.tr("fairtrade.command.village.named", name, village.namedBy())
			: ServerText.tr("fairtrade.command.village.name", name), false);
		return 1;
	}

	private static int renameVillage(CommandSourceStack source, BlockPos bell, String words) {
		if (!Villages.enabled()) {
			return villageName(source, bell);
		}

		String name = VillageNameMath.clean(words);
		Component wrong = Villages.wrong(name);
		if (wrong != null) {
			source.sendFailure(wrong);
			return 0;
		}

		// The owner and the council may name it again at once.
		Villages.rename(source.getLevel(), bell, name, source.getTextName(), -1L);
		return villageName(source, bell);
	}

	private static int resetVillageName(CommandSourceStack source, BlockPos bell) {
		if (Villages.enabled()) {
			Villages.reset(source.getLevel(), bell, source.getTextName());
		}

		return villageName(source, bell);
	}

	/** The village counted now: its rank, and what the next one asks for. */
	private static int villageRank(CommandSourceStack source, BlockPos bell) {
		RankView rank = Ranks.view(source.getLevel(), bell);
		if (rank == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.village.no_rank"));
			return 0;
		}

		source.sendSuccess(() -> Villages.title(source.getLevel(), bell).copy().withStyle(ChatFormatting.GOLD), false);
		rank.notes().forEach(note -> source.sendSuccess(() -> note.copy().withStyle(ChatFormatting.GRAY), false));
		source.sendSuccess(rank::heading, false);
		for (RankView.Line need : rank.needs()) {
			source.sendSuccess(() -> Component.literal(need.met() ? " \u2714 " : " \u2718 ").append(need.text())
				.withStyle(need.met() ? ChatFormatting.GREEN : ChatFormatting.RED), false);
		}

		return 1;
	}

	/** Gives the village a rank by hand: its file's id, or only the name of the file for a rank of the mod's. */
	private static int setVillageRank(CommandSourceStack source, BlockPos bell, String rank) {
		String id = rank.indexOf(':') < 0 ? FairTrade.MOD_ID + ":" + rank : rank;
		if (!Ranks.give(source.getLevel(), bell, id)) {
			source.sendFailure(ServerText.tr("fairtrade.command.village.unknown_rank", rank));
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.village.rank_set", Villages.title(source.getLevel(), bell)), true);
		return 1;
	}

	/** The village's own fair comes now, whatever the day and its rank: until it would close, or for an hour in the evening. */
	private static int villageFair(CommandSourceStack source, BlockPos bell) {
		Fair own = TownFairs.of(source.getLevel(), bell);
		Fair fair = own != null ? own : FairManager.INSTANCE.byId(FairTrade.MOD_ID + ":town");
		if (fair == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.village.no_fair"));
			return 0;
		}

		int came = HolidayFair.openNow(source.getLevel(), bell, fair);
		source.sendSuccess(() -> ServerText.tr("fairtrade.command.village.fair", came), true);
		return came;
	}

	/** Shows the player the title of the village once more. */
	private static int villageTitle(CommandSourceStack source, BlockPos bell) throws CommandSyntaxException {
		Arrivals.greet(source.getPlayerOrException(), source.getLevel(), bell);
		return 1;
	}

	/** Op tool for a bell whose owner is gone for good: frees it (laws stay), or removes its laws altogether. */
	private static int releaseBell(CommandSourceStack source, BlockPos bell, boolean clear) {
		ServerLevel level = source.getLevel();
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity)) {
			source.sendFailure(ServerText.tr("fairtrade.command.laws.no_bell", bell.getX(), bell.getY(), bell.getZ()));
			return 0;
		}

		VillageLaws laws = Laws.villageLaws(level, bell);
		if (laws == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.laws.no_laws"));
			return 0;
		}

		Laws.setVillageLaws(level, bell, clear ? null : new VillageLaws(laws.schedule(), Optional.empty(), ""));
		String key = clear ? "fairtrade.command.laws.cleared" : "fairtrade.command.laws.released";
		source.sendSuccess(() -> ServerText.tr(key, laws.ownerName().isEmpty() ? "-" : laws.ownerName()), true);
		return 1;
	}

	private static boolean isBell(CommandSourceStack source, BlockPos bell) {
		if (source.getLevel().getBlockEntity(bell) instanceof BellBlockEntity) {
			return true;
		}

		source.sendFailure(ServerText.tr("fairtrade.command.laws.no_bell", bell.getX(), bell.getY(), bell.getZ()));
		return false;
	}

	/**
	 * The bell a command names. A position with no bell is taken to mean the bell right by it: "~ ~ ~" of somebody on
	 * or beside a bell is the block they are in, not the bell.
	 */
	private static BlockPos namedBell(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
		BlockPos named = BlockPosArgument.getLoadedBlockPos(ctx, "bell");
		ServerLevel level = ctx.getSource().getLevel();
		BlockPos bell = BlockPos.betweenClosedStream(named.offset(-BELL_SLACK, -BELL_SLACK, -BELL_SLACK), named.offset(BELL_SLACK, BELL_SLACK, BELL_SLACK))
			.filter(pos -> level.getBlockEntity(pos) instanceof BellBlockEntity)
			.map(BlockPos::immutable)
			.min(Comparator.comparingDouble(pos -> pos.distSqr(named)))
			.orElse(named);
		if (!bell.equals(named)) {
			ctx.getSource().sendSuccess(() -> ServerText.tr("fairtrade.command.rally.bell", bell.getX(), bell.getY(), bell.getZ()), false);
		}

		return bell;
	}

	/** A rally command, run on one bell. */
	private interface BellCommand {
		int run(BlockPos bell) throws CommandSyntaxException;
	}

	/** The bell nearest where the command was given, within NEAR_BELL blocks. */
	static Optional<BlockPos> nearestBell(CommandSourceStack source) {
		return source.getLevel().getPoiManager()
			.findClosest(type -> type.is(PoiTypes.MEETING), BlockPos.containing(source.getPosition()), NEAR_BELL, PoiManager.Occupancy.ANY);
	}

	/** Runs the command on the bell nearest where it was given, saying which bell that is. */
	private static int nearBell(CommandSourceStack source, BellCommand command) throws CommandSyntaxException {
		Optional<BlockPos> bell = nearestBell(source);
		if (bell.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.command.rally.no_bell_near", NEAR_BELL));
			return 0;
		}

		BlockPos pos = bell.get();
		source.sendSuccess(() -> ServerText.tr("fairtrade.command.rally.bell", pos.getX(), pos.getY(), pos.getZ()), false);
		return command.run(pos);
	}

	/**
	 * Builds a rally to look at 6 blocks north of the player, every placard picture and children with flags in it, and
	 * starts it against the player. Refuses when something would be destroyed, unless forced.
	 */
	private static int rallyDemo(CommandSourceStack source, boolean force) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (!FairTradeContent.isRegistered() || !Union.enabled()) {
			source.sendFailure(ServerText.tr("fairtrade.command.rally.demo.off"));
			return 0;
		}

		BlockPos origin = player.blockPosition().north(6);
		int obstructions = RallyDemo.obstructions(source.getLevel(), origin);
		if (obstructions > 0 && !force) {
			source.sendFailure(ServerText.tr("fairtrade.command.rally.demo.occupied", obstructions, RallyDemo.RADIUS * 2 + 1));
			return 0;
		}

		if (!RallyDemo.build(source.getLevel(), origin, player)) {
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.rally.demo.built"), true);
		return 1;
	}

	/**
	 * Builds the singing fish's test zone north of the player: every fish, odd ones, villagers, cats and a protest.
	 * Refuses when something would be destroyed, unless forced.
	 */
	private static int fishDemo(CommandSourceStack source, boolean force) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		if (!FairTradeContent.isRegistered() || FairTradeContent.singingFish() == null) {
			source.sendFailure(ServerText.tr("fairtrade.demo.no_content"));
			return 0;
		}

		BlockPos origin = player.blockPosition().north(FishDemo.HALF_Z - 4);
		int obstructions = FishDemo.obstructions(source.getLevel(), origin);
		if (obstructions > 0 && !force) {
			source.sendFailure(ServerText.tr("fairtrade.command.fish_demo.occupied", obstructions, FishDemo.HALF_X * 2 + 1, FishDemo.HALF_Z * 2 + 1));
			return 0;
		}

		FishDemo.build(source.getLevel(), origin, player);
		source.sendSuccess(() -> ServerText.tr("fairtrade.command.fish_demo.built"), true);
		return 1;
	}

	/** /fairtrade fish protest: the villagers near the nearest singing fish come out against it now; "stop" ends it. */
	private static int fishProtest(CommandSourceStack source, boolean start) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		BlockPos fish = com.vvvlg.fairtrade.fish.SingingFish.nearest(source.getLevel(), player.blockPosition(), 48.0);
		if (fish == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.fish_protest.none"));
			return 0;
		}

		if (!start) {
			com.vvvlg.fairtrade.fish.FishProtest.end(source.getLevel(), fish, false);
			source.sendSuccess(() -> ServerText.tr("fairtrade.command.fish_protest.stopped"), true);
			return 1;
		}

		if (com.vvvlg.fairtrade.fish.FishProtest.on(source.getLevel(), fish)) {
			source.sendFailure(ServerText.tr("fairtrade.command.fish_protest.already"));
			return 0;
		}

		if (!com.vvvlg.fairtrade.fish.FishProtest.start(source.getLevel(), fish, player.getUUID(), true)) {
			source.sendFailure(ServerText.tr("fairtrade.command.fish_protest.nobody"));
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.fish_protest.started"), true);
		return 1;
	}

	/** /fairtrade fish stalefish: the nearest singing fish dries at once into the Stalefish, to try the chess without the wait. */
	private static int stalefish(CommandSourceStack source) throws CommandSyntaxException {
		ServerPlayer player = source.getPlayerOrException();
		BlockPos fish = com.vvvlg.fairtrade.fish.SingingFish.nearest(source.getLevel(), player.blockPosition(), 48.0);
		if (fish == null || com.vvvlg.fairtrade.content.FairTradeContent.stalefish() == null) {
			source.sendFailure(ServerText.tr("fairtrade.command.fish_protest.none"));
			return 0;
		}

		com.vvvlg.fairtrade.fish.Stalefish.turn(source.getLevel(), fish, source.getLevel().getBlockState(fish));
		source.sendSuccess(() -> ServerText.tr("fairtrade.command.stalefish.done"), true);
		return 1;
	}

	private static int rallyStatus(CommandSourceStack source, BlockPos bell) {
		if (!isBell(source, bell)) {
			return 0;
		}

		List<Component> lines = Union.report(source.getLevel(), bell);
		if (lines.isEmpty()) {
			source.sendSuccess(() -> ServerText.tr("fairtrade.union.report.none"), false);
		} else {
			lines.forEach(line -> source.sendSuccess(() -> line, false));
		}

		return lines.size();
	}

	/** Why the breakout or the golem's warning doesn't happen, or what they do now. */
	private static int rallyDebug(CommandSourceStack source, BlockPos bell) {
		if (!isBell(source, bell)) {
			return 0;
		}

		List<Component> lines = Union.debug(source.getLevel(), bell);
		lines.forEach(line -> source.sendSuccess(() -> line, false));
		return lines.size();
	}

	private static int rallyStart(CommandSourceStack source, BlockPos bell, ServerPlayer player) {
		if (!isBell(source, bell) || !Union.start(source.getLevel(), bell, player)) {
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.rally.started", player.getDisplayName()), true);
		return 1;
	}

	private static int rallyPetition(CommandSourceStack source, BlockPos bell, ServerPlayer player) {
		if (!isBell(source, bell)) {
			return 0;
		}

		if (!Petitions.enabled()) {
			source.sendFailure(ServerText.tr("fairtrade.command.rally.petition.off"));
			return 0;
		}

		if (!Union.petition(source.getLevel(), bell, player)) {
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.rally.petition.handed", player.getDisplayName()), true);
		return 1;
	}

	private static int rallyThanks(CommandSourceStack source, BlockPos bell, ServerPlayer player) {
		if (!isBell(source, bell) || !Union.startThanks(source.getLevel(), bell, player)) {
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.rally.thanks", player.getDisplayName()), true);
		return 1;
	}

	private static int rallyStop(CommandSourceStack source, BlockPos bell) {
		if (!isBell(source, bell)) {
			return 0;
		}

		if (!Union.stop(source.getLevel(), bell)) {
			source.sendFailure(ServerText.tr("fairtrade.command.rally.none"));
			return 0;
		}

		return 1;
	}

	private static int rallyForgive(CommandSourceStack source, BlockPos bell, ServerPlayer player) {
		if (!isBell(source, bell)) {
			return 0;
		}

		if (!Union.forgive(source.getLevel(), bell, player.getUUID())) {
			source.sendFailure(ServerText.tr("fairtrade.command.rally.nothing", player.getDisplayName()));
			return 0;
		}

		source.sendSuccess(() -> ServerText.tr("fairtrade.command.rally.forgiven", player.getDisplayName()), true);
		return 1;
	}

	private static int inspectLookTarget(CommandSourceStack source) {
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendFailure(ServerText.tr("fairtrade.inspect.player_only"));
			return 0;
		}

		return send(source, InspectService.inspectLookTarget(player));
	}

	private static int send(CommandSourceStack source, InspectService.Result result) {
		if (!result.success()) {
			result.lines().forEach(source::sendFailure);
			return 0;
		}

		for (Component line : result.lines()) {
			source.sendSuccess(() -> line, false);
		}

		return 1;
	}
}
