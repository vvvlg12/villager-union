package com.vvvlg.fairtrade.blueprint;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.network.ShareGhostPayload;
import com.vvvlg.fairtrade.network.SharedGhostPayload;
import com.vvvlg.fairtrade.platform.Platform;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Blueprint ghosts players show to others: to everyone, or to the players they chose. A ghost lives on its owner's
 * client; the owner sends where it stands each time that changes, and the server passes it on to the players who may
 * see it and have the mod. The blocks go with the first message about a blueprint to each of them. Kept in memory
 * only: a ghost is gone when its owner leaves or puts it away.
 */
public final class SharedGhosts {
	/** By owner. */
	private static final Map<UUID, Shared> SHARED = new HashMap<>();
	/** When each player's ghost last went out to the viewers, and when with its blocks (game time). */
	private static final Map<UUID, Sent> SENT = new HashMap<>();
	/** What a player asked while it had to wait: sent once the wait is over, so viewers end up where the owner is. */
	private static final Map<UUID, ShareGhostPayload> WAITING = new HashMap<>();
	/** A ghost goes out to the viewers ten times a second at most (the owner moving it). */
	static final long MOVE_COOLDOWN = 2L;
	/** Whole blueprints go out to the viewers once a second at most, however the client switches what it shows. */
	static final long BLOCKS_COOLDOWN = 20L;

	private record Sent(long at, long blocksAt) {
	}

	private SharedGhosts() {
	}

	/**
	 * @param seen the players it was sent to, and so who already has its blocks
	 */
	private record Shared(String ownerName, ShareGhostPayload ghost, Blueprint blueprint, Identifier dimension, Set<UUID> seen) {
		boolean shownTo(ServerPlayer player) {
			return this.ghost.audience() == ShareGhostPayload.EVERYONE || this.ghost.chosen().contains(player.getUUID());
		}
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.blueprints.enabled && config.blueprints.shareGhosts;
	}

	/** A player shows its ghost to others, moves it, or stops showing it. */
	public static void share(ServerPlayer owner, ShareGhostPayload payload) {
		MinecraftServer server = owner.level().getServer();
		Optional<Blueprint> blueprint = BlueprintManager.INSTANCE.find(payload.id());
		if (!enabled() || payload.audience() == ShareGhostPayload.ONLY_ME || blueprint.isEmpty()) {
			// Putting the ghost away costs nothing and is never held back.
			WAITING.remove(owner.getUUID());
			Shared before = SHARED.remove(owner.getUUID());
			if (before != null) {
				hideFrom(server, owner.getUUID(), before.seen());
			}

			return;
		}

		long now = owner.level().getGameTime();
		Sent sent = SENT.get(owner.getUUID());
		boolean withBlocks = needsBlocks(server, owner, payload);
		if (sent != null && !mayGo(now, sent.at(), sent.blocksAt(), withBlocks)) {
			// A client flipping who sees the ghost, or spamming moves, would have the server send every viewer whole
			// blueprints or a flood of messages: the latest wish waits for its turn instead (see tick).
			WAITING.put(owner.getUUID(), payload);
			return;
		}

		WAITING.remove(owner.getUUID());
		SENT.put(owner.getUUID(), new Sent(now, withBlocks ? now : sent != null ? sent.blocksAt() : Long.MIN_VALUE));
		Shared before = SHARED.remove(owner.getUUID());
		boolean sameBlueprint = before != null && before.blueprint().id().equals(payload.id());
		Shared shared = new Shared(owner.getScoreboardName(), payload, blueprint.get(), owner.level().dimension().identifier(),
			new HashSet<>());
		SHARED.put(owner.getUUID(), shared);
		Set<UUID> stillSeeing = new HashSet<>();
		for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
			if (viewer != owner && shared.shownTo(viewer) && Platform.INSTANCE.canSend(viewer, SharedGhostPayload.TYPE)) {
				boolean hasBlocks = sameBlueprint && before.seen().contains(viewer.getUUID());
				send(viewer, owner.getUUID(), shared, !hasBlocks);
				stillSeeing.add(viewer.getUUID());
			}
		}

