package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.phys.AABB;

import org.jspecify.annotations.Nullable;

/**
 * The village's iron golem warns a player the village boycotts (or who ignored golem_after rallies): once a day at
 * most it walks up to them and hits them once, about three hearts but never below four (only a swing and its sound
 * when they have less), with no more than a hit's usual knockback. Never in creative or spectator mode, never on
 * peaceful. Hit back, the golem is the player's enemy the vanilla way.
 *
 * <p>A golem the village made itself goes first; without one, a golem a player built near the village goes (vanilla
 * never has those turn on players, so hitting it back doesn't make it an enemy). The day is noted once the golem got
 * there: a golem that didn't make it (kept back by a fight, no way through) leaves the warning for another try a few
 * minutes later.
 */
final class GolemWarning {
	/** Players this close to the bell are about the village. */
	private static final double PLAYER_RADIUS = 64.0;
	/** A golem this close to the player goes to them. */
	private static final double GOLEM_RADIUS = 32.0;
	/** It hits from this close. */
	private static final double REACH = 3.0;
	private static final double SPEED = 0.9;
	/** Ticks the golem has to get to the player. */
	private static final int WALK_TICKS = 20 * 60;
	/** Ticks after a walk that came to nothing before the next try. */
	private static final int RETRY_TICKS = 20 * 60 * 2;
	/** Vanilla's entity event for the golem's arms swinging (and its sound). */
	private static final byte ATTACK_EVENT = 4;
	/** On hard a mob's hit does half as much again: taken off beforehand. */
	private static final float HARD_SCALE = 1.5F;

	/** The golem going to warn a player, by bell. */
	private static final Map<GlobalPos, Walk> WALKS = new HashMap<>();
	/**
	 * No new try before this game time, by player and bell (after a walk that came to nothing): one village's failed
	 * walk doesn't hold back another's golem.
	 */
	private static final Map<Retry, Long> RETRY = new HashMap<>();

	private record Retry(UUID player, GlobalPos bell) {
	}

	private GolemWarning() {
	}

	/**
	 * @param golem   the golem going
	 * @param player  whom it goes to
	 * @param since   the game time it set off
	 */
	private record Walk(UUID golem, UUID player, long since) {
	}

	static void clear() {
		WALKS.clear();
		RETRY.clear();
	}

	/**
	 * Once a second at the bell: the golem on its way goes on; else, every few seconds (check), one is sent to a player
	 * due a warning who is about the village. Returns the state, the golem's day noted once it hit (or swung).
	 */
	static UnionState step(ServerLevel level, BlockPos bell, UnionState state, boolean check, FairTradeConfig.Rallies config) {
		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		Walk walk = WALKS.get(key);
		if (walk != null) {
			return go(level, bell, key, walk, state, config);
		}

		if (!check || !config.golemWarning || level.getDifficulty() == Difficulty.PEACEFUL) {
			return state;
		}

		for (UUID uuid : state.grievances().keySet()) {
			if (!UnionMath.golemDue(state, uuid, state.day(), config)
				|| level.getGameTime() < RETRY.getOrDefault(new Retry(uuid, key), Long.MIN_VALUE)) {
				continue;
			}

			ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
			if (player == null || player.level() != level || spared(player) || !player.blockPosition().closerThan(bell, PLAYER_RADIUS)) {
				continue;
			}

			IronGolem golem = golemNear(level, bell, player);
			if (golem == null) {
				continue;
			}

			WALKS.put(key, new Walk(golem.getUUID(), uuid, level.getGameTime()));
			golem.getNavigation().moveTo(player, SPEED);
			FairTrade.debug("The iron golem of the village at {} goes to warn {}", bell, player.getScoreboardName());
			return state;
		}

		return state;
	}

	/** Players nobody hits: in creative or spectator mode, asleep or dead. */
	private static boolean spared(ServerPlayer player) {
		return player.isCreative() || player.isSpectator() || player.isSleeping() || !player.isAlive();
	}

	/** The golems free to go to the player: near them and the village, alive, not fighting. */
	private static List<IronGolem> golemsNear(ServerLevel level, BlockPos bell, ServerPlayer player) {
		return level.getEntitiesOfClass(IronGolem.class, new AABB(player.blockPosition()).inflate(GOLEM_RADIUS),
			g -> g.isAlive() && g.getTarget() == null && g.blockPosition().closerThan(bell, Union.VILLAGE_RADIUS));
	}

	/** The golem that goes: the nearest the village made itself, else the nearest a player built. */
	private static @Nullable IronGolem golemNear(ServerLevel level, BlockPos bell, ServerPlayer player) {
		IronGolem nearest = null;
		for (IronGolem golem : golemsNear(level, bell, player)) {
			boolean better = nearest == null || nearest.isPlayerCreated() && !golem.isPlayerCreated()
				|| nearest.isPlayerCreated() == golem.isPlayerCreated() && golem.distanceToSqr(player) < nearest.distanceToSqr(player);
			if (better) {
				nearest = golem;
			}
		}

		return nearest;
	}

