package com.vvvlg.fairtrade.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.inspect.InspectService;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/** /fairtrade inspect [target], /fairtrade reload, /fairtrade demo, /fairtrade debug village [radius]. */
public final class FairTradeCommand {
	private FairTradeCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection) {
		dispatcher.register(Commands.literal(FairTrade.MOD_ID)
			.then(Commands.literal("inspect")
				.requires(FairTradeCommand::canInspect)
				.executes(ctx -> inspectLookTarget(ctx.getSource()))
				.then(Commands.argument("target", EntityArgument.entity())
					.executes(ctx -> send(ctx.getSource(), InspectService.inspectEntity(EntityArgument.getEntity(ctx, "target"))))))
			.then(Commands.literal("reload")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> reload(ctx.getSource())))
			.then(Commands.literal("demo")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> demo(ctx.getSource())))
			.then(Commands.literal("debug")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.literal("village")
					.executes(ctx -> VillageSurvey.run(ctx.getSource(), VillageSurvey.DEFAULT_RADIUS))
					.then(Commands.argument("radius", IntegerArgumentType.integer(16, 256))
						.executes(ctx -> VillageSurvey.run(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius")))))));
	}

	private static boolean canInspect(CommandSourceStack source) {
		return ConfigManager.get().commands.inspectForEveryone || Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source);
	}

	private static int reload(CommandSourceStack source) {
		boolean ok = ConfigManager.load();
		ServerText.load(ConfigManager.get().serverLanguage);
		ShopRegistry.INSTANCE.clear();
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

	/** Builds the showcase market so that the player stands on the plaza, 3 blocks south of the bell. */
	private static int demo(CommandSourceStack source) {
		if (!FairTradeContent.isRegistered()) {
			source.sendFailure(ServerText.tr("fairtrade.demo.no_content"));
			return 0;
		}

		BlockPos origin = BlockPos.containing(source.getPosition()).north(3);
		DemoBuilder.build(source.getLevel(), origin);
		source.sendSuccess(() -> ServerText.tr("fairtrade.demo.built"), true);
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
