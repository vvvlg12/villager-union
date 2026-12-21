package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The villagers' protest against a singing fish: a fish that woke the village on enough nights (each night counts once)
 * gets a protest the next day. The villagers it woke come out with placards of the fish struck through, stand round it
 * the way a rally pickets a prisoner's cell, and chant against it for a while. Take the fish down while they are at it
 * and they cheer. It is not one of the union's rallies: it demands nothing and boycotts nobody, it only makes fun of the
 * fish (and its owner gets an advancement for it).
 *
 * <p>Nothing of it is saved but the fish's count of nights and the day of the protest it has coming: a protest going on
 * when the game stops is simply over.
 */
public final class FishProtest {
	/** The picture on the protesters' placards. */
	public static final String PICTURE = "fish";
	/** Seconds between the chants. */
	private static final int CHANT_SECONDS = 6;
	/** Players this close to the fish hear the protest begin and end. */
	private static final double NEWS = 48.0;
	/** Fewer than this many villagers to come out: no protest yet. */
	private static final int FEWEST = 2;
	/** A protest that found nobody to come out for this many days is dropped. */
	private static final int WAIT_DAYS = 2;
	private static final Map<GlobalPos, Protest> PROTESTS = new ConcurrentHashMap<>();

	/**
	 * A protest going on.
	 *
	 * @param rallying  where its villagers stand and what they hold up, as a rally's
	 * @param until     its end, game time
	 * @param villagers who came out
	 */
	private record Protest(Union.Rallying rallying, long until, Set<UUID> villagers) {
	}

	private FishProtest() {
	}

	public static void clear() {
		PROTESTS.clear();
	}

	/**
	 * Villagers the fish woke up: one more night against it (once a night), and a protest for tomorrow once there were
	 * enough. The first of the woken says so.
	 */
	static void woken(ServerLevel level, SingingFishBlockEntity fish, @Nullable UUID culprit, Villager grumbler, long day) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		SingingFish.Memory memory = fish.memory;
		if (config.protestNights <= 0 || memory.lastWake == day) {
			return;
		}

		memory.lastWake = day;
		memory.wakeNights++;
		if (culprit != null) {
			memory.protestCulprit = culprit.toString();
		}

		if (memory.wakeNights >= config.protestNights && memory.protestDay < 0) {
			memory.protestDay = day + 1;
			Speech.say(Speech.line(grumbler, Speech.pick(SpeechLines.FISH_PROTEST_TOMORROW, grumbler.getRandom())).tone(ChatFormatting.GOLD));
		}

