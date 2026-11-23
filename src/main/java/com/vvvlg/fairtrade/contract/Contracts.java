package com.vvvlg.fairtrade.contract;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.jobsite.JobSiteRights;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.Optional;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import org.jspecify.annotations.Nullable;

/**
 * Labor contracts: a hired villager gives up its job site, follows its employer (see {@link FollowEmployer}) and
 * the contract ends when it claims a new job site or the employer cancels it. The contract lives only in the
 * villager's data, so nothing about it can be duplicated: the item is just consumed on signing.
 */
public final class Contracts {
	/** Persistent, not synced: only the server needs it. Registered even without content so saved data survives. */
	public static final Attachment<Employment> EMPLOYMENT = Platform.INSTANCE.attachment(FairTrade.id("employment"), Employment.CODEC);

	private Contracts() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static @Nullable Employment employment(Villager villager) {
		return EMPLOYMENT.get(villager);
	}

	public static boolean isHired(Villager villager) {
		return EMPLOYMENT.has(villager);
	}

	/** A player right-clicked the villager with a contract. */
	public static void use(ServerPlayer player, Villager villager, ItemStack contract) {
		Employment employment = employment(villager);
		if (employment != null) {
			if (employment.employer().equals(player.getUUID())) {
				end(villager);
				player.sendOverlayMessage(ServerText.tr("fairtrade.contract.cancelled", villager.getDisplayName()));
				villager.makeSound(SoundEvents.VILLAGER_NO);
			} else {
				refuse(player, villager, ServerText.tr("fairtrade.contract.taken"));
			}

			return;
		}

		Component notYours = refusal(player, villager);
		if (notYours != null) {
			refuse(player, villager, notYours);
			return;
		}

		if (villager.isBaby()) {
			refuse(player, villager, ServerText.tr("fairtrade.contract.baby"));
			return;
		}

		if (villager.getVillagerData().profession().is(VillagerProfession.NITWIT)) {
			refuse(player, villager, ServerText.tr("fairtrade.contract.nitwit"));
			return;
		}

		if (villager.isSleeping() || villager.isTrading()) {
			refuse(player, villager, ServerText.tr("fairtrade.contract.busy"));
			return;
		}

		int bonus = ConfigManager.get().contract.bonusFor(villager.getVillagerData().level());
		if (!player.hasInfiniteMaterials()) {
			int emeralds = ContainerHelper.clearOrCountMatchingItems(player.getInventory(), stack -> stack.is(Items.EMERALD), Integer.MAX_VALUE, true);
			if (emeralds < bonus) {
				refuse(player, villager, ServerText.tr("fairtrade.contract.not_enough", bonus));
				return;
			}

			ContainerHelper.clearOrCountMatchingItems(player.getInventory(), stack -> stack.is(Items.EMERALD), bonus, false);
			contract.shrink(1);
		}

		hire(villager, player);
		FairTradeAdvancements.award(player, FairTradeAdvancements.HIRED_HAND);
		player.sendOverlayMessage(ServerText.tr("fairtrade.contract.signed", villager.getDisplayName(), bonus));
		if (ConfigManager.get().messages.tips) {
			player.sendSystemMessage(ServerText.tr("fairtrade.contract.how_it_works", villager.getDisplayName()).withStyle(ChatFormatting.GRAY));
		}
		villager.makeSound(SoundEvents.VILLAGER_YES);
		// Same green sparkles as a villager that just got a job.
		player.level().broadcastEntityEvent(villager, (byte) 14);
	}

	/**
	 * Why the player may not hire this villager away, as with the ledger (LedgerBinding): it works at a shop the player
	 * doesn't control, or, without a job, it stands in a village that isn't the player's; or the player may not touch
	 * the world where it stands (spawn protection). Null if it may.
	 */
	private static @Nullable Component refusal(ServerPlayer player, Villager villager) {
		ServerLevel level = player.level();
		if (!player.mayInteract(level, villager.blockPosition())) {
			return ServerText.tr("fairtrade.protected_spot");
		}

		Optional<GlobalPos> site = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		ServerLevel siteLevel = site.isPresent() ? level.getServer().getLevel(site.get().dimension()) : level;
		BlockPos pos = site.isPresent() ? site.get().pos() : villager.blockPosition();
		if (siteLevel != null && !JobSiteRights.controls(player, siteLevel, pos)) {
			return ServerText.tr("fairtrade.bind.not_your_villager", JobSiteRights.ruler(siteLevel, pos));
		}

		return null;
	}

	/**
	 * Signs the contract. The villager lets go of its job site right away (like vanilla does when it walks too far
	 * from it), so the old workstation is free for another villager and the hired one can take a new one.
	 */
	public static void hire(Villager villager, ServerPlayer employer) {
		Optional<GlobalPos> formerJobSite = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE);
		villager.releasePoi(MemoryModuleType.JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
		villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
		villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
		if (villager.isPassenger()) {
			villager.stopRiding();
		}

		ResourceKey<VillagerProfession> profession = villager.getVillagerData().profession().unwrapKey().orElse(VillagerProfession.NONE);
		EMPLOYMENT.set(villager, new Employment(employer.getUUID(), formerJobSite, profession, employer.level().getGameTime()));
		// A workstation the ledger bound it to is free for others now; it gets a new one near its employer.
		if (villager.level() instanceof ServerLevel level) {
			JobSites.unbind(level, villager.getUUID());
		}
		FairTrade.debug("{} hired {} (former job site {})", employer.getScoreboardName(), villager, formerJobSite);
	}

	public static void end(Villager villager) {
		EMPLOYMENT.remove(villager);
	}

	/** Ends the contract because the villager took a new job site, and tells the employer if they're online. */
	static void fulfil(Villager villager, ServerLevel level, Employment employment) {
		end(villager);
		ServerPlayer employer = level.getServer().getPlayerList().getPlayer(employment.employer());
		FairTrade.debug("{} took a new job site, contract of {} fulfilled", villager, employment.employer());
		if (employer != null) {
			employer.sendSystemMessage(ServerText.tr("fairtrade.contract.fulfilled", villager.getDisplayName()));
		}
	}

	private static void refuse(ServerPlayer player, Villager villager, Component message) {
		player.sendOverlayMessage(message);
		villager.setUnhappyCounter(40);
		villager.makeSound(SoundEvents.VILLAGER_NO);
	}
}
