package com.vvvlg.fairtrade.laws;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.FatigueMath;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.text.ServerText;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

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
import net.minecraft.world.level.block.entity.BellBlockEntity;

import org.jspecify.annotations.Nullable;

/**
 * Village laws: the working day set at a bell for every villager that meets there, or with a work schedule for
 * one villager, and the fatigue a villager builds up when the day is too long. Tired villagers charge more,
 * exhausted ones mix up their offers, and a villager that collapses stops working until it has recovered; it may
 * lose its job and, if the server allows it, die.
 */
public final class Laws {
	/** On the bell's block entity. Registered even without content so saved data survives. */
	public static final AttachmentType<VillageLaws> VILLAGE_LAWS = AttachmentRegistry.create(
		FairTrade.id("village_laws"),
		builder -> builder.persistent(VillageLaws.CODEC)
	);
	/** On a villager: its own working day, set with a work schedule. Overrides the village laws. */
	public static final AttachmentType<WorkSchedule> PERSONAL_SCHEDULE = AttachmentRegistry.create(
		FairTrade.id("personal_schedule"),
		builder -> builder.persistent(WorkSchedule.CODEC)
	);
	public static final AttachmentType<FatigueState> FATIGUE = AttachmentRegistry.create(
		FairTrade.id("fatigue"),
		builder -> builder.persistent(FatigueState.CODEC)
	);

	private static final int UPDATE_INTERVAL = 20;
	private static final double HOURS_PER_UPDATE = UPDATE_INTERVAL / (double) WorkSchedule.TICKS_PER_HOUR;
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
		return level.getBlockEntity(bell) instanceof BellBlockEntity entity ? entity.getAttached(VILLAGE_LAWS) : null;
	}

	public static void setVillageLaws(ServerLevel level, BlockPos bell, @Nullable VillageLaws laws) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity entity) {
			entity.setAttached(VILLAGE_LAWS, laws);
			entity.setChanged();
		}
	}

	public static Governing governing(Villager villager, ServerLevel level) {
		BlockPos bell = bellOf(villager, level);
		VillageLaws village = bell != null ? villageLaws(level, bell) : null;
		WorkSchedule personal = villager.getAttached(PERSONAL_SCHEDULE);
		if (personal != null) {
			return new Governing(personal, Source.PERSONAL, bell, village);
		} else if (village != null) {
			return new Governing(village.schedule(), Source.VILLAGE, bell, village);
		}

		return new Governing(WorkSchedule.VANILLA, Source.DEFAULT, bell, null);
	}

	public static boolean appliesTo(Villager villager) {
		return ConfigManager.get().laws.enabled && !villager.isBaby()
			&& !villager.getVillagerData().profession().is(VillagerProfession.NONE)
			&& !villager.getVillagerData().profession().is(VillagerProfession.NITWIT);
	}

	/**
	 * What the laws make the villager do right now, in place of vanilla's timeline; null to leave it to vanilla.
	 * Called by the brain each time it looks at the schedule.
	 */
	public static @Nullable Activity scheduledOverride(Villager villager) {
		// The first schedule update runs inside the constructor, before the brain is assigned.
		if (!(villager.level() instanceof ServerLevel level) || villager.getBrain() == null || !appliesTo(villager)) {
			return null;
		}

		if (fatigue(villager).collapsed()) {
			return Activity.REST;
		}

		Governing governing = governing(villager, level);
		if (governing.source() == Source.DEFAULT) {
			return null;
		}

		return activity(governing.schedule().slotAt(level.getOverworldClockTime()));
	}

	/** What the villager's schedule asks for right now, laws included. */
	public static Activity scheduledActivity(Villager villager, ServerLevel level) {
		Activity override = scheduledOverride(villager);
		return override != null ? override : level.environmentAttributes().getValue(EnvironmentAttributes.VILLAGER_ACTIVITY, villager.position());
	}

	public static FatigueState fatigue(Villager villager) {
		FatigueState state = villager.getAttached(FATIGUE);
		return state != null ? state : FatigueState.RESTED;
	}

	public static void setFatigue(Villager villager, FatigueState state) {
		villager.setAttached(FATIGUE, state.value() <= 0.0 && !state.collapsed() ? null : state);
	}

	public static FatigueMath.Level level(Villager villager) {
		if (!appliesTo(villager)) {
			return FatigueMath.Level.RESTED;
		}

		FatigueState state = fatigue(villager);
		return ConfigManager.get().laws.fatigue().level(state.value(), state.collapsed());
	}

	/** Whether the villager works a short day under a law and is rested: it trades a little cheaper. */
	public static boolean isContent(Villager villager, ServerLevel level) {
		if (!appliesTo(villager) || level(villager) != FatigueMath.Level.RESTED) {
			return false;
		}

		Governing governing = governing(villager, level);
		return governing.source() != Source.DEFAULT && governing.schedule().workHours() <= ConfigManager.get().laws.contentWorkHours;
	}

	/** Called every server tick of every villager. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0 || !appliesTo(villager)) {
			return;
		}

		FairTradeConfig.Laws config = ConfigManager.get().laws;
		FatigueMath math = config.fatigue();
		FatigueState state = fatigue(villager);
		double value = math.step(state.value(), condition(villager), HOURS_PER_UPDATE);
		if (state.collapsed()) {
			if (math.recovered(value)) {
				setFatigue(villager, new FatigueState(value, false));
				FairTrade.debug("{} recovered from exhaustion", villager);
			} else {
				setFatigue(villager, new FatigueState(value, true));
			}
		} else if (value >= FatigueMath.MAX) {
			collapse(villager, level, config);
		} else if (value != state.value()) {
			setFatigue(villager, new FatigueState(value, false));
		}
	}

	private static FatigueMath.Condition condition(Villager villager) {
		if (villager.isSleeping()) {
			return FatigueMath.Condition.SLEEPING;
		} else if (villager.getBrain().isActive(Activity.REST)) {
			return FatigueMath.Condition.RESTING;
		}

		return villager.getBrain().isActive(Activity.WORK) ? FatigueMath.Condition.WORKING : FatigueMath.Condition.AWAKE;
	}

	/** The villager worked itself to exhaustion: it stops, may lose its job, and may die. */
	public static void collapse(Villager villager, ServerLevel level, FairTradeConfig.Laws config) {
		setFatigue(villager, new FatigueState(FatigueMath.MAX, true));
		Component name = villager.getDisplayName();
		BlockPos pos = villager.blockPosition();
		FairTrade.debug("{} collapsed from exhaustion", villager);

		if (config.deathEnabled && villager.getRandom().nextDouble() < config.deathChance) {
			announce(villager, level, ServerText.tr("fairtrade.laws.died", name, pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.DARK_RED));
			villager.kill(level);
			return;
		}

		boolean lostJob = villager.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE) && villager.getRandom().nextDouble() < config.loseJobChance;
		if (lostJob) {
			villager.releasePoi(MemoryModuleType.JOB_SITE);
			villager.getBrain().eraseMemory(MemoryModuleType.JOB_SITE);
		}

		String key = lostJob ? "fairtrade.laws.collapsed_lost_job" : "fairtrade.laws.collapsed";
		announce(villager, level, ServerText.tr(key, name, pos.getX(), pos.getY(), pos.getZ()).withStyle(ChatFormatting.RED));
	}

	/** Tells the players around the villager and the owner of its village's bell. */
	private static void announce(Villager villager, ServerLevel level, Component message) {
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
