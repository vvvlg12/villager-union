package com.vvvlg.fairtrade.trust;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.LeisureMath;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;
import com.vvvlg.fairtrade.union.UnionState;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import org.jspecify.annotations.Nullable;

/**
 * Village trust: what the village at a bell thinks of each player, kept on the bell. Mostly it is how many of the
 * village's people are the player's friends ({@link Affinity}), plus the player's deeds for the village, minus what the
 * village's union holds against them; the number maps to a step with a name ({@link TrustMath}). The bonds live on the
 * villagers, so the village's part is counted from the villagers in sight whenever a bond changes, once a day, and now
 * and then while the player is about, and kept. Nothing reads the step yet but what shows it: who may ask for a bell and
 * the rest come next (docs/design/0.5.0-trust.md).
 */
public final class VillageTrust {
	/** How near the bell a player counts as being at the village: the same reach the village's villagers are found in. */
	public static final double REACH = Union.VILLAGE_RADIUS;
	/** How often, in ticks, a village looks at the players about it. */
	private static final long LOOK_EVERY = 200L;
	/** How near the bell somebody must stand for the whole village to count as in sight. */
	private static final double WHOLE_VILLAGE = 48.0;

	/**
	 * In the data a looked-at bell sends to Jade, for the player who looks: the step, how far it is on the way to the
	 * next one in percent, and trust itself in creative mode.
	 */
	public static final String STEP = "fairtrade_trust_step";
	public static final String PROGRESS = "fairtrade_trust_progress";
	public static final String TRUST = "fairtrade_trust";

	private static final Attachment<TrustMath.Village> VILLAGE = Platform.INSTANCE.attachment(FairTrade.id("village_trust"), TrustMath.Village.CODEC);
	/** When each village last looked at the players about it, in game time. */
	private static final Map<GlobalPos, Long> LOOKED = new HashMap<>();

	private VillageTrust() {
	}

	/** Loads the class, which registers the attachment type. */
	public static void init() {
	}

	public static void clear() {
		LOOKED.clear();
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.trust.enabled;
	}

	/**
	 * A player's standing with a village, as shown.
	 *
	 * @param standing   what the village keeps
	 * @param trust      the number
	 * @param step       the step the player holds
	 * @param progress   how far trust is on the way to the next step, 0 to 1
	 * @param grievance  the union's points against the player
	 * @param adults     the village's grown-up villagers, as last counted
	 */
	public record View(TrustMath.Standing standing, double trust, TrustMath.Step step, double progress, int grievance, int adults) {
	}

	private static long today(ServerLevel level) {
		return LeisureMath.day(level.getOverworldClockTime());
	}

