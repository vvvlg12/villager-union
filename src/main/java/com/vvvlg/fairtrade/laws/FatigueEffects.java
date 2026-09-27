package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.villager.Villager;

/**
 * How fatigue shows: a tired villager sighs now and then, an exhausted one sighs more and sweats, one on sick
 * leave snores. Called once a second per villager; both parts can be turned off in the config.
 */
public final class FatigueEffects {
	private FatigueEffects() {
	}

	public static void play(Villager villager, ServerLevel level, FatigueMath.Level fatigue) {
		FairTradeConfig.Effects config = ConfigManager.get().effects;
		RandomSource random = villager.getRandom();
		switch (fatigue) {
			case TIRED -> {
				if (config.fatigueSounds && random.nextInt(40) == 0) {
					sigh(villager, level, 0.6F);
				}
			}
			case EXHAUSTED -> {
				if (config.fatigueSounds && random.nextInt(20) == 0) {
					sigh(villager, level, 0.5F);
				}

				if (config.fatigueParticles && random.nextInt(4) == 0) {
					level.sendParticles(ParticleTypes.SPLASH, villager.getX(), villager.getEyeY() + 0.3, villager.getZ(), 4, 0.2, 0.1, 0.2, 0.0);
				}
			}
			case COLLAPSED -> {
				if (config.fatigueSounds && villager.isSleeping() && random.nextInt(8) == 0) {
					sigh(villager, level, 0.4F);
				}
			}
			case RESTED -> {
			}
		}
	}

	/** Vanilla's villager mumble, pitched down: a sigh, a yawn, a snore. */
	private static void sigh(Villager villager, ServerLevel level, float pitch) {
		level.playSound(null, villager.getX(), villager.getY(), villager.getZ(), SoundEvents.VILLAGER_AMBIENT, SoundSource.NEUTRAL, 0.7F, pitch);
	}
}
