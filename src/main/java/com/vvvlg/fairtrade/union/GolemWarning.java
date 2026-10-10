package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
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
 * <p>Only golems the village made itself: one a player built never turns on players.
 */
final class GolemWarning {
	/** Players this close to the bell are about the village. */
	private static final double PLAYER_RADIUS = 64.0;
	/** A golem this close to the player goes to them. */
	private static final double GOLEM_RADIUS = 32.0;
	/** It hits from this close. */
	private static final double REACH = 2.5;
	private static final double SPEED = 0.8;
	/** Ticks the golem has to get to the player; it gives up after that till tomorrow. */
	private static final int WALK_TICKS = 20 * 30;
	/** Vanilla's entity event for the golem's arms swinging (and its sound). */
	private static final byte ATTACK_EVENT = 4;
	/** On hard a mob's hit does half as much again: taken off beforehand. */
	private static final float HARD_SCALE = 1.5F;

	/** The golem going to warn a player, by bell. */
	private static final Map<GlobalPos, Walk> WALKS = new HashMap<>();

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
	}

	/**
	 * Once a second at the bell: the golem on its way goes on; else, every few seconds (check), one is sent to a player
	 * due a warning who is about the village. Returns the state, the golem's day noted if one was sent.
	 */
	static UnionState step(ServerLevel level, BlockPos bell, UnionState state, boolean check, FairTradeConfig.Rallies config) {
		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		Walk walk = WALKS.get(key);
		if (walk != null) {
			go(level, bell, key, walk);
			return state;
		}

		if (!check || !config.golemWarning || level.getDifficulty() == Difficulty.PEACEFUL) {
			return state;
		}

		for (UUID uuid : state.grievances().keySet()) {
			if (!UnionMath.golemDue(state, uuid, state.day(), config)) {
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

			// Noted at once: if it doesn't get there, that's it for today.
			UnionState sent = UnionMath.golemSent(state, uuid, state.day());
			Union.save(level, bell, sent);
			WALKS.put(key, new Walk(golem.getUUID(), uuid, level.getGameTime()));
			FairTrade.debug("The iron golem of the village at {} goes to warn {}", bell, player.getScoreboardName());
			return sent;
		}

		return state;
	}

	/** Players nobody hits: in creative or spectator mode, asleep or dead. */
	private static boolean spared(ServerPlayer player) {
		return player.isCreative() || player.isSpectator() || player.isSleeping() || !player.isAlive();
	}

	/** The village's golem nearest to the player and free to go: not one a player built, not fighting. */
	private static @Nullable IronGolem golemNear(ServerLevel level, BlockPos bell, ServerPlayer player) {
		IronGolem nearest = null;
		for (IronGolem golem : level.getEntitiesOfClass(IronGolem.class, new AABB(player.blockPosition()).inflate(GOLEM_RADIUS),
			g -> g.isAlive() && !g.isPlayerCreated() && g.getTarget() == null && g.blockPosition().closerThan(bell, Union.VILLAGE_RADIUS))) {
			if (nearest == null || golem.distanceToSqr(player) < nearest.distanceToSqr(player)) {
				nearest = golem;
			}
		}

		return nearest;
	}

	/** The golem on its way: closer, or the hit once it is there. */
	private static void go(ServerLevel level, BlockPos bell, GlobalPos key, Walk walk) {
		IronGolem golem = level.getEntity(walk.golem()) instanceof IronGolem known && known.isAlive() ? known : null;
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(walk.player());
		if (golem == null || player == null || player.level() != level || spared(player) || level.getDifficulty() == Difficulty.PEACEFUL
			|| golem.getTarget() != null || level.getGameTime() - walk.since() > WALK_TICKS) {
			WALKS.remove(key);
			if (golem != null && golem.getTarget() == null) {
				golem.getNavigation().stop();
			}

			return;
		}

		golem.getLookControl().setLookAt(player);
		if (golem.distanceTo(player) > REACH) {
			golem.getNavigation().moveTo(player, SPEED);
			return;
		}

		WALKS.remove(key);
		golem.getNavigation().stop();
		hit(level, bell, golem, player);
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
	}
}
