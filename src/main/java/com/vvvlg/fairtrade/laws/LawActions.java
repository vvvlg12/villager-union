package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.Optional;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The player's side of the laws: sneak and right-click a bell with an empty hand to set the village laws (the
 * first to save them owns the bell), right-click a villager with a work schedule to give it its own working day.
 */
public final class LawActions {
	/** Farther than this from the bell or villager, a save is ignored. */
	private static final double REACH = 8.0;

	private LawActions() {
	}

	/** The bell side needs no content, only a client with the mod. */
	public static void register() {
		UseBlockCallback.EVENT.register(LawActions::onUseBlock);
		PlayerBlockBreakEvents.BEFORE.register(LawActions::canBreak);
		ServerPlayNetworking.registerGlobalReceiver(SaveLawsPayload.TYPE, (payload, context) -> save(context.player(), payload));
	}

	/** Work schedules are content. */
	public static void registerItem() {
		UseEntityCallback.EVENT.register(LawActions::onUseEntity);
	}

	private static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !player.isSecondaryUseActive()
			|| !player.getMainHandItem().isEmpty() || !level.getBlockState(hit.getBlockPos()).is(Blocks.BELL)) {
			return InteractionResult.PASS;
		}

		if (!(player instanceof ServerPlayer serverPlayer)) {
			return InteractionResult.PASS;
		}

		return openBell(serverPlayer, hit.getBlockPos()) ? InteractionResult.SUCCESS : InteractionResult.PASS;
	}

	// Runs before Villager#mobInteract, so the trading screen doesn't open.
	private static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
		if (player.isSpectator() || !(entity instanceof Villager villager) || !FairTradeContent.isWorkSchedule(player.getItemInHand(hand))) {
			return InteractionResult.PASS;
		}

		if (player instanceof ServerPlayer serverPlayer) {
			openVillager(serverPlayer, villager);
		}

		return InteractionResult.SUCCESS;
	}

	/**
	 * @return false if the bell should just ring: laws are off or the client has no mod to show the screen
	 */
	public static boolean openBell(ServerPlayer player, BlockPos bell) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.laws.enabled || !ServerPlayNetworking.canSend(player, LawsScreenPayload.TYPE)) {
			return false;
		}

		VillageLaws laws = Laws.villageLaws(player.level(), bell);
		WorkSchedule schedule = laws != null ? laws.schedule() : WorkSchedule.VANILLA;
		ServerPlayNetworking.send(player, new LawsScreenPayload(
			bell,
			-1,
			Component.translatable("fairtrade.laws.bell_title"),
			schedule,
			schedule,
			(laws != null ? Laws.Source.VILLAGE : Laws.Source.DEFAULT).ordinal(),
			ownerName(laws),
			canEdit(player, laws),
			-1,
			FatigueMath.Level.RESTED.ordinal(),
			config.laws.fatigue()
		));
		return true;
	}

	public static void openVillager(ServerPlayer player, Villager villager) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.laws.enabled) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.disabled"));
			return;
		}

		if (!Laws.appliesTo(villager)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_a_worker", villager.getDisplayName()));
			return;
		}

		if (!ServerPlayNetworking.canSend(player, LawsScreenPayload.TYPE)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.needs_client_mod"));
			return;
		}

		ServerLevel level = player.level();
		Laws.Governing governing = Laws.governing(villager, level);
		FatigueState fatigue = Laws.fatigue(villager);
		ServerPlayNetworking.send(player, new LawsScreenPayload(
			governing.bell() != null ? governing.bell() : BlockPos.ZERO,
			villager.getId(),
			villager.getDisplayName(),
			governing.schedule(),
			governing.village() != null ? governing.village().schedule() : WorkSchedule.VANILLA,
			governing.source().ordinal(),
			ownerName(governing.village()),
			canEdit(player, governing.village()),
			(int) Math.round(fatigue.value()),
			Laws.level(villager).ordinal(),
			config.laws.fatigue()
		));
	}

	private static void save(ServerPlayer player, SaveLawsPayload payload) {
		if (!ConfigManager.get().laws.enabled) {
			return;
		}

		if (!payload.reset() && !payload.schedule().isValid()) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.invalid").withStyle(ChatFormatting.RED));
			return;
		}

		if (payload.entityId() < 0) {
			saveBell(player, payload.bell(), payload.schedule());
		} else if (player.level().getEntity(payload.entityId()) instanceof Villager villager) {
			saveVillager(player, villager, payload);
		}
	}

	private static void saveBell(ServerPlayer player, BlockPos bell, WorkSchedule schedule) {
		ServerLevel level = player.level();
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity) || player.distanceToSqr(Vec3.atCenterOf(bell)) > REACH * REACH) {
			return;
		}

		VillageLaws old = Laws.villageLaws(level, bell);
		if (!canEdit(player, old)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_owner", ownerName(old)).withStyle(ChatFormatting.RED));
			return;
		}

		boolean claims = old == null || old.owner().isEmpty();
		VillageLaws laws = claims
			? new VillageLaws(schedule, Optional.of(player.getUUID()), player.getScoreboardName())
			: new VillageLaws(schedule, old.owner(), old.ownerName());
		Laws.setVillageLaws(level, bell, laws);
		FairTrade.debug("{} set the laws of the bell at {}: {}", player.getScoreboardName(), bell, schedule);
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.0F);
		if (claims) {
			player.sendSystemMessage(ServerText.tr("fairtrade.laws.claimed").withStyle(ChatFormatting.GREEN));
		}

		player.sendOverlayMessage(ServerText.tr("fairtrade.laws.saved").withStyle(ChatFormatting.GREEN));
	}

	private static void saveVillager(ServerPlayer player, Villager villager, SaveLawsPayload payload) {
		if (!Laws.appliesTo(villager) || player.distanceTo(villager) > REACH
			|| !(FairTradeContent.isWorkSchedule(player.getMainHandItem()) || FairTradeContent.isWorkSchedule(player.getOffhandItem()))) {
			return;
		}

		Laws.Governing governing = Laws.governing(villager, player.level());
		if (!canEdit(player, governing.village())) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_owner", ownerName(governing.village())).withStyle(ChatFormatting.RED));
			return;
		}

		villager.setAttached(Laws.PERSONAL_SCHEDULE, payload.reset() ? null : payload.schedule());
		FairTrade.debug("{} set the schedule of {}: {}", player.getScoreboardName(), villager, payload.reset() ? "village laws" : payload.schedule());
		player.sendOverlayMessage(ServerText.tr(payload.reset() ? "fairtrade.laws.follows_village" : "fairtrade.laws.saved_villager", villager.getDisplayName())
			.withStyle(ChatFormatting.GREEN));
	}

	/** Anyone may set the laws of an unclaimed bell; a claimed one only its owner and operators. */
	public static boolean canEdit(ServerPlayer player, @Nullable VillageLaws laws) {
		return laws == null || laws.owner().isEmpty() || laws.isOwner(player.getUUID())
			|| player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	private static boolean canBreak(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
		if (!ConfigManager.get().laws.protectOwnedBells || !(player instanceof ServerPlayer serverPlayer) || !(blockEntity instanceof BellBlockEntity bell)) {
			return true;
		}

		VillageLaws laws = bell.getAttached(Laws.VILLAGE_LAWS);
		if (canEdit(serverPlayer, laws)) {
			return true;
		}

		serverPlayer.sendOverlayMessage(ServerText.tr("fairtrade.laws.bell_protected", ownerName(laws)).withStyle(ChatFormatting.RED));
		return false;
	}

	private static String ownerName(@Nullable VillageLaws laws) {
		return laws != null && laws.owner().isPresent() ? laws.ownerName() : "";
	}
}
