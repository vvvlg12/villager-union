package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.core.OwnershipMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trust.Elders;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * Who rules a village. A bell's owner and its council may change the laws and schedules; only the owner (and
 * operators) choose the council, hand the bell over or give it up. An owner away for auto_release_days real days
 * loses the bell to the council member seen last, or it becomes free.
 */
public final class Ownership {
	private static final long MILLIS_PER_DAY = 24L * 60 * 60 * 1000;

	/** When each player was last online, in epoch milliseconds; kept on the overworld. */
	private static final Attachment<Map<UUID, Long>> LAST_SEEN = Platform.INSTANCE.attachment(FairTrade.id("last_seen"), Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG));

	private Ownership() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static void seen(MinecraftServer server, UUID player) {
		seenAt(server, player, System.currentTimeMillis());
	}

	/** Records when a player was last online; public for tests that need someone who left long ago. */
	public static void seenAt(MinecraftServer server, UUID player, long epochMillis) {
		Map<UUID, Long> lastSeen = new HashMap<>(LAST_SEEN.getOrElse(server.overworld(), Map.of()));
		lastSeen.put(player, epochMillis);
		LAST_SEEN.set(server.overworld(), lastSeen);
	}

	/** When the player was last online; now if they are online. */
	public static Optional<Long> lastSeen(MinecraftServer server, UUID player) {
		if (server.getPlayerList().getPlayer(player) != null) {
			return Optional.of(System.currentTimeMillis());
		}

		return Optional.ofNullable(LAST_SEEN.getOrElse(server.overworld(), Map.of()).get(player));
	}

	/** A world of one player nobody else can join: ownership means nothing there, so the screen doesn't show it. */
	public static boolean isSolo(MinecraftServer server) {
		return !server.isDedicatedServer() && !server.isPublished();
	}

	public static boolean isOperator(Player player) {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
	}

	/**
	 * An operator on a server others play on needs no village's trust. In a world of one the player with cheats on is
	 * still just the player, so the village's rule holds for them too; ownership.solo OFF is the way out there.
	 */
	private static boolean passesTrust(ServerPlayer player, ServerLevel level) {
		return isOperator(player) && !isSolo(level.getServer());
	}

	/**
	 * The bell's laws, after handing the bell on if its owner has been away too long. Call this where players deal
	 * with a bell, not every tick.
	 */
	public static @Nullable VillageLaws current(ServerLevel level, BlockPos bell) {
		VillageLaws laws = Laws.villageLaws(level, bell);
		int days = ConfigManager.get().laws.autoReleaseDays;
		if (laws == null || laws.owner().isEmpty() || days <= 0) {
			return laws;
		}

		MinecraftServer server = level.getServer();
		UUID owner = laws.owner().get();
		Optional<Long> ownerSeen = lastSeen(server, owner);
		long now = System.currentTimeMillis();
		if (ownerSeen.isEmpty()) {
			// Owned since before the mod tracked anyone: start counting now.
			seen(server, owner);
			return laws;
		}

		if (now - ownerSeen.get() <= days * MILLIS_PER_DAY) {
			return laws;
		}

		VillageLaws.Member heir = null;
		long heirSeen = Long.MIN_VALUE;
		for (VillageLaws.Member member : laws.council()) {
			Optional<Long> seen = lastSeen(server, member.id());
			if (seen.isPresent() && now - seen.get() <= days * MILLIS_PER_DAY && seen.get() > heirSeen) {
				heir = member;
				heirSeen = seen.get();
			}
		}

		VillageLaws updated = heir != null ? laws.transferTo(heir).withoutCouncilMember(owner) : laws.released();
		FairTrade.LOGGER.info("Owner {} of the bell at {} was away over {} days: the bell goes to {}",
			laws.ownerName(), bell, days, heir != null ? heir.name() : "nobody");
		Laws.setVillageLaws(level, bell, updated);
		return updated;
	}

	/**
	 * Whether the player may take this free bell (save its laws while nobody keeps them): the village has to trust them
	 * enough and its elder to be by the bell (see {@link OwnershipMath#claim}). Operators of a shared world always may.
	 */
	public static OwnershipMath.Verdict mayClaim(ServerPlayer player, ServerLevel level, BlockPos bell) {
		FairTradeConfig config = ConfigManager.get();
		if (passesTrust(player, level) || !VillageTrust.enabled()) {
			return OwnershipMath.Verdict.ALLOWED;
		}

		VillageTrust.View view = VillageTrust.view(level, bell, player);
		TrustMath.Step step = view != null ? view.step() : TrustMath.Step.STRANGER;
		Villager elder = Elders.loaded(level, bell);
		boolean near = elder != null && !elder.isSleeping() && elder.blockPosition().closerThan(bell, config.ownership.elderRadius);
		return OwnershipMath.claim(config.ownership.rule(isSolo(level.getServer())), adults(level, bell), step, view != null ? view.trust() : 0.0,
			Elders.enabled() && Elders.at(level, bell) != null, near);
	}

	/** Why the player may not take this free bell, for the laws screen; empty if they may, or the bell is owned. */
	public static Component lockedReason(ServerPlayer player, ServerLevel level, BlockPos bell, @Nullable VillageLaws laws) {
		if (laws != null && laws.isOwned()) {
			return Component.empty();
		}

		return switch (mayClaim(player, level, bell)) {
			case ALLOWED -> Component.empty();
			case NEEDS_ELDER -> ServerText.tr("fairtrade.laws.needs_elder");
			case NEEDS_TRUST -> {
				FairTradeConfig.Ownership config = ConfigManager.get().ownership;
				VillageTrust.View view = VillageTrust.view(level, bell, player);
				boolean easy = isSolo(level.getServer()) && config.solo == OwnershipMath.Solo.EASY;
				TrustMath.Step needed = easy ? config.soloStep : config.claimStep;
				Component now = ServerText.tr("fairtrade.trust.step." + (view != null ? view.step() : TrustMath.Step.STRANGER).key());
				if (!easy && view != null && view.step().ordinal() >= needed.ordinal()) {
					// The step is there, the number is not: "you are One of us, it takes One of us" would say nothing.
					yield ServerText.tr("fairtrade.laws.needs_more_trust", now, (int) Math.ceil(config.claimTrustMin));
				}

				yield easy || config.claimTrustMin <= ConfigManager.get().trust.math().threshold(needed)
					? ServerText.tr("fairtrade.laws.needs_trust", now, ServerText.tr("fairtrade.trust.step." + needed.key()))
					: ServerText.tr("fairtrade.laws.needs_trust_min", now, ServerText.tr("fairtrade.trust.step." + needed.key()), (int) Math.ceil(config.claimTrustMin));
			}
		};
	}

	/**
	 * The grown-ups that make a bell a village's: those who meet at it, or those close by, so that a new bell put up in
	 * a village (its old one just taken down) is nobody's for the asking.
	 */
	private static int adults(ServerLevel level, BlockPos bell) {
		int adults = 0;
		for (Villager villager : Union.villagersOf(level, bell)) {
			if (!villager.isBaby()) {
				adults++;
			}
		}

		int radius = ConfigManager.get().ownership.founderRadius;
		return radius <= 0 ? adults
			: Math.max(adults, level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(radius), villager -> villager.isAlive() && !villager.isBaby()).size());
	}

	/** Change the schedule and laws: anyone while the bell is free, then the owner, the council and operators. */
	public static boolean canEdit(ServerPlayer player, @Nullable VillageLaws laws) {
		return laws == null || laws.owner().isEmpty() || laws.isOwner(player.getUUID()) || laws.isCouncil(player.getUUID()) || isOperator(player);
	}

	/** Choose the council, hand the bell over, give it up: the owner and operators. */
	public static boolean canManage(ServerPlayer player, @Nullable VillageLaws laws) {
		return laws != null && laws.isOwned() && (laws.isOwner(player.getUUID()) || isOperator(player));
	}

	/**
	 * Give one villager its own schedule. Under an owned bell the bell's rules apply; otherwise the
	 * schedule_without_owner setting decides.
	 */
	public static boolean canSchedule(ServerPlayer player, Villager villager, @Nullable VillageLaws village) {
		if (village != null && village.isOwned()) {
			return canEdit(player, village);
		}

		if (isOperator(player)) {
			return true;
		}

		FairTradeConfig.Laws config = ConfigManager.get().laws;
		PersonalSchedule personal = Laws.PERSONAL_SCHEDULE.get(villager);
		return switch (config.scheduleWithoutOwner) {
			case ANYONE -> true;
			case FIRST_SETTER -> personal == null || personal.setBy().isEmpty() || personal.setBy().get().equals(player.getUUID());
			case OPERATORS -> false;
		};
	}

	/** Who is in charge, for "only X can do that" messages. */
	public static String rulerName(@Nullable VillageLaws laws, Villager villager) {
		if (laws != null && laws.isOwned()) {
			return laws.ownerName();
		}

		PersonalSchedule personal = Laws.PERSONAL_SCHEDULE.get(villager);
		return personal != null && !personal.setByName().isEmpty() ? personal.setByName() : "?";
	}
}
