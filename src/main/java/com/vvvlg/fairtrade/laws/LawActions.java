package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.core.OwnershipMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.network.CouncilPayload;
import com.vvvlg.fairtrade.network.ElderAskPayload;
import com.vvvlg.fairtrade.network.LawsScreenPayload;
import com.vvvlg.fairtrade.network.SaveLawsPayload;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.ElderCall;
import com.vvvlg.fairtrade.trust.ElderSlate;
import com.vvvlg.fairtrade.trust.Elders;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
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

	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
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
	public static InteractionResult onUseEntity(Player player, Level level, InteractionHand hand, Entity entity, @Nullable EntityHitResult hit) {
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
		if (!config.laws.enabled || !Platform.INSTANCE.canSend(player, LawsScreenPayload.TYPE)) {
			return false;
		}

		VillageLaws laws = Ownership.current(player.level(), bell);
		WorkSchedule schedule = laws != null ? laws.schedule() : WorkSchedule.VANILLA;
		String locked = Ownership.lockedReason(player, player.level(), bell, laws).getString();
		// The elder's buttons: its slate while it is about; calling it to a free bell it has to hand over.
		boolean slate = Elders.loaded(player.level(), bell) != null;
		boolean call = (laws == null || !laws.isOwned()) && Ownership.mayClaim(player, player.level(), bell) == OwnershipMath.Verdict.NEEDS_ELDER;
		Platform.INSTANCE.send(player, new LawsScreenPayload(
			bell,
			-1,
			Component.translatable("fairtrade.laws.bell_title"),
			schedule,
			schedule,
			(laws != null ? Laws.Source.VILLAGE : Laws.Source.DEFAULT).ordinal(),
			rights(player, laws, Ownership.canEdit(player, laws) && locked.isEmpty(), laws != null && laws.isOwned() ? laws.ownerName() : "", locked, slate, call),
			LawsScreenPayload.Fatigue.NONE,
			config.laws.fatigue(),
			// A bell without laws gets the calendar when they are saved.
			laws == null || laws.calendar()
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

		if (!Platform.INSTANCE.canSend(player, LawsScreenPayload.TYPE)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.needs_client_mod"));
			return;
		}

		ServerLevel level = player.level();
		Laws.Governing governing = Laws.governing(villager, level);
		VillageLaws village = governing.bell() != null ? Ownership.current(level, governing.bell()) : null;
		FatigueState fatigue = Laws.fatigue(villager);
		Platform.INSTANCE.send(player, new LawsScreenPayload(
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
			config.laws.fatigue(),
			village != null && village.calendar()
		));
	}

	/**
	 * @param ruler  who decides here, for the screen: the bell's owner, or for a villager of a village without one,
	 *               whoever set its schedule
	 */
	private static LawsScreenPayload.Rights rights(ServerPlayer player, @Nullable VillageLaws laws, boolean canEdit, String ruler) {
		return rights(player, laws, canEdit, ruler, "", false, false);
	}

	/** @param locked  why the player may not take this free bell, shown instead of who keeps it; empty for none */
	private static LawsScreenPayload.Rights rights(ServerPlayer player, @Nullable VillageLaws laws, boolean canEdit, String ruler, String locked,
		boolean slate, boolean call) {
		return new LawsScreenPayload.Rights(
			ruler,
			laws != null ? laws.council().stream().map(VillageLaws.Member::name).toList() : List.of(),
			canEdit,
			Ownership.canManage(player, laws),
			Ownership.isSolo(player.level().getServer()),
			locked,
			slate,
			call
		);
	}

	/** The bell screen's elder buttons: show the elder's slate, or call the elder to hand a free bell over. */
	public static void elder(ServerPlayer player, ElderAskPayload payload) {
		BlockPos bell = payload.bell();
		if (!ConfigManager.get().laws.enabled || player.isSpectator() || !nearBell(player, bell)) {
			return;
		}

		switch (payload.elderAction()) {
			case SLATE -> {
				Villager elder = Elders.loaded(player.level(), bell);
				if (elder != null) {
					ElderSlate.open(player, player.level(), elder);
				} else {
					player.sendOverlayMessage(ServerText.tr("fairtrade.elder.call.far").withStyle(ChatFormatting.RED));
				}
			}
			case CALL -> ElderCall.call(player, bell);
		}
	}

	/**
	 * The elder, called to a free bell, hands it to the player who asked: theirs now, the laws as they stood. The same
	 * rules as saving the laws of a free bell.
	 */
	public static void handBell(ServerPlayer player, BlockPos bell) {
		ServerLevel level = player.level();
		VillageLaws old = Ownership.current(level, bell);
		if (!ConfigManager.get().laws.enabled || !(level.getBlockEntity(bell) instanceof BellBlockEntity) || old != null && old.isOwned()) {
			return;
		}

		if (!player.mayInteract(level, bell)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.cannot_claim").withStyle(ChatFormatting.RED));
			return;
		}

		Component locked = Ownership.lockedReason(player, level, bell, old);
		if (!locked.getString().isEmpty()) {
			player.sendOverlayMessage(locked.copy().withStyle(ChatFormatting.RED));
			return;
		}

		Laws.setVillageLaws(level, bell, new VillageLaws(old != null ? old.schedule() : WorkSchedule.VANILLA, Optional.of(player.getUUID()),
			player.getScoreboardName(), old != null ? old.council() : List.of(), old == null || old.calendar()));
		FairTrade.debug("The elder handed the bell at {} to {}", bell, player.getScoreboardName());
		claimed(level, bell, player);
	}

	/** The bell is the player's now: they are told, and the village hands it over. */
	private static void claimed(ServerLevel level, BlockPos bell, ServerPlayer player) {
		// In a world of one there is nobody to own the bell against.
		if (!Ownership.isSolo(level.getServer())) {
			player.sendSystemMessage(ServerText.tr("fairtrade.laws.claimed").withStyle(ChatFormatting.GREEN));
		}

		handOver(level, bell, player);
		// The elder handed it over: a title says so, for whoever got it.
		if (ConfigManager.get().ownership.enabled && Elders.loaded(level, bell) != null) {
			player.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 20));
			player.connection.send(new ClientboundSetSubtitleTextPacket(ServerText.tr("fairtrade.laws.handed_subtitle").withStyle(ChatFormatting.GRAY)));
			player.connection.send(new ClientboundSetTitleTextPacket(ServerText.tr("fairtrade.laws.handed_title").withStyle(ChatFormatting.GOLD)));
		}
	}

	public static void save(ServerPlayer player, SaveLawsPayload payload) {
		if (!ConfigManager.get().laws.enabled) {
			return;
		}

		if (!acceptsSchedule(payload.reset(), payload.entityId(), payload.schedule().isValid())) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.no_work").withStyle(ChatFormatting.RED));
			return;
		}

		if (payload.entityId() < 0) {
			saveBell(player, payload.bell(), payload.schedule(), payload.calendar());
		} else if (player.level().getEntity(payload.entityId()) instanceof Villager villager) {
			saveVillager(player, villager, payload);
		}
	}

	/**
	 * Whether a saved schedule goes through: a real one (with work hours), or for a villager (entityId 0 or more) its
	 * way back to the village's laws. A bell has no way back: its schedule is always the one saved.
	 */
	static boolean acceptsSchedule(boolean reset, int entityId, boolean valid) {
		return valid || reset && entityId >= 0;
	}

	/** The player is at a bell: within reach first, so a far position from a client never loads (or generates) the world there. */
	private static boolean nearBell(ServerPlayer player, BlockPos bell) {
		return player.distanceToSqr(Vec3.atCenterOf(bell)) <= REACH * REACH && player.level().getBlockEntity(bell) instanceof BellBlockEntity;
	}

	private static void saveBell(ServerPlayer player, BlockPos bell, WorkSchedule schedule, boolean calendar) {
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
		if (claims && !player.mayInteract(level, bell)) {
			// Taking a free bell is taking the village: not where the player may not touch the world (spawn protection,
			// someone's claim that hooks this check).
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.cannot_claim").withStyle(ChatFormatting.RED));
			return;
		}

		// A village is not taken: its trust is earned, and its elder hands the bell over.
		Component locked = claims ? Ownership.lockedReason(player, level, bell, old) : Component.empty();
		if (!locked.getString().isEmpty()) {
			player.sendOverlayMessage(locked.copy().withStyle(ChatFormatting.RED));
			return;
		}

		VillageLaws laws = claims
			? new VillageLaws(schedule, Optional.of(player.getUUID()), player.getScoreboardName(), old != null ? old.council() : List.of(), calendar)
			: old.withSchedule(schedule).withCalendar(calendar);
		Laws.setVillageLaws(level, bell, laws);
		FairTradeAdvancements.award(player, FairTradeAdvancements.BELL_LAW);
		if (schedule.breakHours() > 0) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.LUNCH_BREAK);
		}

		FairTrade.debug("{} set the laws of the bell at {}: {}", player.getScoreboardName(), bell, schedule);
		level.playSound(null, bell, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 1.0F, 1.0F);
		if (claims) {
			claimed(level, bell, player);
		}

		player.sendOverlayMessage(ServerText.tr("fairtrade.laws.saved").withStyle(ChatFormatting.GREEN));
	}

	/**
	 * The village hands its bell to the player: its elder nods at them, the bell rings, the village is glad, and the
	 * players about it are told who keeps its laws now. No words spoken.
	 */
	private static void handOver(ServerLevel level, BlockPos bell, ServerPlayer player) {
		if (!ConfigManager.get().ownership.enabled) {
			return;
		}

		Villager elder = Elders.loaded(level, bell);
		if (elder != null) {
			elder.getLookControl().setLookAt(player);
			elder.makeSound(SoundEvents.VILLAGER_YES);
			// "From the hands of its elder": a bell nobody hands over, a founder's, is not that.
			FairTradeAdvancements.award(player, FairTradeAdvancements.BELL_GIVEN);
		}

		level.playSound(null, bell, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 1.0F, 1.0F);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, bell.getX() + 0.5, bell.getY() + 1.0, bell.getZ() + 0.5, 16, 0.8, 0.5, 0.8, 0.0);
		if (Ownership.isSolo(level.getServer())) {
			return;
		}

		Component line = ServerText.tr("fairtrade.laws.keeps_laws", player.getDisplayName(), bell.getX(), bell.getZ()).withStyle(ChatFormatting.GOLD);
		for (ServerPlayer other : level.players()) {
			if (other != player && other.blockPosition().closerThan(bell, 48.0)) {
				other.sendSystemMessage(line);
			}
		}
	}

	private static void saveVillager(ServerPlayer player, Villager villager, SaveLawsPayload payload) {
		if (!Laws.appliesTo(villager) || player.distanceTo(villager) > REACH
			|| !(FairTradeContent.isWorkSchedule(player.getMainHandItem()) || FairTradeContent.isWorkSchedule(player.getOffhandItem()))) {
			return;
		}

		if (!player.mayInteract(player.level(), villager.blockPosition())) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.protected_spot").withStyle(ChatFormatting.RED));
			return;
		}

		Laws.Governing governing = Laws.governing(villager, player.level());
		VillageLaws village = governing.bell() != null ? Ownership.current(player.level(), governing.bell()) : null;
		if (!Ownership.canSchedule(player, villager, village)) {
			player.sendOverlayMessage(ServerText.tr("fairtrade.laws.not_owner", Ownership.rulerName(village, villager)).withStyle(ChatFormatting.RED));
			return;
		}

		PersonalSchedule old = Laws.PERSONAL_SCHEDULE.get(villager);
		// The first setter stays the setter when someone they let in (council, operator) changes it later.
		PersonalSchedule personal = payload.reset() ? null : old != null && old.setBy().isPresent()
			? new PersonalSchedule(payload.schedule(), old.setBy(), old.setByName())
			: new PersonalSchedule(payload.schedule(), Optional.of(player.getUUID()), player.getScoreboardName());
		Laws.PERSONAL_SCHEDULE.set(villager, personal);
		if (!payload.reset() && payload.schedule().breakHours() > 0) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.LUNCH_BREAK);
		}

		FairTrade.debug("{} set the schedule of {}: {}", player.getScoreboardName(), villager, payload.reset() ? "village laws" : payload.schedule());
		player.sendOverlayMessage(ServerText.tr(payload.reset() ? "fairtrade.laws.follows_village" : "fairtrade.laws.saved_villager", villager.getDisplayName())
			.withStyle(ChatFormatting.GREEN));
	}

	public static void council(ServerPlayer player, CouncilPayload payload) {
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
				FairTradeAdvancements.award(player, FairTradeAdvancements.COUNCIL);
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

	/**
	 * Only the owner, the council and operators may break an owned bell, or the block it hangs on; a free bell anybody
	 * may. A kept block makes no way under others' blows already ({@link BellLocks}); this stops what breaks at once
	 * (creative mode, a client without the mod).
	 */
	public static boolean canBreak(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity) {
		if (!(player instanceof ServerPlayer serverPlayer)) {
			return true;
		}

		// A rally holds its bell, owned or not: breaking it would end the rally and with it what the village holds
		// against the player. Only operators may.
		BlockPos held = blockEntity instanceof BellBlockEntity ? pos : BellProtection.bellHeldBy(level, pos);
		if (held != null && BellProtection.rallying(level, held) && !Ownership.isOperator(serverPlayer)) {
			serverPlayer.sendOverlayMessage(ServerText.tr("fairtrade.laws.bell_rallying").withStyle(ChatFormatting.RED));
			return false;
		}

		if (!ConfigManager.get().laws.enabled) {
			return true;
		}

		if (!ConfigManager.get().laws.protectOwnedBells) {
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
