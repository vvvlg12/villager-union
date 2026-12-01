package com.vvvlg.fairtrade.trust;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.ElderMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import org.jspecify.annotations.Nullable;

/**
 * The village elder: one villager per bell, the most experienced one with a job ({@link ElderMath#choose}). Kept in the
 * level by the bell's position, as the union and trust are. The villagers of a bell look at their elder now and then
 * between them: one gone (dead, turned, hired away, without its job) or long unseen gives way to the next, and the
 * players about the bell are told. Being elder is an extra, not a job: the villager keeps its work. It shows by a
 * trickle of sparkles over its head and a line in Jade, and sneaking with an empty hand on it opens its slate
 * ({@link ElderSlate}).
 */
public final class Elders {
	/** On each level: the elder of each bell, by the bell's position. */
	private static final Attachment<Map<String, ElderMath.Elder>> ELDERS = Platform.INSTANCE.attachment(FairTrade.id("elders"),
		Codec.unboundedMap(Codec.STRING, ElderMath.Elder.CODEC));
	/** How often, in ticks, a village looks at its elder. */
	private static final long LOOK_EVERY = 100L;
	/** Ticks between two trickles of sparkles over an elder. */
	private static final int SPARKLE_EVERY = 60;
	/** Players this close to the bell hear of a new elder. */
	private static final double NEWS_RADIUS = 48.0;
	/** In the data a looked-at villager sends to Jade: it is its village's elder. */
	public static final String JADE_ELDER = "fairtrade_elder";

	/** When each village last looked at its elder, in game time (not saved). */
	private static final Map<GlobalPos, Long> LOOKED = new HashMap<>();

	private Elders() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static void clear() {
		LOOKED.clear();
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.elder.enabled;
	}

	/** The elder kept for this bell, or null. */
	public static ElderMath.@Nullable Elder at(ServerLevel level, BlockPos bell) {
		return ELDERS.getOrElse(level, Map.of()).get(key(bell));
	}

	/** Whether this villager is the elder of its village. */
	public static boolean isElder(Villager villager, ServerLevel level) {
		if (!enabled() || villager.isBaby()) {
			return false;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		ElderMath.Elder elder = bell != null ? at(level, bell) : null;
		return elder != null && elder.id().equals(villager.getUUID());
	}

	/** The elder of this bell if it is loaded and alive here, else null. */
	public static @Nullable Villager loaded(ServerLevel level, BlockPos bell) {
		ElderMath.Elder elder = enabled() ? at(level, bell) : null;
		return elder != null && level.getEntity(elder.id()) instanceof Villager villager && villager.isAlive() ? villager : null;
	}

	/** What to call the elder: its name if it is loaded, else the name kept. */
	public static Component name(ServerLevel level, ElderMath.Elder elder) {
		if (level.getEntity(elder.id()) instanceof Villager villager) {
			return title(villager);
		}

		return elder.name().startsWith("entity.") ? ServerText.tr(elder.name()) : Component.literal(elder.name());
	}

	/** The villager's name, or its profession. */
	public static Component title(Villager villager) {
		return villager.hasCustomName() ? villager.getDisplayName() : villager.getVillagerData().profession().value().name();
	}

	/** What is kept to name it by while it is not loaded: its name, or the translation key of its profession. */
	private static String keptName(Villager villager) {
		if (villager.hasCustomName() && villager.getCustomName() != null) {
			return villager.getCustomName().getString();
		}

		Component profession = villager.getVillagerData().profession().value().name();
		return profession.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents translatable ? translatable.getKey()
			: profession.getString();
	}

	/** A villager fit to be elder: grown up, with a profession, not hired away. */
	private static boolean fit(Villager villager) {
		return villager.isAlive() && !villager.isBaby() && !Contracts.isHired(villager)
			&& !villager.getVillagerData().profession().is(VillagerProfession.NONE) && !villager.getVillagerData().profession().is(VillagerProfession.NITWIT);
	}

	/**
	 * Once a second for each villager: now and then its village looks at its elder, and the elder trickles sparkles for
	 * the players about.
	 */
	public static void tick(Villager villager, ServerLevel level) {
		if (!enabled() || villager.isBaby() || villager.tickCount % 20 != 0) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null) {
			return;
		}

		ElderCall.tick(villager, level, bell);
		GlobalPos village = GlobalPos.of(level.dimension(), bell);
		long now = level.getGameTime();
		Long looked = LOOKED.get(village);
		if (looked == null || now - looked >= LOOK_EVERY || now < looked) {
			LOOKED.put(village, now);
			update(level, bell);
		}

		if (ConfigManager.get().elder.particles && villager.tickCount % SPARKLE_EVERY == 0 && isElder(villager, level)) {
			level.sendParticles(ParticleTypes.WAX_ON, villager.getX(), villager.getEyeY() + 0.7, villager.getZ(), 2, 0.2, 0.1, 0.2, 0.0);
		}
	}