	/**
	 * The village's memory at this bell, or null if there is no bell there. The first time it is asked for, the trades
	 * players made with the village before it kept standings give them a start.
	 */
	private static TrustMath.@Nullable Village village(ServerLevel level, BlockPos bell) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return null;
		}

		TrustMath.Village village = VILLAGE.getOrElse(entity, TrustMath.Village.NEW);
		if (village.seeded()) {
			return village;
		}

		TrustMath math = ConfigManager.get().trust.math();
		Map<String, TrustMath.Standing> players = new HashMap<>(village.players());
		UnionState union = Union.at(level, bell);
		if (union != null) {
			long today = today(level);
			union.patrons().forEach((id, patron) -> {
				double deeds = math.patronDeeds(patron.trades());
				if (deeds > 0.0 && !players.containsKey(id.toString())) {
					players.put(id.toString(), new TrustMath.Standing(patron.name(), deeds, 0.0, -1L, TrustMath.Step.STRANGER, today));
				}
			});
		}

		TrustMath.Village seeded = new TrustMath.Village(true, village.adults(), players);
		save(entity, seeded);
		return seeded;
	}

	private static void save(BellBlockEntity entity, TrustMath.Village village) {
		VILLAGE.set(entity, village);
		entity.setChanged();
	}

	private static int grievance(ServerLevel level, BlockPos bell, UUID player) {
		UnionState union = Union.at(level, bell);
		UnionState.Grievance grievance = union != null ? union.grievances().get(player) : null;
		return grievance != null ? grievance.points() : 0;
	}

	private static View view(TrustMath math, TrustMath.Village village, TrustMath.Standing standing, int grievance) {
		double trust = math.trust(standing.bonds(), standing.deeds(), grievance);
		return new View(standing, trust, standing.step(), math.progress(trust, standing.step()), grievance, village.adults());
	}

	/**
	 * A player's standing with the village at this bell as it was last counted; counted afresh if that was not today.
	 * Null if trust is off or there is no bell.
	 */
	public static @Nullable View view(ServerLevel level, BlockPos bell, Player player) {
		if (!enabled()) {
			return null;
		}

		TrustMath.Village village = village(level, bell);
		if (village == null) {
			return null;
		}

		TrustMath math = ConfigManager.get().trust.math();
		long today = today(level);
		TrustMath.Standing standing = village.standing(player.getUUID().toString());
		if (standing.bondsDay() != today && !standing.isEmpty() || standing != math.faded(standing, today)) {
			return refresh(level, bell, player.getUUID(), player instanceof ServerPlayer online ? online : null, null);
		}

		return view(math, village, standing, grievance(level, bell, player.getUUID()));
	}

	/**
	 * Counts a player's standing with the village afresh from the villagers in sight, saves it, and tells the player if
	 * the step changed. Null if trust is off or there is no bell.
	 *
	 * @param online  the player if they are on the server, for their name, their whereabouts and the news
	 * @param except  a villager to leave out (one that is just going), or null
	 */
	public static @Nullable View refresh(ServerLevel level, BlockPos bell, UUID player, @Nullable ServerPlayer online, @Nullable Villager except) {
		if (!enabled() || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return null;
		}

		TrustMath.Village village = village(level, bell);
		if (village == null) {
			return null;
		}

		TrustMath math = ConfigManager.get().trust.math();
		long today = today(level);
		String key = player.toString();
		List<Villager> adults = new ArrayList<>(Union.villagersOf(level, bell));
		adults.removeIf(villager -> villager.isBaby() || villager == except);
		// With somebody by the bell the whole village is in sight, and the count may go down as well as up.
		boolean whole = level.players().stream().anyMatch(somebody -> !somebody.isSpectator() && somebody.blockPosition().closerThan(bell, WHOLE_VILLAGE));
		TrustMath.Village counted = village.counted(adults.size(), whole);

		double cap = ConfigManager.get().affinity.cap;
		List<Double> bonds = new ArrayList<>(adults.size());
		for (Villager villager : adults) {
			bonds.add(Affinity.enabled() ? Affinity.points(villager, player) / cap * 100.0 : 0.0);
		}

		TrustMath.Standing old = village.standing(key);
		boolean near = online != null && online.level() == level && online.blockPosition().closerThan(bell, REACH);
		TrustMath.Standing standing = near ? math.visited(old, today) : math.faded(old, today);
		if (online != null) {
			standing = standing.withName(online.getScoreboardName());
		}

		double value = math.bonds(bonds, counted.adults());
		// With a part of the village out of sight the count can only be short: what was counted before is not lowered.
		if (adults.size() < counted.adults() && old.bondsDay() >= 0L) {
			value = Math.max(value, old.bonds());
		}

		standing = standing.withBonds(value, today);
		int grievance = grievance(level, bell, player);
		double trust = math.trust(standing.bonds(), standing.deeds(), grievance);
		TrustMath.Step step = math.step(trust, standing.step(), standing.deeds(), grievance);
		standing = standing.withStep(step);

		TrustMath.Village result = counted.with(key, standing);
		if (!result.equals(village)) {
			save(entity, result);
		}

		if (step != old.step() && near) {
			announce(level, online, adults, old.step(), step);
		}

		return view(math, result, standing, grievance);
	}

	/** A step gained or lost: the nearest villager shows it, and a line over the hotbar names the step. No words spoken. */
	private static void announce(ServerLevel level, ServerPlayer player, List<Villager> adults, TrustMath.Step old, TrustMath.Step step) {
		boolean up = step.ordinal() > old.ordinal();
		adults.stream().min(Comparator.comparingDouble(player::distanceToSqr)).filter(villager -> villager.distanceToSqr(player) < 32.0 * 32.0).ifPresent(villager -> {
			villager.makeSound(up ? SoundEvents.VILLAGER_YES : SoundEvents.VILLAGER_NO);
			if (up) {
				level.sendParticles(ParticleTypes.HAPPY_VILLAGER, villager.getX(), villager.getEyeY() + 0.4, villager.getZ(), 6, 0.3, 0.2, 0.3, 0.0);
			}
		});
		player.sendOverlayMessage(ServerText.tr(up ? "fairtrade.trust.up" : "fairtrade.trust.down", ServerText.tr("fairtrade.trust.step." + step.key()))
			.withStyle(up ? ChatFormatting.GREEN : ChatFormatting.GRAY));
		FairTrade.debug("{} is now {} to the village (was {})", player.getScoreboardName(), step, old);
	}

	/** A villager's bond with a player changed: its village counts that player again. */
	public static void onBond(Villager villager, UUID player) {
		if (!enabled() || !(villager.level() instanceof ServerLevel level)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell != null) {
			refresh(level, bell, player, level.getServer().getPlayerList().getPlayer(player), null);
		}
	}

	/** A villager died or turned into something else: its friendships are gone, and its village counts everyone it knows again. */
	public static void gone(Entity entity) {
		if (!enabled() || !(entity instanceof Villager villager) || villager.isBaby() || !(villager.level() instanceof ServerLevel level)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		TrustMath.Village village = bell != null ? village(level, bell) : null;
		if (village == null || !(level.getBlockEntity(bell) instanceof BellBlockEntity holder)) {
			return;
		}

		// The village knows it is one short, whoever is in sight.
		save(holder, village.lost());
		for (String key : List.copyOf(village.players().keySet())) {
			UUID player;
			try {
				player = UUID.fromString(key);
			} catch (IllegalArgumentException e) {
				continue;
			}

			if (Affinity.points(villager, player) > 0.0) {
				refresh(level, bell, player, level.getServer().getPlayerList().getPlayer(player), villager);
			}
		}
	}

	/**
	 * Once a second for each villager: now and then its village looks at the players about it, so that a visit is
	 * counted, a grievance shows in the step, and a day's cooling is taken in.
	 */
	public static void tick(Villager villager, ServerLevel level) {
		if (!enabled() || villager.isBaby() || villager.tickCount % 20 != 0) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null) {
			return;
		}

		GlobalPos village = GlobalPos.of(level.dimension(), bell);
		long now = level.getGameTime();
		Long looked = LOOKED.get(village);
		if (looked != null && now - looked < LOOK_EVERY && now >= looked) {
			return;
		}

		LOOKED.put(village, now);
		for (ServerPlayer player : level.players()) {
			if (!player.isSpectator() && player.blockPosition().closerThan(bell, REACH)) {
				refresh(level, bell, player.getUUID(), player, null);
			}
		}
	}

	/**
	 * Adds to (or takes from) what a player did for the village at this bell.
	 *
	 * @return the standing after it, or null if trust is off or there is no bell
	 */
	public static @Nullable View deed(ServerLevel level, BlockPos bell, ServerPlayer player, double amount) {
		if (!enabled() || !(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return null;
		}

		TrustMath.Village village = village(level, bell);
		if (village == null) {
			return null;
		}

		TrustMath math = ConfigManager.get().trust.math();
		String key = player.getUUID().toString();
		TrustMath.Standing standing = math.deed(math.visited(village.standing(key), today(level)), amount).withName(player.getScoreboardName());
		// Kept even if nothing else is known of the player yet: the count that follows drops what is empty.
		save(entity, new TrustMath.Village(village.seeded(), village.adults(), with(village.players(), key, standing)));
		return refresh(level, bell, player.getUUID(), player, null);
	}

	private static Map<String, TrustMath.Standing> with(Map<String, TrustMath.Standing> players, String key, TrustMath.Standing standing) {
		Map<String, TrustMath.Standing> result = new HashMap<>(players);
		result.put(key, standing);
		return result;
	}

	/**
	 * What a bell tells the player who looks at it (Jade): that player's step with its village and how far the next one
	 * is, never anybody else's, and the number if the viewer is in creative mode. Nothing for a bell with no villagers.
	 */
	public static void describe(CompoundTag data, ServerLevel level, BlockPos bell, @Nullable Player viewer) {
		View view = viewer != null ? view(level, bell, viewer) : null;
		if (view == null || view.adults() <= 0) {
			return;
		}

		data.putString(STEP, view.step().key());
		data.putInt(PROGRESS, (int) Math.round(view.progress() * 100.0));
		if (viewer.isCreative()) {
			data.putInt(TRUST, (int) Math.floor(view.trust()));
		}
	}
}
