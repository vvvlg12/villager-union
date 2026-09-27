package com.vvvlg.fairtrade.laws;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.world.entity.npc.villager.Villager;

import org.jspecify.annotations.Nullable;

/**
 * Who rules a village. A bell's owner and its council may change the laws and schedules; only the owner (and
 * operators) choose the council, hand the bell over or give it up. An owner away for auto_release_days real days
 * loses the bell to the council member seen last, or it becomes free.
 */
public final class Ownership {
	private static final long MILLIS_PER_DAY = 24L * 60 * 60 * 1000;

	/** When each player was last online, in epoch milliseconds; kept on the overworld. */
	private static final AttachmentType<Map<UUID, Long>> LAST_SEEN = AttachmentRegistry.create(
		FairTrade.id("last_seen"),
		builder -> builder.persistent(Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG))
	);

	private Ownership() {
	}

	public static void register() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> seen(server, handler.getPlayer().getUUID()));
		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> seen(server, handler.getPlayer().getUUID()));
	}

	public static void seen(MinecraftServer server, UUID player) {
		seenAt(server, player, System.currentTimeMillis());
	}

	/** Records when a player was last online; public for tests that need someone who left long ago. */
	public static void seenAt(MinecraftServer server, UUID player, long epochMillis) {
		Map<UUID, Long> lastSeen = new HashMap<>(server.overworld().getAttachedOrElse(LAST_SEEN, Map.of()));
		lastSeen.put(player, epochMillis);
		server.overworld().setAttached(LAST_SEEN, lastSeen);
	}

	/** When the player was last online; now if they are online. */
	public static Optional<Long> lastSeen(MinecraftServer server, UUID player) {
		if (server.getPlayerList().getPlayer(player) != null) {
			return Optional.of(System.currentTimeMillis());
		}

		return Optional.ofNullable(server.overworld().getAttachedOrElse(LAST_SEEN, Map.of()).get(player));
	}

	/** A world of one player nobody else can join: ownership means nothing there, so the screen doesn't show it. */
	public static boolean isSolo(MinecraftServer server) {
		return !server.isDedicatedServer() && !server.isPublished();
	}

	public static boolean isOperator(ServerPlayer player) {
		return player.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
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
		PersonalSchedule personal = villager.getAttached(Laws.PERSONAL_SCHEDULE);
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

		PersonalSchedule personal = villager.getAttached(Laws.PERSONAL_SCHEDULE);
		return personal != null && !personal.setByName().isEmpty() ? personal.setByName() : "?";
	}
}
