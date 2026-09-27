package com.vvvlg.fairtrade.leisure;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.laws.Laws;

import java.util.List;
import java.util.Optional;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.Vec3;

/**
 * Leisure: a villager needs to go out in its free time, to the village bell or somewhere away from its shop and
 * home. A day or two without it and the villager is bored (a little dearer, no short-day discount); longer and
 * it is gloomy (dearer still, restocks once a day, and under a law recovers from fatigue slower). Going out puts
 * it right. Works with and without laws; a shop with the bed inside and no way out is what it is about.
 */
public final class Leisure {
	public static final AttachmentType<LeisureState> STATE = AttachmentRegistry.create(
		FairTrade.id("leisure"),
		builder -> builder.persistent(LeisureState.CODEC)
	);
	/** Game time of the last update. Not saved: a villager that was unloaded doesn't count the gap as awake. */
	private static final AttachmentType<Long> LAST_UPDATE = AttachmentRegistry.create(FairTrade.id("leisure_clock"));

	private static final int UPDATE_INTERVAL = 20;
	/** More ticks than this between two updates means the villager wasn't ticking. */
	private static final long MAX_TICK_GAP = 3L * UPDATE_INTERVAL;
	private static final List<MemoryModuleType<GlobalPos>> ANCHORS = List.of(MemoryModuleType.JOB_SITE, MemoryModuleType.HOME);

	private Leisure() {
	}

	/** Loads the class, which registers the attachment types. */
	public static void init() {
	}

	/** Babies, nitwits, jobless and hired villagers never get bored. */
	public static boolean appliesTo(Villager villager) {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.leisure.enabled && !villager.isBaby()
			&& !villager.getVillagerData().profession().is(VillagerProfession.NONE)
			&& !villager.getVillagerData().profession().is(VillagerProfession.NITWIT)
			&& !Contracts.isHired(villager);
	}

	/** Whole days without going out; 0 for a villager leisure doesn't apply to. */
	public static int days(Villager villager) {
		LeisureState state = villager.getAttached(STATE);
		return state != null && appliesTo(villager) ? state.days() : 0;
	}

	/** Whether the villager went out today. */
	public static boolean wentOutToday(Villager villager) {
		LeisureState state = villager.getAttached(STATE);
		return state != null && state.wentOut();
	}

	public static LeisureMath.Mood mood(Villager villager) {
		return ConfigManager.get().leisure.math().mood(days(villager));
	}

	/** Price change from boredom. */
	public static double priceMultiplier(Villager villager) {
		FairTradeConfig.Leisure config = ConfigManager.get().leisure;
		return switch (mood(villager)) {
			case FINE -> 1.0;
			case BORED -> config.boredPrice;
			case GLOOMY -> config.gloomyPrice;
		};
	}

	/** How fast fatigue goes away: slower for a gloomy villager. */
	public static double recoveryFactor(Villager villager) {
		return mood(villager) == LeisureMath.Mood.GLOOMY ? ConfigManager.get().leisure.gloomyRecovery : 1.0;
	}

	/** A gloomy villager restocks fewer times a day. */
	public static boolean mayRestock(Villager villager, int restocksToday) {
		return mood(villager) != LeisureMath.Mood.GLOOMY || restocksToday < ConfigManager.get().leisure.gloomyRestocksPerDay;
	}

	/** Vanilla restocks a villager for free at the start of a day it restocked less than twice in; not a gloomy one. */
	public static boolean catchesUp(Villager villager) {
		return mood(villager) != LeisureMath.Mood.GLOOMY;
	}

	public static void setDays(Villager villager, ServerLevel level, int days) {
		villager.setAttached(STATE, new LeisureState(days, LeisureMath.day(level.getOverworldClockTime()), 0, false));
	}