		fish.setChanged();
	}

	/** Once a second, from the fish: a protest due starts when the villagers are up, one going on chants and ends. */
	static void second(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, long day) {
		GlobalPos at = GlobalPos.of(level.dimension(), pos);
		Protest protest = PROTESTS.get(at);
		long now = level.getGameTime();
		if (protest != null) {
			if (now >= protest.until()) {
				end(level, pos, false);
			} else if (now % (CHANT_SECONDS * 20L) < 20) {
				chant(level, protest);
			}

			return;
		}

		SingingFish.Memory memory = fish.memory;
		if (memory.protestDay < 0 || day < memory.protestDay) {
			return;
		}

		if (day > memory.protestDay + WAIT_DAYS) {
			reset(fish);
			return;
		}

		UUID culprit = parse(memory.protestCulprit);
		if (start(level, pos, culprit, false)) {
			reset(fish);
		}
	}

	/**
	 * Starts a protest at the fish now, with the villagers near who are up and free; false with too few of them.
	 * {@code always}: a test's or the test zone's protest, which starts with anybody near, at any hour.
	 */
	public static boolean start(ServerLevel level, BlockPos pos, @Nullable UUID culprit, boolean always) {
		if (!Union.enabled()) {
			return false;
		}

		FairTradeConfig.Fish config = ConfigManager.get().fish;
		Vec3 center = Vec3.atCenterOf(pos);
		double radius = Math.max(config.wakeRadius, config.listenRadius);
		List<Villager> near = new ArrayList<>(level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(radius), v -> v.isAlive() && !v.isBaby()
			&& !v.isSleeping() && (always || !v.getBrain().isActive(Activity.REST)) && v.getTradingPlayer() == null && Union.rallying(v) == null
			&& !Contracts.isHired(v)));
		// The fish's fans stay home (but at a test's protest); its haters come out first.
		if (!always) {
			near.removeIf(v -> SingingFish.attitude(v) == SingingFish.Attitude.FAN);
		}

		if (near.size() < (always ? 1 : FEWEST)) {
			return false;
		}

		near.sort(Comparator.comparing((Villager v) -> SingingFish.attitude(v) != SingingFish.Attitude.HATER).thenComparingDouble(v -> v.distanceToSqr(center)));
		Set<UUID> villagers = new HashSet<>();
		for (Villager villager : near.subList(0, Math.min(near.size(), config.protesters))) {
			villagers.add(villager.getUUID());
			Union.PLACARD_PICTURE.set(villager, PICTURE);
		}

		ServerPlayer owner = culprit != null ? level.getServer().getPlayerList().getPlayer(culprit) : null;
		UUID against = culprit != null ? culprit : new UUID(0L, 0L);
		UnionState.Rally rally = new UnionState.Rally(against, owner != null ? owner.getScoreboardName() : "", Set.of(), 0L, true, Optional.empty(),
			Optional.empty());
		Union.Rallying rallying = new Union.Rallying(pos.immutable(), pos.immutable(), true, rally, false, null, false, null);
		PROTESTS.put(GlobalPos.of(level.dimension(), pos.immutable()), new Protest(rallying, level.getGameTime() + config.protestSeconds * 20L, villagers));
		news(level, pos, ServerText.tr("fairtrade.fish.protest.start").withStyle(ChatFormatting.GOLD));
		if (owner != null) {
			FairTradeAdvancements.award(owner, FairTradeAdvancements.MUSIC_CRITICS);
		}

		return true;
	}

	/** Whether a protest goes on at this fish. */
	public static boolean on(ServerLevel level, BlockPos pos) {
		return PROTESTS.containsKey(GlobalPos.of(level.dimension(), pos));
	}

	/**
	 * Where a villager protests against a fish now, as a rally (the union asks every second, for villagers at no rally of
	 * its own); null if it doesn't. A fish taken down ends its protest here: the villagers won.
	 */
	public static Union.@Nullable Rallying rallying(Villager villager, ServerLevel level) {
		if (PROTESTS.isEmpty()) {
			return null;
		}

		for (Map.Entry<GlobalPos, Protest> entry : PROTESTS.entrySet()) {
			GlobalPos at = entry.getKey();
			if (!at.dimension().equals(level.dimension()) || !entry.getValue().villagers().contains(villager.getUUID())) {
				continue;
			}

			if (level.isLoaded(at.pos()) && !(level.getBlockEntity(at.pos()) instanceof SingingFishBlockEntity)) {
				end(level, at.pos(), true);
				return null;
			}

			return entry.getValue().rallying();
		}

		return null;
	}

	/** Ends the protest at the fish: the villagers put their placards down; {@code won}, the fish is gone and they cheer. */
	public static void end(ServerLevel level, BlockPos pos, boolean won) {
		Protest protest = PROTESTS.remove(GlobalPos.of(level.dimension(), pos));
		if (protest == null) {
			return;
		}

		Villager cheering = null;
		for (UUID id : protest.villagers()) {
			if (level.getEntity(id) instanceof Villager villager) {
				Union.PLACARD_PICTURE.remove(villager);
				if (won) {
					villager.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.0F);
					cheering = villager;
				}
			}
		}

		if (cheering != null) {
			Speech.say(Speech.line(cheering, Speech.pick(SpeechLines.FISH_PROTEST_WON, cheering.getRandom())).tone(ChatFormatting.GREEN));
		}

		news(level, pos, ServerText.tr(won ? "fairtrade.fish.protest.won" : "fairtrade.fish.protest.over").withStyle(ChatFormatting.GRAY));
	}

	private static void chant(ServerLevel level, Protest protest) {
		List<Villager> there = new ArrayList<>();
		for (UUID id : protest.villagers()) {
			if (level.getEntity(id) instanceof Villager villager && villager.isAlive()) {
				there.add(villager);
			}
		}

		if (there.isEmpty()) {
			return;
		}

		Villager chanting = there.get(level.getRandom().nextInt(there.size()));
		Speech.say(Speech.line(chanting, Speech.pick(SpeechLines.FISH_PROTEST, chanting.getRandom())).tone(ChatFormatting.RED));
		for (Villager villager : there) {
			villager.playSound(SoundEvents.VILLAGER_NO, 0.8F, 0.9F + villager.getRandom().nextFloat() * 0.3F);
		}
	}

	private static void news(ServerLevel level, BlockPos pos, net.minecraft.network.chat.Component line) {
		for (ServerPlayer player : level.getPlayers(p -> p.distanceToSqr(Vec3.atCenterOf(pos)) < NEWS * NEWS)) {
			player.sendSystemMessage(line);
		}
	}

	private static void reset(SingingFishBlockEntity fish) {
		fish.memory.wakeNights = 0;
		fish.memory.protestDay = -1;
		fish.setChanged();
	}

	private static @Nullable UUID parse(String text) {
		try {
			return text.isEmpty() ? null : UUID.fromString(text);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
