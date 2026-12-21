package com.vvvlg.fairtrade;

import com.mojang.brigadier.CommandDispatcher;
import com.vvvlg.fairtrade.blueprint.BlueprintBuilder;
import com.vvvlg.fairtrade.blueprint.BlueprintSelection;
import com.vvvlg.fairtrade.blueprint.SharedGhosts;
import com.vvvlg.fairtrade.calendar.BellSignal;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.content.TabletSheets;
import com.vvvlg.fairtrade.holiday.HolidayGarlands;
import com.vvvlg.fairtrade.holiday.HolidayGifts;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.command.FairTradeCommand;
import com.vvvlg.fairtrade.content.BusyPlayers;
import com.vvvlg.fairtrade.content.LedgerActions;
import com.vvvlg.fairtrade.content.ShopHighlights;
import com.vvvlg.fairtrade.content.Showcases;
import com.vvvlg.fairtrade.contract.ContractActions;
import com.vvvlg.fairtrade.crafting.WorkRoutine;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.jobsite.LedgerBinding;
import com.vvvlg.fairtrade.laws.BellLocks;
import com.vvvlg.fairtrade.laws.LawActions;
import com.vvvlg.fairtrade.laws.Ownership;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.market.BoardSignal;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.tips.Tips;
import com.vvvlg.fairtrade.trader.Competition;
import com.vvvlg.fairtrade.trust.ElderSlate;
import com.vvvlg.fairtrade.trust.ElderCall;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.repair.Repairs;
import com.vvvlg.fairtrade.trust.Greetings;
import com.vvvlg.fairtrade.trust.Perks;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Petitions;
import com.vvvlg.fairtrade.union.ThanksGift;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionTablet;
import com.vvvlg.fairtrade.village.Arrivals;
import com.vvvlg.fairtrade.village.RankFeast;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

import org.jspecify.annotations.Nullable;

/**
 * The game events the mod reacts to. Each mod loader's part of the mod calls these from its own events, so the
 * order and the rules are the same on every loader.
 */
public final class GameEvents {
	private GameEvents() {
	}

	/**
	 * A player right-clicks a block, on either side, before the block reacts.
	 *
	 * @return PASS to let the game go on, anything else to stop it there
	 */
	public static InteractionResult useBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		// First: a corner picked with a stick may be a bell or a workstation.
		InteractionResult result = BlueprintSelection.onUseBlock(player, level, hand, hit);
		if (result == InteractionResult.PASS) {
			result = Villages.onUseBlock(player, level, hand, hit);
		}

		if (result == InteractionResult.PASS) {
			result = LawActions.onUseBlock(player, level, hand, hit);
		}

		if (result == InteractionResult.PASS) {
			result = Union.onUseBlock(player, level, hand, hit);
		}

		if (result == InteractionResult.PASS) {
			result = LedgerActions.onUseBlock(player, level, hand, hit);
		}

