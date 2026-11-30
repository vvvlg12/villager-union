package com.vvvlg.fairtrade.union;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.Comparator;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Witnesses: some bad deeds count only if a villager of the village saw them. Only at the moment of the deed, never on
 * a tick: the nearest few villagers of the bell about the spot, awake (or woken: the one whose bed it is), and the first
 * with a clear line of sight to the player is the witness. It turns its head, gasps, and thinks less of the player; the
 * player is told who saw. Unseen, nothing at all.
 */
public final class Witnesses {
	private Witnesses() {
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.witness.enabled;
	}

	/**
	 * The villager of the bell's village that saw the player do something at this spot, or null.
	 *
	 * @param except  a villager that can't be its own witness (the victim), or null
	 * @param woken   a villager that sees even asleep (the one whose bed it is), or null
	 */
	public static @Nullable Villager witness(ServerLevel level, BlockPos bell, Player player, BlockPos at, @Nullable Villager except, @Nullable Villager woken) {
		FairTradeConfig.Witness config = ConfigManager.get().witness;
		Vec3 spot = Vec3.atCenterOf(at);
		List<Villager> near = Union.villagersOf(level, bell).stream()
			.filter(villager -> villager != except && villager.isAlive() && villager.position().distanceTo(spot) <= config.radius)
			.filter(villager -> !villager.isSleeping() || villager == woken)
			.sorted(Comparator.comparingDouble(villager -> villager.position().distanceToSqr(spot)))
			.limit(config.maxChecks)
			.toList();
		for (Villager villager : near) {
			if (villager.hasLineOfSight(player)) {
				return villager;
			}
		}

		return null;
	}

	/** The witness shows it saw: a head turn, a gasp, a cross face; it thinks less of the player, and the player is told. */
	public static void saw(Villager witness, Player player) {
		if (!(witness.level() instanceof ServerLevel level)) {
			return;
		}

		witness.getLookControl().setLookAt(player);
		witness.makeSound(SoundEvents.VILLAGER_NO);
		level.sendParticles(ParticleTypes.ANGRY_VILLAGER, witness.getX(), witness.getEyeY() + 0.4, witness.getZ(), 1, 0.1, 0.1, 0.1, 0.0);
		double loss = ConfigManager.get().witness.bondLoss;
		if (loss > 0.0) {
			Affinity.setPoints(witness, player.getUUID(), Math.max(0.0, Affinity.points(witness, player.getUUID()) - loss));
		}

		if (player instanceof ServerPlayer serverPlayer) {
			serverPlayer.sendOverlayMessage(ServerText.tr("fairtrade.witness.saw", witness.getDisplayName()).withStyle(ChatFormatting.GRAY));
		}

		FairTrade.debug("{} saw {}", witness, player.getScoreboardName());
	}

	/** The points of a killing: all with a witness, a share without one (the village finds the body and suspects). */
	public static int killingPoints(int points, boolean seen, double unseenShare) {
		return seen ? points : Math.max(points > 0 ? 1 : 0, (int) Math.round(points * Math.clamp(unseenShare, 0.0, 1.0)));
	}
}
