package com.vvvlg.fairtrade.client.blueprint;

import com.vvvlg.fairtrade.client.platform.ClientPlatform;
import com.vvvlg.fairtrade.network.ShareGhostPayload;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;

import org.jspecify.annotations.Nullable;

/**
 * Who sees this player's ghost besides the player: nobody, everyone, or the players it picked (key J). The choice
 * holds for the next blueprints too, until the player leaves the world. Each tick the ghost as it stands is compared
 * with what the server was last told, and the server is told again when it differs: put down, moved, turned, other
 * layers shown, put away.
 */
public final class GhostSharing {
	private static int audience = ShareGhostPayload.ONLY_ME;
	/** The players picked, by id, with their names for the messages. */
	private static final Map<UUID, String> CHOSEN = new LinkedHashMap<>();
	/** What the server was told last; null if nothing is shown to others. */
	private static @Nullable ShareGhostPayload sent;

	private GhostSharing() {
	}

	public static int audience() {
		return audience;
	}

	public static boolean chosen(UUID player) {
		return audience == ShareGhostPayload.CHOSEN && CHOSEN.containsKey(player);
	}

	public static void onlyMe() {
		audience = ShareGhostPayload.ONLY_ME;
		CHOSEN.clear();
	}

	public static void everyone() {
		audience = ShareGhostPayload.EVERYONE;
		CHOSEN.clear();
	}

	/** Adds the player to those who see the ghost, or takes it off; nobody left, and it is the player's own again. */
	public static void toggle(UUID player, String name) {
		if (audience != ShareGhostPayload.CHOSEN) {
			CHOSEN.clear();
		}

		if (CHOSEN.remove(player) == null) {
			CHOSEN.put(player, name);
		}

		audience = CHOSEN.isEmpty() ? ShareGhostPayload.ONLY_ME : ShareGhostPayload.CHOSEN;
	}

	/** "Everyone sees the ghost", "The ghost is shown to: Alex, Steve". */
	public static Component describe() {
		return switch (audience) {
			case ShareGhostPayload.EVERYONE -> Component.translatable("fairtrade.ghost.share.shown.everyone");
			case ShareGhostPayload.CHOSEN -> Component.translatable("fairtrade.ghost.share.shown.chosen", String.join(", ", CHOSEN.values()));
			default -> Component.translatable("fairtrade.ghost.share.shown.only_me");
		};
	}

	/** The other players in the game, by name. */
	public static List<PlayerInfo> others(Minecraft minecraft) {
		List<PlayerInfo> others = new ArrayList<>();
		if (minecraft.getConnection() == null || minecraft.player == null) {
			return others;
		}

		for (PlayerInfo info : minecraft.getConnection().getListedOnlinePlayers()) {
			if (!info.getProfile().id().equals(minecraft.player.getUUID())) {
				others.add(info);
			}
		}

		others.sort((a, b) -> a.getProfile().name().compareToIgnoreCase(b.getProfile().name()));
		return others;
	}

	/** Whether the server lets players show their ghosts: it has the mod. */
	public static boolean available() {
		return ClientPlatform.INSTANCE.canSend(ShareGhostPayload.TYPE);
	}

	/** Tells the server about the ghost if it changed since it was last told. */
	static void sync(@Nullable BlueprintGhost ghost) {
		ShareGhostPayload now = ghost == null || ghost.following() || audience == ShareGhostPayload.ONLY_ME ? null
			: new ShareGhostPayload(ghost.id(), ghost.origin(), ghost.rotation(), ghost.layers().ordinal(), ghost.layer(), audience,
				List.copyOf(CHOSEN.keySet()));
		if (Objects.equals(now, sent) || !available()) {
			return;
		}

		ShareGhostPayload previous = sent;
		sent = now;
		if (now != null) {
			ClientPlatform.INSTANCE.send(now);
		} else if (previous != null) {
			ClientPlatform.INSTANCE.send(new ShareGhostPayload(previous.id(), previous.origin(), previous.rotation(), 0, 0, ShareGhostPayload.ONLY_ME,
				List.of()));
		}
	}

	/** The player left the world: the choice is forgotten, and the server forgets the ghost by itself. */
	public static void clear() {
		onlyMe();
		sent = null;
	}
}