	/** Called every server tick of every villager; does its work once a second. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		long started = ModProfiler.start();
		try {
			update(villager, level);
		} finally {
			ModProfiler.stop(ModProfiler.Section.LAWS, started);
		}
	}

	private static void update(Villager villager, ServerLevel level) {
		if (!appliesTo(villager)) {
			// Hired, or leisure turned off: it starts afresh when it applies again.
			villager.removeAttached(STATE);
			villager.removeAttached(LAST_UPDATE);
			return;
		}

		long now = level.getGameTime();
		Long last = villager.getAttached(LAST_UPDATE);
		villager.setAttached(LAST_UPDATE, now);
		long real = last != null ? now - last : 0;
		long today = LeisureMath.day(level.getOverworldClockTime());
		LeisureState state = villager.getAttached(STATE);
		if (state == null) {
			state = LeisureState.fresh(today);
		}

		int days = state.days();
		int awake = state.awakeTicks();
		boolean wentOut = state.wentOut();
		if (today != state.day()) {
			// Only the last day it was seen in counts, however long it was unloaded; the clock set back counts nothing.
			if (today > state.day()) {
				days = LeisureMath.closeDay(days, awake, wentOut);
			}

			awake = 0;
			wentOut = false;
		}

		// Just loaded, or it wasn't ticking (unloaded chunk): the gap isn't time awake.
		if (real > 0 && real <= MAX_TICK_GAP) {
			Activity scheduled = Laws.scheduledActivity(villager, level);
			if (scheduled != Activity.REST && !villager.isSleeping()) {
				awake = (int) Math.min(awake + real, LeisureMath.TICKS_PER_DAY);
			}

			if (isOut(villager, level, scheduled, ConfigManager.get().leisure)) {
				if (days > 0) {
					FairTrade.debug("{} went out after {} days", villager, days);
				}

				wentOut = true;
				days = 0;
			}
		}

		LeisureState next = new LeisureState(days, today, awake, wentOut);
		if (!next.equals(state) || !villager.hasAttached(STATE)) {
			villager.setAttached(STATE, next);
		}

		play(villager, level);
	}

	/**
	 * Whether the villager is out right now: in its free time (idle or meeting), at the village bell, or far from
	 * both its workstation and its bed. Without a bell only the second counts. The bell counts only a little way
	 * from the workstation and the bed, so a bell put up in a trading hall is no outing.
	 */
	public static boolean isOut(Villager villager, ServerLevel level, Activity scheduled, FairTradeConfig.Leisure config) {
		if (scheduled != Activity.IDLE && scheduled != Activity.MEET) {
			return false;
		}

		double away = awayFromAnchors(villager, level);
		BlockPos bell = Laws.bellOf(villager, level);
		if (bell != null && villager.position().closerThan(Vec3.atCenterOf(bell), config.bellRadius)
			&& (Double.isNaN(away) || away >= config.bellAwayDistance)) {
			return true;
		}

		// With neither a workstation nor a bed there is nothing to be away from.
		return !Double.isNaN(away) && away >= config.outingDistance;
	}

	/**
	 * Distance to the nearer of the villager's workstation and bed; infinite when both are in another dimension,
	 * NaN when it has neither.
	 */
	private static double awayFromAnchors(Villager villager, ServerLevel level) {
		double nearest = Double.NaN;
		for (MemoryModuleType<GlobalPos> memory : ANCHORS) {
			Optional<GlobalPos> anchor = villager.getBrain().getMemory(memory);
			if (anchor.isEmpty()) {
				continue;
			}

			double distance = anchor.get().dimension().equals(level.dimension())
				? Math.sqrt(villager.position().distanceToSqr(Vec3.atCenterOf(anchor.get().pos())))
				: Double.POSITIVE_INFINITY;
			nearest = Double.isNaN(nearest) ? distance : Math.min(nearest, distance);
		}

		return nearest;
	}

	/** A gloomy villager scowls now and then. */
	private static void play(Villager villager, ServerLevel level) {
		if (ConfigManager.get().effects.boredomParticles && mood(villager) == LeisureMath.Mood.GLOOMY && villager.getRandom().nextInt(10) == 0) {
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
		}
	}
}
