package com.vvvlg.fairtrade.jobsite;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.Workstations;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Sending a villager to a workstation with the ledger: Shift+right-click the workstation, then the villager. The
 * villager takes the job right away (an unemployed one gets the profession on the spot, so vanilla can't hand the
 * site on to a neighbour on the way) and stays bound to it: other villagers never take it, decoration or not.
 * Doing it again for a villager that works there already binds it, or frees it if it was bound.
 */
public final class LedgerBinding {
	/** A selected workstation waits this long for the villager: one minute. */
	private static final int SELECTION_TICKS = 20 * 60;

	private static final Map<UUID, Selection> SELECTIONS = new HashMap<>();

	private LedgerBinding() {
	}

	private record Selection(ResourceKey<Level> dimension, BlockPos pos, long until) {
	}

	public static void clear() {
		SELECTIONS.clear();
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.features.ledger && config.shops.ledgerBinding;
	}

	/** Shift+right-click on a workstation: it waits for a villager. */
	public static void select(ServerPlayer player, ServerLevel level, BlockPos pos) {
		if (!JobSiteRights.controls(player, level, pos)) {
			refuse(player, ServerText.tr("fairtrade.bind.not_yours", JobSiteRights.ruler(level, pos)));
			return;
		}

		SELECTIONS.put(player.getUUID(), new Selection(level.dimension(), pos.immutable(), level.getGameTime() + SELECTION_TICKS));
		player.sendOverlayMessage(ServerText.tr("fairtrade.bind.selected", level.getBlockState(pos).getBlock().getName()).withStyle(ChatFormatting.GREEN));
		level.sendParticles(player, ParticleTypes.HAPPY_VILLAGER, true, false, pos.getX() + 0.5, pos.getY() + 1.1, pos.getZ() + 0.5, 12, 0.35, 0.2, 0.35, 0.0);
		level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0F, 1.2F);
	}

	/** Shift+right-click on a villager: it goes to work at the selected workstation. */
	public static void bind(ServerPlayer player, Villager villager) {
		if (!(villager.level() instanceof ServerLevel level)) {
			return;
		}

		Selection selection = SELECTIONS.get(player.getUUID());
		if (selection == null || level.getGameTime() > selection.until() || !selection.dimension().equals(level.dimension())) {
			SELECTIONS.remove(player.getUUID());
			player.sendOverlayMessage(ServerText.tr("fairtrade.bind.select_first").withStyle(ChatFormatting.GRAY));
			return;
		}

		BlockPos pos = selection.pos();
		Component refusal = refusal(player, villager, level, pos);
		if (refusal != null) {
			refuse(player, refusal);
			return;
		}

		PoiManager poiManager = level.getPoiManager();
		Holder<PoiType> type = poiManager.getType(pos).orElseThrow();
		Component block = level.getBlockState(pos).getBlock().getName();
		GlobalPos site = GlobalPos.of(level.dimension(), pos);
		Optional<GlobalPos> current = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		if (current.isPresent() && current.get().equals(site)) {
			JobSite record = JobSites.get(level, pos);
			boolean wasBound = record != null && record.isBoundTo(villager.getUUID());
			JobSites.bind(level, pos, wasBound ? null : villager);
			SELECTIONS.remove(player.getUUID());
			player.sendSystemMessage(ServerText.tr(wasBound ? "fairtrade.bind.unbound" : "fairtrade.bind.bound_here", villager.getDisplayName(), block));
			return;
		}

		// Someone who never traded gives the place up, like when its workstation breaks.
		for (Villager occupant : occupants(level, site)) {
			if (occupant != villager) {
				leaveJob(occupant);
			}
		}

		leaveJob(villager);
		// Nobody around holds it any more: a ticket still out belongs to a villager that is gone (removed without
		// dying) and would keep the workstation taken for good.
		poiManager.release(pos);
		// Claimed first, so a villager that can't have it keeps its profession.
		if (poiManager.take(t -> true, (t, p) -> p.equals(pos), pos, 1).isEmpty()) {
			FairTrade.LOGGER.warn("Could not claim the workstation at {} for {}", pos, villager);
			refuse(player, ServerText.tr("fairtrade.bind.gone"));
			return;
		}

		Holder<VillagerProfession> profession = Workstations.professionFor(type).orElseThrow();
		if (!villager.getVillagerData().profession().value().heldJobSite().test(type)) {
			villager.setVillagerData(villager.getVillagerData().withProfession(profession));
			villager.refreshBrain(level);
		}

		villager.getBrain().setMemory(MemoryModuleType.JOB_SITE, site);
		level.debugSynchronizers().updatePoi(pos);
		JobSites.bind(level, pos, villager);
		SELECTIONS.remove(player.getUUID());
		// Same green sparkles as a villager that just got a job.
		level.broadcastEntityEvent(villager, (byte) 14);
		villager.makeSound(SoundEvents.VILLAGER_YES);
		player.sendSystemMessage(ServerText.tr("fairtrade.bind.done", villager.getDisplayName(), block));
		FairTrade.debug("{} sent {} to {}", player.getScoreboardName(), villager, pos);
	}

	/** Why this villager can't be sent to that workstation by this player, or null if it can. */
	private static @Nullable Component refusal(ServerPlayer player, Villager villager, ServerLevel level, BlockPos pos) {
		Optional<Holder<PoiType>> type = level.getPoiManager().getType(pos);
		if (type.isEmpty() || !type.get().is(PoiTypeTags.ACQUIRABLE_JOB_SITE) || Workstations.professionFor(type.get()).isEmpty()) {
			SELECTIONS.remove(player.getUUID());
			return ServerText.tr("fairtrade.bind.gone");
		}

		if (!player.mayInteract(level, pos) || !player.mayInteract(level, villager.blockPosition())) {
			return ServerText.tr("fairtrade.protected_spot");
		}

		Component name = villager.getDisplayName();
		Holder<VillagerProfession> profession = villager.getVillagerData().profession();
		if (villager.isBaby() || profession.is(VillagerProfession.NITWIT)) {
			return ServerText.tr("fairtrade.bind.cannot_work", name);
		}

		if (Contracts.employment(villager) != null) {
			return ServerText.tr("fairtrade.bind.hired", name);
		}

		if (Laws.fatigue(villager).collapsed()) {
			return ServerText.tr("fairtrade.bind.sick", name);
		}

		int radius = ConfigManager.get().shops.bindRadius;
		if (villager.position().distanceToSqr(Vec3.atCenterOf(pos)) > (double) radius * radius) {
			return ServerText.tr("fairtrade.bind.too_far", radius);
		}

		if (!JobSiteRights.controls(player, level, pos)) {
			return ServerText.tr("fairtrade.bind.not_yours", JobSiteRights.ruler(level, pos));
		}

		Optional<GlobalPos> current = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		GlobalPos site = GlobalPos.of(level.dimension(), pos);
		if (current.isPresent() && !current.get().equals(site)) {
			ServerLevel currentLevel = level.getServer().getLevel(current.get().dimension());
			if (currentLevel != null && !JobSiteRights.controls(player, currentLevel, current.get().pos())) {
				return ServerText.tr("fairtrade.bind.not_your_villager", JobSiteRights.ruler(currentLevel, current.get().pos()));
			}
		}

		boolean sameJob = profession.value().heldJobSite().test(type.get());
		if (!sameJob && !profession.is(VillagerProfession.NONE) && hasTraded(villager)) {
			return ServerText.tr("fairtrade.bind.other_trade", name);
		}

		for (Villager occupant : occupants(level, site)) {
			if (occupant != villager && hasTraded(occupant)) {
				return ServerText.tr("fairtrade.bind.taken", occupant.getDisplayName());
			}
		}

		return null;
	}

	/** A villager that traded keeps its profession for good (vanilla's rule for losing a workstation too). */
	private static boolean hasTraded(Villager villager) {
		return villager.getVillagerXp() > 0 || villager.getVillagerData().level() > 1;
	}

	/**
	 * Villagers that work at this workstation or are on their way to take it, however far they wandered: every
	 * loaded villager is asked, it happens once per use of the ledger.
	 */
	private static List<? extends Villager> occupants(ServerLevel level, GlobalPos site) {
		return level.getEntities(EntityTypes.VILLAGER, villager ->
			villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).map(site::equals).orElse(false)
				|| villager.getBrain().getMemory(MemoryModuleType.POTENTIAL_JOB_SITE).map(site::equals).orElse(false));
	}

	/** Gives the workstation back while the profession still matches it (releasePoi checks that), and forgets it. */
	private static void leaveJob(Villager villager) {
		villager.releasePoi(MemoryModuleType.JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
		villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
	}

	private static void refuse(ServerPlayer player, Component reason) {
		player.sendSystemMessage(reason.copy().withStyle(ChatFormatting.RED));
		player.level().playSound(null, player.blockPosition(), SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.6F, 1.0F);
	}

	/** For tests: the workstation the player selected, or null. */
	public static @Nullable BlockPos selected(ServerPlayer player) {
		Selection selection = SELECTIONS.get(player.getUUID());
		return selection != null ? selection.pos() : null;
	}
}
