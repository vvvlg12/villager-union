package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.VillageCalendar;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.debug.ModProfiler;
import com.vvvlg.fairtrade.jobsite.JobSites;
import com.vvvlg.fairtrade.leisure.Leisure;
import com.vvvlg.fairtrade.order.Orders;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.trust.VillageTrust;
import com.vvvlg.fairtrade.shop.ShopRegistry;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.FairTradeMerchant;
import com.vvvlg.fairtrade.trader.TradeSession;
import com.vvvlg.fairtrade.union.Union;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * Village laws: the working day set at a bell for every villager that meets there, or with a work schedule for
 * one villager, and the fatigue a villager builds up when the day is too long. Tired villagers charge more,
 * exhausted ones mix up their offers, and a villager that collapses goes on sick leave: a day in bed, shorter with
 * a cleric nearby. It may lose its job and, only if the server allows it, die.
 */
public final class Laws {
	/** On the bell's block entity. Registered even without content so saved data survives. */
	public static final Attachment<VillageLaws> VILLAGE_LAWS = Platform.INSTANCE.attachment(FairTrade.id("village_laws"), VillageLaws.CODEC);
	/** On a villager: its own working day, set with a work schedule. Overrides the village laws. */
	public static final Attachment<PersonalSchedule> PERSONAL_SCHEDULE = Platform.INSTANCE.attachment(FairTrade.id("personal_schedule"), PersonalSchedule.CODEC);
	public static final Attachment<FatigueState> FATIGUE = Platform.INSTANCE.attachment(FairTrade.id("fatigue"), FatigueState.CODEC);

	/**
	 * Offers an exhausted villager mixed up for the trade that is open, with their real uses. Saved, so they are
	 * put back even if the trade never ends properly (a crash after an autosave).
	 */
	public static final Attachment<List<TradeSession.Confusion>> CONFUSED_OFFERS = Platform.INSTANCE.attachment(FairTrade.id("confused_offers"), TradeSession.Confusion.CODEC.listOf());
	/** When fatigue was last updated. Not saved: a villager that was unloaded doesn't catch up on the gap. */
	private static final Attachment<LastUpdate> LAST_UPDATE = Platform.INSTANCE.attachment(FairTrade.id("fatigue_clock"), null);

	private static final int UPDATE_INTERVAL = 20;
	/** More ticks than this between two updates means the villager wasn't ticking. */
	private static final long MAX_TICK_GAP = 3L * UPDATE_INTERVAL;
	/** The clock running ahead of the ticks by more than this is a skip (sleeping, /time add), not lag. */
	private static final long SKIP_THRESHOLD = 100L;
	/** Players this close to a villager hear about its collapse. */
	private static final double NEWS_RADIUS = 48.0;

	private Laws() {
	}

	/** Loads the class, which registers the attachment types. */
	public static void init() {
	}

	public enum Source {
		/** Vanilla's timeline: no law applies. */
		DEFAULT("default"),
		VILLAGE("village"),
		PERSONAL("personal");

		private final String key;

		Source(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}
	}

	private record LastUpdate(long gameTime, long clock) {
	}

	/**
	 * @param bell     the bell of the villager's village, or null without one
	 * @param village  laws set at that bell, or null
	 */
	public record Governing(WorkSchedule schedule, Source source, @Nullable BlockPos bell, @Nullable VillageLaws village) {
	}

	/** The meeting point of the villager's village, if it is a loaded bell in the villager's dimension. */
	public static @Nullable BlockPos bellOf(Villager villager, ServerLevel level) {
		Optional<GlobalPos> meetingPoint = villager.getBrain().getMemory(MemoryModuleType.MEETING_POINT);
		if (meetingPoint.isEmpty() || !meetingPoint.get().dimension().equals(level.dimension())) {
			return null;
		}

		BlockPos pos = meetingPoint.get().pos();
		return level.isLoaded(pos) && level.getBlockEntity(pos) instanceof BellBlockEntity ? pos : null;
	}

	public static @Nullable VillageLaws villageLaws(ServerLevel level, BlockPos bell) {
		return level.getBlockEntity(bell) instanceof BellBlockEntity entity ? VILLAGE_LAWS.get(entity) : null;
	}

