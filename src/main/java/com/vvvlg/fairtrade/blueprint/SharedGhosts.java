package com.vvvlg.fairtrade.blueprint;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.network.ShareGhostPayload;
import com.vvvlg.fairtrade.network.SharedGhostPayload;
import com.vvvlg.fairtrade.platform.Platform;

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
		Shared before = SHARED.remove(owner.getUUID());
		Optional<Blueprint> blueprint = BlueprintManager.INSTANCE.find(payload.id());
		if (!enabled() || payload.audience() == ShareGhostPayload.ONLY_ME || blueprint.isEmpty()) {
			if (before != null) {
				hideFrom(server, owner.getUUID(), before.seen());
			}

			return;
		}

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
	}

	/** Where the player's ghost stands, if it shows it to others; for tests. */
	public static Optional<BlockPos> sharedAt(UUID owner) {
		return Optional.ofNullable(SHARED.get(owner)).map(shared -> shared.ghost().origin());
	}

	public static void clear() {
		SHARED.clear();
	}
}