	/**
	 * Looks at the village's elder: seen, the day is kept; gone or unfit, or long unseen while others are, the next one is
	 * chosen. Also chooses the first one.
	 */
	public static ElderMath.@Nullable Elder update(ServerLevel level, BlockPos bell) {
		if (!enabled()) {
			return null;
		}

		long today = Days.today(level);
		List<Villager> villagers = new ArrayList<>(Union.villagersOf(level, bell));
		ElderMath.Elder elder = at(level, bell);
		if (elder != null) {
			Optional<Villager> found = villagers.stream().filter(v -> v.getUUID().equals(elder.id())).findFirst();
			if (found.isPresent() && fit(found.get())) {
				ElderMath.Elder seen = elder.seenOn(today, keptName(found.get()));
				if (seen != elder) {
					store(level, bell, seen);
				}

				return seen;
			}

			// Loaded but no longer fit (hired away, without its job, grown into another village), or long unseen.
			boolean unfit = found.isPresent() || level.getEntity(elder.id()) instanceof Villager loaded && loaded.isAlive();
			if (!unfit && !ElderMath.lapsed(elder, today, ConfigManager.get().elder.absentDays)) {
				return elder;
			}
		}

		List<ElderMath.Candidate> candidates = new ArrayList<>();
		for (Villager villager : villagers) {
			if (fit(villager)) {
				candidates.add(new ElderMath.Candidate(villager.getUUID(), villager.getVillagerData().level(), villager.getVillagerXp()));
			}
		}

		Optional<UUID> chosen = ElderMath.choose(candidates);
		if (chosen.isEmpty()) {
			// Nobody to take over: an elder that is only away is kept.
			return elder;
		}

		Villager next = villagers.stream().filter(v -> v.getUUID().equals(chosen.get())).findFirst().orElseThrow();
		ElderMath.Elder chosenElder = new ElderMath.Elder(next.getUUID(), keptName(next), today, today);
		store(level, bell, chosenElder);
		announce(level, bell, next);
		return chosenElder;
	}

	/** Players about the bell hear who the new elder is. */
	private static void announce(ServerLevel level, BlockPos bell, Villager elder) {
		Component line = ServerText.tr("fairtrade.elder.new", bell.getX(), bell.getZ(), title(elder)).withStyle(ChatFormatting.GOLD);
		for (ServerPlayer player : level.players()) {
			if (player.blockPosition().closerThan(bell, NEWS_RADIUS)) {
				player.sendSystemMessage(line);
			}
		}

		FairTrade.debug("{} is now the elder of the village at {}", elder, bell);
	}

	/** A villager died or turned into something else: if it was an elder, its village chooses the next one at once. */
	public static void gone(Entity entity) {
		if (!enabled() || !(entity instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		ElderMath.Elder elder = bell != null ? at(level, bell) : null;
		if (elder != null && elder.id().equals(villager.getUUID())) {
			store(level, bell, null);
			LOOKED.remove(GlobalPos.of(level.dimension(), bell));
		}
	}

	/** Once in a while: the elders kept where a bell is no longer (its spot loaded) are dropped; the villagers choose again. */
	public static void forgetLostBells(MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			Map<String, ElderMath.Elder> elders = ELDERS.get(level);
			if (elders == null) {
				continue;
			}

			for (String key : List.copyOf(elders.keySet())) {
				BlockPos bell = BlockPos.of(Long.parseLong(key));
				if (level.isLoaded(bell) && !(level.getBlockEntity(bell) instanceof BellBlockEntity)) {
					store(level, bell, null);
				}
			}
		}
	}

	/** Whether to tell Jade this villager is its village's elder. */
	public static void describe(net.minecraft.nbt.CompoundTag data, Villager villager, ServerLevel level) {
		if (isElder(villager, level)) {
			data.putBoolean(JADE_ELDER, true);
		}
	}

	private static void store(ServerLevel level, BlockPos bell, ElderMath.@Nullable Elder elder) {
		Map<String, ElderMath.Elder> elders = new HashMap<>(ELDERS.getOrElse(level, Map.of()));
		if (elder == null) {
			if (elders.remove(key(bell)) == null) {
				return;
			}
		} else {
			elders.put(key(bell), elder);
		}

		ELDERS.set(level, elders.isEmpty() ? null : elders);
	}

	private static String key(BlockPos bell) {
		return Long.toString(bell.asLong());
	}
}