	public static void setVillageLaws(ServerLevel level, BlockPos bell, @Nullable VillageLaws laws) {
		// The village makes its memory of players while the old keepers are still the keepers.
		VillageTrust.settle(level, bell);
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			VILLAGE_LAWS.set(entity, laws);
			entity.setChanged();
			BellLocks.send(level, bell);
		}
	}

	public static Governing governing(Villager villager, ServerLevel level) {
		BlockPos bell = bellOf(villager, level);
		VillageLaws village = bell != null ? villageLaws(level, bell) : null;
		PersonalSchedule personal = PERSONAL_SCHEDULE.get(villager);
		if (personal != null) {
			return new Governing(personal.schedule(), Source.PERSONAL, bell, village);
		} else if (village != null) {
			return new Governing(village.schedule(), Source.VILLAGE, bell, village);
		}

		return new Governing(WorkSchedule.VANILLA, Source.DEFAULT, bell, null);
	}

	public static boolean appliesTo(Villager villager) {
		return ConfigManager.get().enabled && ConfigManager.get().laws.enabled && !villager.isBaby()
			&& !villager.getVillagerData().profession().is(VillagerProfession.NONE)
			&& !villager.getVillagerData().profession().is(VillagerProfession.NITWIT);
	}

	/** Whether fatigue counts for this villager: laws apply to it and fatigue_enabled is on. */
	public static boolean fatigueApplies(Villager villager) {
		return appliesTo(villager) && ConfigManager.get().laws.fatigueEnabled;
	}

	/**
	 * What the laws make the villager do right now, in place of vanilla's timeline; null to leave it to vanilla.
	 * Called by the brain each time it looks at the schedule.
	 */
	public static @Nullable Activity scheduledOverride(Villager villager) {
		long started = ModProfiler.start();
		try {
			return override(villager);
		} finally {
			ModProfiler.stop(ModProfiler.Section.LAWS, started);
		}
	}

	private static @Nullable Activity override(Villager villager) {
		// The first schedule update runs inside the constructor, before the brain is assigned.
		if (!(villager.level() instanceof ServerLevel level) || villager.getBrain() == null) {
			return null;
		}

		// Rallying: no work, no meeting, no bed till it is over (see Union).
		if (Union.rallying(villager) != null) {
			return Activity.IDLE;
		}

		if (!appliesTo(villager)) {
			return null;
		}

		if (fatigueApplies(villager) && fatigue(villager).collapsed()) {
			return Activity.REST;
		}

		Governing governing = governing(villager, level);
		if (governing.source() == Source.DEFAULT) {
			return null;
		}

		WorkSchedule.Slot slot = governing.schedule().slotAt(level.getOverworldClockTime());
		if (slot == WorkSchedule.Slot.WORK) {
			switch (dayType(level, governing.village())) {
				case DAY_OFF -> {
					return Activity.IDLE;
				}
				// To the bell, but a master on a special order stays at its shop and keeps working on it.
				case MARKET -> {
					return Orders.inProgress(villager) != null ? Activity.WORK : Activity.MEET;
				}
				default -> {
				}
			}
		}

		return activity(slot);
	}

	/** What kind of day it is at a village: a working day unless its laws keep the calendar. */
	public static VillageCalendar.DayType dayType(ServerLevel level, @Nullable VillageLaws village) {
		FairTradeConfig config = ConfigManager.get();
		if (village == null || !village.calendar() || !config.calendar.enabled) {
			return VillageCalendar.DayType.WORK;
		}

		return config.calendar.math().type(Days.today(level));
	}

	/** What kind of day it is for the villager: its village's, when the laws apply to it. */
	public static VillageCalendar.DayType dayType(Villager villager, ServerLevel level) {
		return appliesTo(villager) ? dayType(level, governing(villager, level).village()) : VillageCalendar.DayType.WORK;
	}

	/**
	 * The villager's schedule slot right now, with the calendar: a day off has no work (its working hours are free
	 * time). A market day keeps WORK: the villager works at the bell.
	 */
	public static WorkSchedule.Slot slot(Villager villager, ServerLevel level) {
		Governing governing = governing(villager, level);
		WorkSchedule.Slot slot = governing.schedule().slotAt(level.getOverworldClockTime());
		boolean dayOff = appliesTo(villager) && dayType(level, governing.village()) == VillageCalendar.DayType.DAY_OFF;
		return slot == WorkSchedule.Slot.WORK && dayOff ? WorkSchedule.Slot.IDLE : slot;
	}

	/** It is the villager's day off: it doesn't work and doesn't trade. */
	public static boolean dayOff(Villager villager, ServerLevel level) {
		return dayType(villager, level) == VillageCalendar.DayType.DAY_OFF;
	}

	/**
	 * The villager trades at the market now: a market day, its working hours, and no special order keeping it at its
	 * shop.
	 */
	public static boolean marketHours(Villager villager, ServerLevel level) {
		if (dayType(villager, level) != VillageCalendar.DayType.MARKET || Orders.inProgress(villager) != null) {
			return false;
		}

		return governing(villager, level).schedule().slotAt(level.getOverworldClockTime()) == WorkSchedule.Slot.WORK;
	}

	/** In its market hours and at the market: within market_radius of its village's bell. */
	public static boolean atMarket(Villager villager, ServerLevel level) {
		if (!marketHours(villager, level)) {
			return false;
		}

		BlockPos bell = bellOf(villager, level);
		int radius = ConfigManager.get().calendar.marketRadius;
		return bell != null && villager.position().distanceToSqr(Vec3.atCenterOf(bell)) <= (double) radius * radius;
	}

	/**
	 * The villager's working hours under a law reach into the night (18:00 to 06:00): a night shift, which costs
	 * night_shift_price more.
	 */
	public static boolean nightShift(Villager villager, ServerLevel level) {
		if (!appliesTo(villager) || !ConfigManager.get().calendar.enabled) {
			return false;
		}

		Governing governing = governing(villager, level);
		return governing.source() != Source.DEFAULT && governing.schedule().worksAtNight();
	}

	/** What the villager's schedule asks for right now, laws included. */
	public static Activity scheduledActivity(Villager villager, ServerLevel level) {
		Activity override = scheduledOverride(villager);
		return override != null ? override : level.environmentAttributes().getValue(EnvironmentAttributes.VILLAGER_ACTIVITY, villager.position());
	}

	public static FatigueState fatigue(Villager villager) {
		FatigueState state = FATIGUE.get(villager);
		return state != null ? state : FatigueState.RESTED;
	}

	public static void setFatigue(Villager villager, FatigueState state) {
		FATIGUE.set(villager, state.value() <= 0.0 && !state.collapsed() ? null : state);
	}

	public static FatigueMath.Level level(Villager villager) {
		if (!fatigueApplies(villager)) {
			return FatigueMath.Level.RESTED;
		}

		FatigueState state = fatigue(villager);
		return ConfigManager.get().laws.fatigue().level(state.value(), state.collapsed());
	}

	/** Whether the villager works a short day under a law, is rested and not bored: it trades a little cheaper. */
	public static boolean isContent(Villager villager, ServerLevel level) {
		if (!appliesTo(villager) || level(villager) != FatigueMath.Level.RESTED || Leisure.mood(villager) != LeisureMath.Mood.FINE) {
			return false;
		}

		Governing governing = governing(villager, level);
		return governing.source() != Source.DEFAULT && governing.schedule().workHours() <= ConfigManager.get().laws.contentWorkHours;
	}

	/**
	 * Called every server tick of every villager; does its work once a second.
	 *
	 * <p>Fatigue follows the in-game clock, not the ticks: it doesn't build up while time stands still
	 * ({@code advance_time false}), and a night the players sleep through counts as a night the villager slept.
	 * Without a law nothing builds up at all, whatever the clock does: vanilla's day never tires anyone.
	 */
	public static void tick(Villager villager, ServerLevel level) {
		long started = ModProfiler.start();
		try {
			update(villager, level);
		} finally {
			ModProfiler.stop(ModProfiler.Section.LAWS, started);
		}
	}

	private static void update(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		if (CONFUSED_OFFERS.has(villager) && ((FairTradeMerchant) villager).fairtrade$getSession() == null) {
			// Left over from a trade that never ended properly, e.g. the server crashed after an autosave.
			restoreConfused(villager);
		}

		if (!fatigueApplies(villager)) {
			return;
		}

		long now = level.getGameTime();
		long clock = level.getOverworldClockTime();
		LastUpdate last = LAST_UPDATE.get(villager);
		LAST_UPDATE.set(villager, new LastUpdate(now, clock));
		long real = last != null ? now - last.gameTime() : 0;
		// Just loaded, or it wasn't ticking (unloaded chunk): no catching up on the gap.
		if (real <= 0 || real > MAX_TICK_GAP) {
			return;
		}

		FatigueState state = fatigue(villager);
		Governing governing = governing(villager, level);
		if (governing.source() == Source.DEFAULT && state.value() <= 0.0 && !state.collapsed()) {
			return;
		}

		FairTradeConfig.Laws config = ConfigManager.get().laws;
		// A gloomy villager (see Leisure) recovers slower.
		FatigueMath math = config.fatigue().withRecovery(Leisure.recoveryFactor(villager));
		boolean hasBed = villager.getBrain().hasMemoryValue(MemoryModuleType.HOME);
		FatigueMath.Condition resting = villager.isSleeping() ? FatigueMath.Condition.SLEEPING : FatigueMath.Condition.RESTING;
		long passed = clock - last.clock();
		long skipped = passed - real > SKIP_THRESHOLD ? passed - real : 0;
		double value;
		if (governing.source() == Source.DEFAULT || state.collapsed()) {
			// Only recovery here, and recovery goes on in real time too: a frozen clock never leaves anyone stuck.
			value = math.step(state.value(), resting, real / (double) WorkSchedule.TICKS_PER_HOUR);
			value = math.step(value, hasBed ? FatigueMath.Condition.SLEEPING : FatigueMath.Condition.RESTING,
				Math.min(skipped, WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR) / (double) WorkSchedule.TICKS_PER_HOUR);
		} else {
			FatigueMath.Condition condition = condition(villager, level);
			boolean recovering = condition == FatigueMath.Condition.RESTING || condition == FatigueMath.Condition.SLEEPING;
			long lived = recovering ? real : Math.clamp(passed, 0L, real);
			value = math.step(state.value(), condition, lived / (double) WorkSchedule.TICKS_PER_HOUR);
			if (skipped > 0) {
				boolean hasJob = villager.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE);
				value = math.skip(value, governing.schedule(), last.clock() + real, skipped, hasBed, hasJob);
			}
		}

		if (state.collapsed()) {
			// Sick leave runs in real time plus skipped time, like recovery: a frozen clock doesn't keep it going.
			double hours = (real + Math.min(skipped, WorkSchedule.HOURS_PER_DAY * WorkSchedule.TICKS_PER_HOUR)) / (double) WorkSchedule.TICKS_PER_HOUR;
			double left = state.sickHoursLeft() - hours * (hasCleric(villager, level, config) ? config.clericSpeedup : 1.0);
			if (left <= 0.0) {
				setFatigue(villager, FatigueState.of(Math.min(value, config.recoveredAt)));
				FairTrade.debug("{} is back from sick leave", villager);
			} else {
				setFatigue(villager, new FatigueState(value, true, left));
			}
		} else if (value >= FatigueMath.MAX && governing.source() != Source.DEFAULT) {
			collapse(villager, level, config);
		} else if (value != state.value()) {
			setFatigue(villager, FatigueState.of(value));
		}

		FatigueEffects.play(villager, level, level(villager));
	}

	/**
	 * Whether a cleric looks after the villager: a cleric (not on sick leave itself) within cleric_radius whose
	 * workstation is a shop of tier 1 or more.
	 */
	public static boolean hasCleric(Villager villager, ServerLevel level, FairTradeConfig.Laws config) {
		AABB area = villager.getBoundingBox().inflate(config.clericRadius);
		for (Villager cleric : level.getEntitiesOfClass(Villager.class, area, v -> v != villager && v.isAlive()
			&& v.getVillagerData().profession().is(VillagerProfession.CLERIC) && !fatigue(v).collapsed())) {
			Optional<GlobalPos> site = cleric.getBrain().getMemory(MemoryModuleType.JOB_SITE);
			if (site.isPresent() && site.get().dimension().equals(level.dimension())
				&& ShopRegistry.INSTANCE.get(level, site.get().pos(), cleric.getVillagerData().profession(), false).tier() >= 1) {
				return true;
			}
		}

		return false;
	}

	/** Puts back offers an exhausted villager mixed up for a trade. Skips an offer restocked in the meantime. */
	public static void restoreConfused(Villager villager) {
		List<TradeSession.Confusion> confused = CONFUSED_OFFERS.get(villager);
		CONFUSED_OFFERS.remove(villager);
		if (confused == null) {
			return;
		}

		MerchantOffers offers = villager.getOffers();
		for (TradeSession.Confusion confusion : confused) {
			if (confusion.index() < offers.size()) {
				MerchantOffer offer = offers.get(confusion.index());
				if (offer.getUses() >= offer.getMaxUses()) {
					offer.resetUses();
					for (int i = 0; i < confusion.uses(); i++) {
						offer.increaseUses();
					}
				}
			}
		}
	}

	private static FatigueMath.Condition condition(Villager villager, ServerLevel level) {
		if (villager.isSleeping()) {
			return FatigueMath.Condition.SLEEPING;
		} else if (villager.getBrain().isActive(Activity.REST) || dayOff(villager, level)) {
			// A day off rests, awake or not.
			return FatigueMath.Condition.RESTING;
		}

		if (!villager.getBrain().isActive(Activity.WORK) && onBreak(villager, level)) {
			// A break between working hours: resting, like the evening without a bed.
			return FatigueMath.Condition.RESTING;
		}

		return villager.getBrain().isActive(Activity.WORK) ? FatigueMath.Condition.WORKING : FatigueMath.Condition.AWAKE;
	}

	/**
	 * The villager is on a break of its working day now: free time between working hours under laws, not on a day off.
	 */
	public static boolean onBreak(Villager villager, ServerLevel level) {
		Governing governing = governing(villager, level);
		return governing.source() != Source.DEFAULT && governing.schedule().isBreakAt(level.getOverworldClockTime()) && !dayOff(villager, level);
	}

	/**
	 * The villager worked itself to exhaustion: sick leave in bed for sick_leave_hours, and it may lose its job;
	 * only with death enabled may it die instead.
	 */
	public static void collapse(Villager villager, ServerLevel level, FairTradeConfig.Laws config) {
		setFatigue(villager, new FatigueState(FatigueMath.MAX, true, config.sickLeaveHours));
		Component name = villager.getDisplayName();
		BlockPos pos = villager.blockPosition();
		FairTrade.debug("{} collapsed from exhaustion", villager);

		if (config.deathEnabled && villager.getRandom().nextDouble() < config.deathChance) {
			announce(villager, level, ServerText.tr("fairtrade.laws.died", name, pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.DARK_RED));
			villager.kill(level);
			return;
		}

		Union.onCollapse(villager, level);
		boolean lostJob = villager.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE) && villager.getRandom().nextDouble() < config.loseJobChance;
		if (lostJob) {
			villager.releasePoi(MemoryModuleType.JOB_SITE);
			villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
			// A workstation the ledger bound it to is free for others now, as when it is hired away.
			JobSites.unbind(level, villager.getUUID());
		}

		String key = lostJob ? "fairtrade.laws.collapsed_lost_job" : "fairtrade.laws.collapsed";
		announce(villager, level, ServerText.tr(key, name, pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.RED));
	}

	/** Tells the players around the villager and the owner of its village's bell. */
	private static void announce(Villager villager, ServerLevel level, Component message) {
		if (!ConfigManager.get().messages.collapseNews) {
			return;
		}

		Set<UUID> told = new HashSet<>();
		for (ServerPlayer player : level.players()) {
			if (player.distanceTo(villager) <= NEWS_RADIUS && told.add(player.getUUID())) {
				player.sendSystemMessage(message);
			}
		}

		Governing governing = governing(villager, level);
		if (governing.village() != null && governing.village().owner().isPresent()) {
			ServerPlayer owner = level.getServer().getPlayerList().getPlayer(governing.village().owner().get());
			if (owner != null && told.add(owner.getUUID())) {
				owner.sendSystemMessage(message);
			}
		}
	}

	private static Activity activity(WorkSchedule.Slot slot) {
		return switch (slot) {
			case IDLE -> Activity.IDLE;
			case WORK -> Activity.WORK;
			case MEET -> Activity.MEET;
			case REST -> Activity.REST;
		};
	}
}
