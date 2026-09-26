package com.vvvlg.fairtrade.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.StateResolver;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderFacts;
import com.vvvlg.fairtrade.shop.ShopEvaluation;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.TraderInspector;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/** /fairtrade inspect [target], /fairtrade reload, /fairtrade debug village [radius]. */
public final class FairTradeCommand {
	private static final double LOOK_RANGE = 8.0;

	private FairTradeCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection) {
		dispatcher.register(Commands.literal(FairTrade.MOD_ID)
			.then(Commands.literal("inspect")
				.requires(FairTradeCommand::canInspect)
				.executes(ctx -> inspectLookTarget(ctx.getSource()))
				.then(Commands.argument("target", EntityArgument.entity())
					.executes(ctx -> inspectEntity(ctx.getSource(), EntityArgument.getEntity(ctx, "target")))))
			.then(Commands.literal("reload")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(ctx -> reload(ctx.getSource())))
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

	private static int inspectLookTarget(CommandSourceStack source) {
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			source.sendFailure(ServerText.tr("fairtrade.inspect.player_only"));
			return 0;
		}

		HitResult blockHit = player.pick(LOOK_RANGE, 1.0F, false);
		Entity entity = lookedAtEntity(player, blockHit);
		if (entity != null) {
			return inspectEntity(source, entity);
		}

		if (blockHit instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
			return inspectBlock(source, source.getLevel(), hit.getBlockPos());
		}

		source.sendFailure(ServerText.tr("fairtrade.inspect.nothing", (int) LOOK_RANGE));
		return 0;
	}

	private static @Nullable Entity lookedAtEntity(ServerPlayer player, HitResult blockHit) {
		Vec3 eye = player.getEyePosition();
		Vec3 view = player.getViewVector(1.0F);
		Vec3 end = eye.add(view.scale(LOOK_RANGE));
		double maxDistanceSqr = blockHit.getType() == HitResult.Type.MISS
			? LOOK_RANGE * LOOK_RANGE
			: eye.distanceToSqr(blockHit.getLocation());
		AABB searchBox = player.getBoundingBox().expandTowards(view.scale(LOOK_RANGE)).inflate(1.0);
		EntityHitResult hit = ProjectileUtil.getEntityHitResult(
			player, eye, end, searchBox, entity -> entity instanceof AbstractVillager && !entity.isSpectator(), maxDistanceSqr
		);
		return hit == null ? null : hit.getEntity();
	}

	private static int inspectEntity(CommandSourceStack source, Entity entity) {
		FairTradeConfig config = ConfigManager.get();
		if (entity instanceof Villager villager && villager.level() instanceof ServerLevel level) {
			return inspectVillager(source, villager, level, config);
		}

		if (entity instanceof WanderingTrader trader) {
			InspectReport report = new InspectReport().header(trader.getDisplayName());
			if (!config.pricing.affectWanderingTrader) {
				report.line(ServerText.tr("fairtrade.inspect.wanderer_ignored").withStyle(ChatFormatting.GRAY));
			} else {
				TraderFacts facts = TraderInspector.inspectWanderer(trader, config);
				report.state(StateResolver.resolve(facts, config.pricingSettings())).wandererFacts(facts, config);
			}

			send(source, report);
			return 1;
		}

		source.sendFailure(ServerText.tr("fairtrade.inspect.not_trader"));
		return 0;
	}

	private static int inspectVillager(CommandSourceStack source, Villager villager, ServerLevel level, FairTradeConfig config) {
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		Component title = Component.empty().append(villager.getDisplayName()).append(", ").append(profession.value().name());
		InspectReport report = new InspectReport().header(title);

		if (villager.isBaby() || profession.is(VillagerProfession.NONE) || profession.is(VillagerProfession.NITWIT)) {
			report.line(ServerText.tr("fairtrade.inspect.does_not_trade").withStyle(ChatFormatting.GRAY));
			send(source, report);
			return 1;
		}

		TraderInspector.Inspection inspection = TraderInspector.inspect(villager, level, config, true);
		TraderAssessment assessment = StateResolver.resolve(inspection.facts(), config.pricingSettings());
		report.state(assessment).facts(inspection, config);
		if (inspection.shop() != null) {
			report.shop(inspection.shop());
		}

		send(source, report);
		return 1;
	}

	private static int inspectBlock(CommandSourceStack source, ServerLevel level, BlockPos pos) {
		Optional<Holder<PoiType>> poiType = level.getPoiManager().getType(pos);
		if (poiType.isEmpty() || !poiType.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE)) {
			source.sendFailure(ServerText.tr("fairtrade.inspect.not_workstation"));
			return 0;
		}

		Villager owner = Workstations.findOwner(level, pos);
		Optional<Holder<VillagerProfession>> profession = owner != null
			? Optional.of(owner.getVillagerData().profession())
			: Workstations.professionFor(poiType.get());
		if (profession.isEmpty()) {
			source.sendFailure(ServerText.tr("fairtrade.inspect.not_workstation"));
			return 0;
		}

		Component title = Component.empty().append(level.getBlockState(pos).getBlock().getName()).append(", ").append(profession.get().value().name());
		InspectReport report = new InspectReport().header(title);
		ShopEvaluation shop = ShopRegistry.INSTANCE.get(level, pos, profession.get(), true);
		if (owner != null) {
			FairTradeConfig config = ConfigManager.get();
			TraderAssessment assessment = StateResolver.resolve(TraderInspector.inspect(owner, level, config, false).facts(), config.pricingSettings());
			report.line(ServerText.tr("fairtrade.inspect.owner", owner.getDisplayName(), InspectReport.stateName(assessment.primary())));
		} else {
			report.line(ServerText.tr("fairtrade.inspect.no_owner").withStyle(ChatFormatting.GRAY));
		}

		report.shop(shop);
		send(source, report);
		return 1;
	}

	private static void send(CommandSourceStack source, InspectReport report) {
		for (Component line : report.lines()) {
			source.sendSuccess(() -> line, false);
		}
	}
}