		if (before != null) {
			Set<UUID> dropped = new HashSet<>(before.seen());
			dropped.removeAll(stillSeeing);
			hideFrom(server, owner.getUUID(), dropped);
		}
	}

	/**
	 * Whether a ghost may go out now: not sooner than {@link #MOVE_COOLDOWN} after the last time, and with its blocks
	 * not sooner than {@link #BLOCKS_COOLDOWN} after the last blocks. A clock that went back lets it go.
	 */
	static boolean mayGo(long now, long lastAt, long lastBlocksAt, boolean withBlocks) {
		if (now >= lastAt && now - lastAt < MOVE_COOLDOWN) {
			return false;
		}

		return !withBlocks || lastBlocksAt == Long.MIN_VALUE || now < lastBlocksAt || now - lastBlocksAt >= BLOCKS_COOLDOWN;
	}

	/** Whether showing this would send somebody the blueprint's blocks: a viewer who doesn't have them yet. */
	private static boolean needsBlocks(MinecraftServer server, ServerPlayer owner, ShareGhostPayload payload) {
		Shared kept = SHARED.get(owner.getUUID());
		boolean sameBlueprint = kept != null && kept.blueprint().id().equals(payload.id());
		for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
			boolean shown = payload.audience() == ShareGhostPayload.EVERYONE || payload.chosen().contains(viewer.getUUID());
			if (viewer != owner && shown && (!sameBlueprint || !kept.seen().contains(viewer.getUUID()))
				&& Platform.INSTANCE.canSend(viewer, SharedGhostPayload.TYPE)) {
				return true;
			}
		}

		return false;
	}

	/** Sends what owners asked while they had to wait, once they may. */
	public static void tick(MinecraftServer server) {
		if (WAITING.isEmpty()) {
			return;
		}

		for (Map.Entry<UUID, ShareGhostPayload> waiting : new ArrayList<>(WAITING.entrySet())) {
			ServerPlayer owner = server.getPlayerList().getPlayer(waiting.getKey());
			if (owner == null) {
				WAITING.remove(waiting.getKey());
				continue;
			}

			Sent sent = SENT.get(owner.getUUID());
			if (sent == null || mayGo(owner.level().getGameTime(), sent.at(), sent.blocksAt(), needsBlocks(server, owner, waiting.getValue()))) {
				share(owner, waiting.getValue());
			}
		}
	}

	private static void send(ServerPlayer viewer, UUID owner, Shared shared, boolean withBlocks) {
		ShareGhostPayload ghost = shared.ghost();
		Blueprint blueprint = shared.blueprint();
		Platform.INSTANCE.send(viewer, new SharedGhostPayload(owner, shared.ownerName(), true, blueprint.id(), blueprint.name(),
			withBlocks ? Optional.of(blueprint.shape()) : Optional.empty(), shared.dimension(),
			ghost.origin(), ghost.rotation(), ghost.layers(), ghost.layer()));
		shared.seen().add(viewer.getUUID());
	}

	private static void hideFrom(MinecraftServer server, UUID owner, Set<UUID> viewers) {
		for (UUID id : viewers) {
			ServerPlayer viewer = server.getPlayerList().getPlayer(id);
			if (viewer != null && Platform.INSTANCE.canSend(viewer, SharedGhostPayload.TYPE)) {
				Platform.INSTANCE.send(viewer, SharedGhostPayload.gone(owner));
			}
		}
	}

	/** A player joins: it sees the ghosts shown to it. */
	public static void joined(ServerPlayer player) {
		if (!enabled() || !Platform.INSTANCE.canSend(player, SharedGhostPayload.TYPE)) {
			return;
		}

		SHARED.forEach((owner, shared) -> {
			if (!owner.equals(player.getUUID()) && shared.shownTo(player)) {
				send(player, owner, shared, true);
			}
		});
	}

	/** A player leaves: its ghost goes for everybody, and it no longer sees the others'. */
	public static void left(MinecraftServer server, UUID player) {
		Shared shared = SHARED.remove(player);
		if (shared != null) {
			shared.seen().remove(player);
			hideFrom(server, player, shared.seen());
		}

		SHARED.values().forEach(other -> other.seen().remove(player));
		SENT.remove(player);
		WAITING.remove(player);
	}

	/** Where the player's ghost stands, if it shows it to others; for tests. */
	public static Optional<BlockPos> sharedAt(UUID owner) {
		return Optional.ofNullable(SHARED.get(owner)).map(shared -> shared.ghost().origin());
	}

	public static void clear() {
		SHARED.clear();
		SENT.clear();
		WAITING.clear();
	}
}