		return result != InteractionResult.PASS ? result : WorkRoutine.onUseBlock(player, level, hand, hit);
	}

	/**
	 * A player right-clicks an entity, on either side, before the entity reacts (a villager opens its trades).
	 *
	 * @return PASS to let the game go on, anything else to stop it there
	 */
	public static InteractionResult useEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		return TabletSheets.withTop(player, hand, () -> useEntityWith(player, level, hand, entity, hit));
	}

	private static InteractionResult useEntityWith(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		InteractionResult result = Orders.onUseEntity(player, level, hand, entity, hit);
		if (result == InteractionResult.PASS) {
			result = Repairs.onUseEntity(player, level, hand, entity, hit);
		}

		if (result == InteractionResult.PASS) {
			result = LedgerActions.onUseEntity(player, level, hand, entity, hit);
		}

		if (result == InteractionResult.PASS) {
			result = ContractActions.onUseEntity(player, level, hand, entity, hit);
		}

		if (result == InteractionResult.PASS) {
			result = Tips.onUseEntity(player, level, hand, entity, hit);
		}

		if (result == InteractionResult.PASS) {
			result = ElderSlate.onUseEntity(player, level, hand, entity, hit);
		}

		return result != InteractionResult.PASS ? result : LawActions.onUseEntity(player, level, hand, entity, hit);
	}

	/**
	 * A player right-clicks with an item in the air, on either side.
	 *
	 * @return PASS to let the game go on, anything else to stop it there
	 */
	public static InteractionResult useItem(Player player, Level level, InteractionHand hand) {
		InteractionResult result = LedgerActions.onUseItem(player, level, hand);
		if (result == InteractionResult.PASS) {
			result = TabletSheets.onUseItem(player, level, hand, () -> usePaper(player, level, hand));
		}

		if (result == InteractionResult.PASS) {
			result = usePaper(player, level, hand);
		}

		if (result == InteractionResult.PASS) {
			result = ThanksGift.onUseItem(player, level, hand);
		}

		if (result == InteractionResult.PASS) {
			result = HolidayGifts.onUseItem(player, level, hand);
		}

		if (result == InteractionResult.PASS) {
			result = com.vvvlg.fairtrade.fish.SongSheet.onUseItem(player, level, hand);
		}

		return result != InteractionResult.PASS ? result : UnionTablet.onUseItem(player, level, hand);
	}

	/** A right-click in the air with a paper that opens: a petition or a ticket. */
	private static InteractionResult usePaper(Player player, Level level, InteractionHand hand) {
		InteractionResult result = Petitions.onUseItem(player, level, hand);
		if (result == InteractionResult.PASS) {
			result = Orders.onUseItem(player, level, hand);
		}

		return result != InteractionResult.PASS ? result : Repairs.onUseItem(player, level, hand);
	}

	/** A player is about to break a block; false stops it. */
	public static boolean mayBreak(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
		return LawActions.canBreak(level, player, pos, state, blockEntity);
	}

	/** A player broke a block (on NeoForge just before it goes, on Fabric just after). */
	public static void broken(Level level, Player player, BlockPos pos, BlockState state) {
		if (level instanceof ServerLevel serverLevel) {
			Union.onBlockBroken(player, serverLevel, pos, state);
			JobSites.forget(serverLevel, pos);
		}
	}

	/** A living entity died, or a mob turned into another (a villager into a witch or a zombie villager). */
	public static void gone(Entity entity) {
		VillageTrust.gone(entity);
		Elders.gone(entity);
		Union.gone(entity);
		Orders.gone(entity);
		Repairs.gone(entity);
		JobSites.release(entity);
	}

	public static void playerJoined(MinecraftServer server, Player player) {
		Ownership.seen(server, player.getUUID());
		if (player instanceof ServerPlayer serverPlayer) {
			SharedGhosts.joined(serverPlayer);
			Holidays.joined(serverPlayer);
		}
	}

	public static void playerLeft(MinecraftServer server, Player player) {
		HolidayGarlands.playerLeft(player.getUUID());
		BusyPlayers.left(player.getUUID());
		Ownership.seen(server, player.getUUID());
		SharedGhosts.left(server, player.getUUID());
		BlueprintSelection.left(player.getUUID());
		Arrivals.left(player.getUUID());
		if (player instanceof ServerPlayer serverPlayer) {
			Speech.forget(serverPlayer);
		}
	}

	/** The end of every server tick. */
	public static void serverTick(MinecraftServer server) {
		Days.tick(server);
		ShopHighlights.tick(server);
		BlueprintBuilder.tick(server);
		SharedGhosts.tick(server);
		Perks.tick(server);
		UnionTablet.serverTick(server);
		Holidays.serverTick(server);
		HolidayGarlands.serverTick(server);
		BusyPlayers.tick(server);
		Arrivals.serverTick(server);
		RankFeast.serverTick(server);
		com.vvvlg.fairtrade.fish.Stalefish.serverTick(server);
		if (server.getTickCount() % 6000 == 0) {
			// Every five minutes: unions, trust and names left where a bell is gone for good.
			Union.forgetLostBells(server);
			VillageTrust.forgetLostBells(server);
			Elders.forgetLostBells(server);
			Villages.forgetLostBells(server);
		}
		Speech.tick(server);
		ModProfiler.onTick(server);
	}

	public static void serverStopped(MinecraftServer server) {
		ShopRegistry.INSTANCE.clear();
		LedgerCatalog.invalidate();
		ShopHighlights.clear();
		LedgerBinding.clear();
		SharedGhosts.clear();
		BlueprintSelection.clear();
		BlueprintBuilder.clear();
		Union.clear();
		com.vvvlg.fairtrade.fish.FishProtest.clear();
		com.vvvlg.fairtrade.fish.Stalefish.clear();
		com.vvvlg.fairtrade.fish.SingingFish.clear();
		VillageTrust.clear();
		Elders.clear();
		ElderCall.clear();
		Greetings.clear();
		Holidays.clear();
		HolidayGarlands.clear();
		BusyPlayers.clear();
		Arrivals.clear();
		Ranks.clear();
		RankFeast.clear();
		Perks.clear();
		Repairs.clear();
		BellLocks.clear();
		Speech.clear();
		Competition.clear();
		Showcases.clear();
		BoardSignal.clear();
		BellSignal.clear();
		WorkRoutine.clear();
		Days.clear();
	}

	public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context, Commands.CommandSelection selection) {
		FairTradeCommand.register(dispatcher, context, selection);
	}
}
