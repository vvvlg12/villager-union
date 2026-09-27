package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.network.CouncilPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.List;
import java.util.Locale;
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
 * Every change arrives as a packet and is checked here: the block is a bell, the player is close, and allowed.
 */
public final class LawActions {
	/** Farther than this from the bell or villager, a change is ignored. */
	private static final double REACH = 8.0;

	private LawActions() {
	}

	/** The bell side needs no content, only a client with the mod. */
	public static void register() {
		UseBlockCallback.EVENT.register(LawActions::onUseBlock);
		PlayerBlockBreakEvents.BEFORE.register(LawActions::canBreak);
		ServerPlayNetworking.registerGlobalReceiver(SaveLawsPayload.TYPE, (payload, context) -> save(context.player(), payload));
		ServerPlayNetworking.registerGlobalReceiver(CouncilPayload.TYPE, (payload, context) -> council(context.player(), payload));
		Ownership.register();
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

		VillageLaws laws = Ownership.current(player.level(), bell);
		WorkSchedule schedule = laws != null ? laws.schedule() : WorkSchedule.VANILLA;
		ServerPlayNetworking.send(player, new LawsScreenPayload(
			bell,
			-1,
			Component.translatable("fairtrade.laws.bell_title"),
			schedule,
			schedule,
			(laws != null ? Laws.Source.VILLAGE : Laws.Source.DEFAULT).ordinal(),
			rights(player, laws, Ownership.canEdit(player, laws), laws != null && laws.isOwned() ? laws.ownerName() : ""),
			LawsScreenPayload.Fatigue.NONE,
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
		VillageLaws village = governing.bell() != null ? Ownership.current(level, governing.bell()) : null;
		FatigueState fatigue = Laws.fatigue(villager);
		ServerPlayNetworking.send(player, new LawsScreenPayload(
			governing.bell() != null ? governing.bell() : BlockPos.ZERO,
			villager.getId(),
			villager.getDisplayName(),
			governing.schedule(),
			village != null ? village.schedule() : WorkSchedule.VANILLA,
			governing.source().ordinal(),
			rights(player, village, Ownership.canSchedule(player, villager, village), Ownership.rulerName(village, villager)),
			new LawsScreenPayload.Fatigue(
				(int) Math.round(fatigue.value()),
				Laws.level(villager).ordinal(),
				(int) Math.ceil(fatigue.sickHoursLeft()),
				fatigue.collapsed() && Laws.hasCleric(villager, level, config.laws)
			),
			config.laws.fatigue()
		));
	}

	/**
	 * @param ruler  who decides here, for the screen: the bell's owner, or for a villager of a village without one,
	 *               whoever set its schedule
	 */
	private static LawsScreenPayload.Rights rights(ServerPlayer player, @Nullable VillageLaws laws, boolean canEdit, String ruler) {
		return new LawsScreenPayload.Rights(
			ruler,
			laws != null ? laws.council().stream().map(VillageLaws.Member::name).toList() : List.of(),
			canEdit,
			Ownership.canManage(player, laws),
			Ownership.isSolo(player.level().getServer())
		);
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

	private static boolean nearBell(ServerPlayer player, BlockPos bell) {
		return player.level().getBlockEntity(bell) instanceof BellBlockEntity && player.distanceToSqr(Vec3.atCenterOf(bell)) <= REACH * REACH;
	}

	private static void saveBell(ServerPlayer player, BlockPos bell, WorkSchedule schedule) {
		ServerLevel level = player.level();
		if (!nearBell(player, bell)) {
			return;
		}

		VillageLaws old = Ownership.current(level, bell);
		if (!Ownership.canEdit(player, old)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_owner", old.ownerName()).withStyle(ChatFormatting.RED));
			return;
		}

		boolean claims = old == null || !old.isOwned();
		VillageLaws laws = claims
			? new VillageLaws(schedule, Optional.of(player.getUUID()), player.getScoreboardName(), old != null ? old.council() : List.of())
			: old.withSchedule(schedule);
		Laws.setVillageLaws(level, bell, laws);
		FairTrade.debug("{} set the laws of the bell at {}: {}", player.getScoreboardName(), bell, schedule);
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.0F);
		// In a world of one there is nobody to own the bell against.
		if (claims && !Ownership.isSolo(level.getServer())) {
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
		VillageLaws village = governing.bell() != null ? Ownership.current(player.level(), governing.bell()) : null;
		if (!Ownership.canSchedule(player, villager, village)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_owner", Ownership.rulerName(village, villager)).withStyle(ChatFormatting.RED));
			return;
		}

		PersonalSchedule old = villager.getAttached(Laws.PERSONAL_SCHEDULE);
		// The first setter stays the setter when someone they let in (council, operator) changes it later.
		PersonalSchedule personal = payload.reset() ? null : old != null && old.setBy().isPresent()
			? new PersonalSchedule(payload.schedule(), old.setBy(), old.setByName())
			: new PersonalSchedule(payload.schedule(), Optional.of(player.getUUID()), player.getScoreboardName());
		villager.setAttached(Laws.PERSONAL_SCHEDULE, personal);
		FairTrade.debug("{} set the schedule of {}: {}", player.getScoreboardName(), villager, payload.reset() ? "village laws" : payload.schedule());
		player.sendOverlayMessage(ServerText.tr(payload.reset() ? "fairtrade.laws.follows_village" : "fairtrade.laws.saved_villager", villager.getDisplayName())
			.withStyle(ChatFormatting.GREEN));
	}

	private static void council(ServerPlayer player, CouncilPayload payload) {
		ServerLevel level = player.level();
		BlockPos bell = payload.bell();
		if (!ConfigManager.get().laws.enabled || !nearBell(player, bell)) {
			return;
		}

		VillageLaws laws = Ownership.current(level, bell);
		if (!Ownership.canManage(player, laws)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_owner", laws != null ? laws.ownerName() : "?").withStyle(ChatFormatting.RED));
			return;
		}

		VillageLaws updated = switch (payload.councilAction()) {
			case ADD -> {
				ServerPlayer target = level.getServer().getPlayerList().getPlayerByName(payload.name());
				if (target == null) {
					player.sendOverlayMessage(ServerText.tr("fairtrade.council.not_online", payload.name()).withStyle(ChatFormatting.RED));
					yield null;
				}

				if (laws.isOwner(target.getUUID()) || laws.isCouncil(target.getUUID())) {
					yield null;
				}

				if (laws.council().size() >= VillageLaws.MAX_COUNCIL) {
					player.sendOverlayMessage(ServerText.tr("fairtrade.council.full", VillageLaws.MAX_COUNCIL).withStyle(ChatFormatting.RED));
					yield null;
				}

				target.sendSystemMessage(ServerText.tr("fairtrade.council.joined", laws.ownerName()).withStyle(ChatFormatting.GREEN));
				yield laws.withCouncilMember(new VillageLaws.Member(target.getUUID(), target.getScoreboardName()));
			}
			case REMOVE -> laws.council().stream()
				.filter(member -> member.name().equalsIgnoreCase(payload.name()))
				.findFirst()
				.map(member -> laws.withoutCouncilMember(member.id()))
				.orElse(null);
			case TRANSFER -> {
				ServerPlayer target = level.getServer().getPlayerList().getPlayerByName(payload.name());
				if (target == null) {
					player.sendOverlayMessage(ServerText.tr("fairtrade.council.not_online", payload.name()).withStyle(ChatFormatting.RED));
					yield null;
				}

				if (laws.isOwner(target.getUUID())) {
					yield null;
				}

				target.sendSystemMessage(ServerText.tr("fairtrade.council.received", laws.ownerName()).withStyle(ChatFormatting.GREEN));
				yield laws.transferTo(new VillageLaws.Member(target.getUUID(), target.getScoreboardName()));
			}
			case RELEASE -> laws.released();
		};

		if (updated == null) {
			return;
		}

		Laws.setVillageLaws(level, bell, updated);
		FairTrade.debug("{} {} {} at the bell {}", player.getScoreboardName(), payload.councilAction(), payload.name(), bell);
		player.sendOverlayMessage(ServerText.tr("fairtrade.council.done." + payload.councilAction().name().toLowerCase(Locale.ROOT), payload.name())
			.withStyle(ChatFormatting.GREEN));
		if (payload.councilAction() != CouncilPayload.Action.RELEASE) {
			openBell(player, bell);
		}
	}

	/** Only the owner, the council and operators may break an owned bell, or the block it hangs on. */
	private static boolean canBreak(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
		if (!ConfigManager.get().laws.enabled || !ConfigManager.get().laws.protectOwnedBells || !(player instanceof ServerPlayer serverPlayer)) {
			return true;
		}

		BlockPos bell = blockEntity instanceof BellBlockEntity ? pos : BellProtection.ownedBellAround(level, pos);
		if (bell == null) {
			return true;
		}

		VillageLaws laws = Ownership.current(serverPlayer.level(), bell);
		if (Ownership.canEdit(serverPlayer, laws)) {
			return true;
		}

		serverPlayer.sendOverlayMessage(ServerText.tr("fairtrade.laws.bell_protected", laws.ownerName()).withStyle(ChatFormatting.RED));
		return false;
	}
}