	/** The golem on its way: closer (its path to the player made anew each second, past its own wandering), or the hit. */
	private static UnionState go(ServerLevel level, BlockPos bell, GlobalPos key, Walk walk, UnionState state, FairTradeConfig.Rallies config) {
		IronGolem golem = level.getEntity(walk.golem()) instanceof IronGolem known && known.isAlive() ? known : null;
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(walk.player());
		// Called off on its way too: the warning switched off, or the player forgiven meanwhile.
		if (golem == null || player == null || player.level() != level || spared(player) || level.getDifficulty() == Difficulty.PEACEFUL
			|| !config.golemWarning || !UnionMath.golemDue(state, walk.player(), state.day(), config)
			|| golem.getTarget() != null || level.getGameTime() - walk.since() > WALK_TICKS) {
			WALKS.remove(key);
			RETRY.put(new Retry(walk.player(), key), level.getGameTime() + RETRY_TICKS);
			if (golem != null && golem.getTarget() == null) {
				golem.getNavigation().stop();
			}

			return state;
		}

		golem.getLookControl().setLookAt(player);
		if (golem.distanceTo(player) > REACH) {
			golem.getNavigation().moveTo(player, SPEED);
			return state;
		}

		WALKS.remove(key);
		golem.getNavigation().stop();
		hit(level, bell, golem, player);
		UnionState warned = UnionMath.golemSent(state, walk.player(), state.day());
		Union.save(level, bell, warned);
		return warned;
	}

	/** One blow, never below four hearts; only the swing when that leaves nothing to take. */
	private static void hit(ServerLevel level, BlockPos bell, IronGolem golem, ServerPlayer player) {
		level.broadcastEntityEvent(golem, ATTACK_EVENT);
		float damage = UnionMath.golemDamage(player.getHealth(), level.getDifficulty() == Difficulty.HARD ? HARD_SCALE : 1.0F);
		if (damage > 0.0F) {
			player.hurtServer(level, level.damageSources().mobAttack(golem), damage);
		}

		player.sendSystemMessage(ServerText.tr(damage > 0.0F ? "fairtrade.union.golem" : "fairtrade.union.golem_spared", bell.getX(), bell.getZ())
			.withStyle(ChatFormatting.RED));
		FairTradeAdvancements.award(player, FairTradeAdvancements.GOLEM_LESSON);
	}

	/**
	 * What the golem of the village at the bell does about each player the union holds something against, for
	 * /fairtrade rally debug: where the chain stops, or what it is doing now.
	 */
	static List<Component> status(ServerLevel level, BlockPos bell, UnionState state) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		String key = "fairtrade.union.debug.golem.";
		List<Component> lines = new ArrayList<>();
		Walk walk = WALKS.get(GlobalPos.of(level.dimension(), bell));
		for (Map.Entry<UUID, UnionState.Grievance> entry : state.grievances().entrySet()) {
			UUID uuid = entry.getKey();
			String name = entry.getValue().name();
			UnionMath.GolemReason reason = UnionMath.golemReason(state, uuid, state.day(), config);
			ServerPlayer player = level.getServer().getPlayerList().getPlayer(uuid);
			Component line;
			if (walk != null && walk.player().equals(uuid) && level.getEntity(walk.golem()) instanceof IronGolem golem && player != null) {
				line = ServerText.tr(key + "walking", name, String.format(Locale.ROOT, "%.1f", golem.distanceTo(player)),
					(WALK_TICKS - (level.getGameTime() - walk.since())) / 20);
			} else if (reason == UnionMath.GolemReason.NOT_YET) {
				line = ServerText.tr(key + "not_yet", name, entry.getValue().ignored(), Math.max(1, config.golemAfter));
			} else if (reason != UnionMath.GolemReason.DUE) {
				line = ServerText.tr(key + reason.name().toLowerCase(Locale.ROOT), name);
			} else if (level.getDifficulty() == Difficulty.PEACEFUL) {
				line = ServerText.tr(key + "peaceful", name);
			} else if (player == null || player.level() != level) {
				line = ServerText.tr(key + "offline", name);
			} else if (spared(player)) {
				line = ServerText.tr(key + "spared", name);
			} else if (!player.blockPosition().closerThan(bell, PLAYER_RADIUS)) {
				line = ServerText.tr(key + "away", name, (int) PLAYER_RADIUS);
			} else if (level.getGameTime() < RETRY.getOrDefault(new Retry(uuid, GlobalPos.of(level.dimension(), bell)), Long.MIN_VALUE)) {
				long left = RETRY.get(new Retry(uuid, GlobalPos.of(level.dimension(), bell))) - level.getGameTime();
				line = ServerText.tr(key + "retry", name, left / 20);
			} else {
				IronGolem golem = golemNear(level, bell, player);
				line = golem == null ? ServerText.tr(key + "no_golem", name, (int) GOLEM_RADIUS)
					: ServerText.tr(key + "ready", name, String.format(Locale.ROOT, "%.1f", golem.distanceTo(player)),
					ServerText.tr(golem.isPlayerCreated() ? key + "built" : key + "village"));
			}

			lines.add(line);
		}

		return lines;
	}
}
