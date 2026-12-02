package com.vvvlg.fairtrade.trust;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.TrustMath;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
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
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BellBlockEntity;

import org.jspecify.annotations.Nullable;

/**
 * Village trust: what the village at a bell thinks of each player. Mostly it is how many of the village's people are the
 * player's friends ({@link Affinity}), plus the player's deeds for the village, minus what the village's union holds
 * against them; the number maps to a step with a name ({@link TrustMath}). The bonds live on the villagers, so the
 * village's part is counted from the villagers in sight whenever a bond changes, once a day, and now and then while the
 * player is about, and kept. Nothing reads the step yet but what shows it: who may ask for a bell and the rest come next
 * (docs/design/0.5.0-trust.md).
 *
 * <p>As the union, the memory is kept in the level by the bell's position, not on the bell: breaking a bell wipes
 * nothing, and its villagers take the memory to their next bell ({@link #carry}).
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

	/** On the bell's block entity, in the 0.5.0 test builds up to dev4: read once and moved to {@link #VILLAGES}. */
	private static final Attachment<TrustMath.Village> ON_BELL = Platform.INSTANCE.attachment(FairTrade.id("village_trust"), TrustMath.Village.CODEC);
	/** On each level: what the villages of its bells think of players, by the bell's position. */
	private static final Attachment<Map<String, TrustMath.Village>> VILLAGES = Platform.INSTANCE.attachment(FairTrade.id("village_trusts"),
		Codec.unboundedMap(Codec.STRING, TrustMath.Village.CODEC));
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

	/**
	 * The village's memory at this bell, or null if there is no bell there. The first time it is asked for, the trades
	 * players made with the village before it kept standings give them a start.
	 */
	private static TrustMath.@Nullable Village village(ServerLevel level, BlockPos bell) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return null;
		}

		TrustMath.Village onBell = ON_BELL.get(entity);
		if (onBell != null) {
			ON_BELL.remove(entity);
			entity.setChanged();
			store(level, bell, onBell);
		}

		TrustMath.Village kept = kept(level, bell);
		TrustMath.Village village = kept != null ? kept : TrustMath.Village.NEW;
		// A bell stands here (again): it is not gone any more.
		TrustMath.Village here = village.goneSince(-1L);
		if (!here.seeded()) {
			here = regarded(seeded(here, Union.at(level, bell), Days.today(level)), Laws.villageLaws(level, bell), Days.today(level));
		}

		if (!here.equals(village)) {
			store(level, bell, here);
		}

		return here;
	}

	/** The memory with the trades of the union's patrons counted in, if they were not yet. */
	private static TrustMath.Village seeded(TrustMath.Village village, @Nullable UnionState union, long today) {
		if (village.seeded()) {
			return village;
		}

		TrustMath math = ConfigManager.get().trust.math();
		Map<String, TrustMath.Standing> players = new HashMap<>(village.players());
		if (union != null) {
			union.patrons().forEach((id, patron) -> {
				double deeds = math.patronDeeds(patron.trades());
				if (deeds > 0.0 && !players.containsKey(id.toString())) {
					players.put(id.toString(), new TrustMath.Standing(patron.name(), deeds, 0.0, -1L, TrustMath.Step.STRANGER, today));
				}
			});
		}

		return new TrustMath.Village(true, village.adults(), players, village.goneDay(), village.penances(), village.scars(), village.gifts());
	}

	/**
	 * The memory with the bell's keepers of before known: whoever owns the bell when the village first keeps standings
	 * (a world from an older version) starts no lower than ownership.owner_step, its council no lower than council_step.
	 */
	private static TrustMath.Village regarded(TrustMath.Village village, @Nullable VillageLaws laws, long today) {
		if (laws == null || laws.owner().isEmpty()) {
			return village;
		}

		FairTradeConfig config = ConfigManager.get();
		TrustMath math = config.trust.math();
		for (VillageLaws.Member member : laws.council()) {
			village = village.withRegard(member.id().toString(), member.name(), regard(math, config.ownership.councilStep), today);
		}

		return village.withRegard(laws.owner().get().toString(), laws.ownerName(), regard(math, config.ownership.ownerStep), today);
	}

	/** The trust a step starts from, to be given as a floor; nothing for a stranger or an outcast. */
	private static double regard(TrustMath math, TrustMath.Step step) {
		return step.ordinal() <= TrustMath.Step.STRANGER.ordinal() ? 0.0 : Math.max(0.0, math.threshold(step));
	}

	/**
	 * Makes the village's memory now if it was not made yet. Called before the bell's laws change, so that only those who
	 * kept the bell before the village kept standings are regarded for it, not one who takes it afterwards.
	 */
	public static void settle(ServerLevel level, BlockPos bell) {
		if (enabled()) {
			village(level, bell);
		}
	}

	/** The village's memory at this bell (made, and moved off the bell, as needed); null if no bell stands there. */
	static TrustMath.@Nullable Village memory(ServerLevel level, BlockPos bell) {
		return village(level, bell);
	}

	/** Keeps the village's memory at this bell. */
	static void keep(ServerLevel level, BlockPos bell, TrustMath.Village village) {
		store(level, bell, village);
	}

	private static TrustMath.@Nullable Village kept(ServerLevel level, BlockPos bell) {
		return VILLAGES.getOrElse(level, Map.of()).get(key(bell));
	}

	/** Keeps the memory of the bell there in the level; null drops it. */
	private static void store(ServerLevel level, BlockPos bell, TrustMath.@Nullable Village village) {
		Map<String, TrustMath.Village> villages = new HashMap<>(VILLAGES.getOrElse(level, Map.of()));
		if (village == null) {
			if (villages.remove(key(bell)) == null) {
				return;
			}
		} else {
			villages.put(key(bell), village);
		}

		VILLAGES.set(level, villages.isEmpty() ? null : villages);
	}

	private static String key(BlockPos bell) {
		return Long.toString(bell.asLong());
	}

	/**
	 * A villager whose bell is gone took another (see {@link com.vvvlg.fairtrade.laws.BellLink}): what the village
	 * thought of players at the old bell goes to the new one ({@link TrustMath#merge}). Called before the union goes
	 * ({@link Union#carry}), while the old bell's patrons are still there to be counted in. True once done, or nothing to
	 * do; false while the old spot isn't loaded, to try again later.
	 */
	public static boolean carry(ServerLevel level, GlobalPos from, BlockPos to) {
		ServerLevel fromLevel = level.getServer().getLevel(from.dimension());
		if (fromLevel == null) {
			return true;
		}

		if (!fromLevel.isLoaded(from.pos())) {
			return false;
		}

		TrustMath.Village left = kept(fromLevel, from.pos());
		UnionState union = Union.kept(fromLevel, from.pos());
		if (left == null && union == null || fromLevel.getBlockEntity(from.pos()) instanceof BellBlockEntity) {
			// Nothing left there, or the bell still stands (the villager just took to another one).
			return true;
		}

		TrustMath.Village there = village(level, to);
		if (there == null) {
			return true;
		}

		long today = Days.today(level);
		TrustMath.Village brought = seeded(left != null ? left : TrustMath.Village.NEW, union, today);
		store(fromLevel, from.pos(), null);
		store(level, to, ConfigManager.get().trust.math().merge(there, brought, today));
		return true;
	}

	/**
	 * Once in a while: the memories kept where a bell was and is no longer (its spot loaded, no bell there) are marked,
	 * and dropped after lost_bell_days, as the unions are; their villagers had time to take them to another bell.
	 */
	public static void forgetLostBells(MinecraftServer server) {
		int days = ConfigManager.get().rallies.lostBellDays;
		for (ServerLevel level : server.getAllLevels()) {
			Map<String, TrustMath.Village> villages = VILLAGES.get(level);
			if (villages == null) {
				continue;
			}

			long today = Days.today(level);
			for (Map.Entry<String, TrustMath.Village> entry : villages.entrySet()) {
				BlockPos bell = BlockPos.of(Long.parseLong(entry.getKey()));
				if (!level.isLoaded(bell) || level.getBlockEntity(bell) instanceof BellBlockEntity) {
					continue;
				}

				TrustMath.Village village = entry.getValue();
				if (village.players().isEmpty() || village.goneDay() >= 0L && today - village.goneDay() > days) {
					store(level, bell, null);
				} else if (village.goneDay() < 0L) {
					store(level, bell, village.goneSince(today));
				}
			}
		}
	}

	private static int grievance(ServerLevel level, BlockPos bell, UUID player) {
		UnionState union = Union.at(level, bell);
		UnionState.Grievance grievance = union != null ? union.grievances().get(player) : null;
		return grievance != null ? grievance.points() : 0;
	}

	/**
	 * A village that knows a player, for the tablet's "Villages" page.
	 *
	 * @param level  the bell's level
	 * @param bell   the village's bell
	 * @param view   the player's standing there
	 */
	public record Known(ServerLevel level, BlockPos bell, View view) {
	}

	/**
	 * Every village that keeps a standing for the player, in every level, whose bell still stands: the standing as last
	 * counted (the villagers of a far village are not loaded to count it again), the deeds faded to today, and what the
	 * union keeps against the player there.
	 */
	public static List<Known> known(ServerPlayer player) {
		if (!enabled()) {
			return List.of();
		}

		TrustMath math = ConfigManager.get().trust.math();
		String key = player.getUUID().toString();
		List<Known> known = new ArrayList<>();
		for (ServerLevel level : player.level().getServer().getAllLevels()) {
			long today = Days.today(level);
			for (Map.Entry<String, TrustMath.Village> entry : VILLAGES.getOrElse(level, Map.of()).entrySet()) {
				TrustMath.Village village = entry.getValue();
				TrustMath.Standing standing = village.players().get(key);
				if (standing == null || village.goneDay() >= 0L) {
					continue;
				}

				BlockPos bell = BlockPos.of(Long.parseLong(entry.getKey()));
				UnionState union = Union.kept(level, bell);
				UnionState.Grievance grievance = union != null ? union.grievances().get(player.getUUID()) : null;
				known.add(new Known(level, bell, view(math, village, math.faded(standing, today), grievance != null ? grievance.points() : 0)));
			}
		}

		return known;
	}

	private static View view(TrustMath math, TrustMath.Village village, TrustMath.Standing standing, int grievance) {
		double trust = math.trust(standing, grievance);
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
		long today = Days.today(level);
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
		TrustMath.Village village = enabled() ? village(level, bell) : null;
		if (village == null) {
			return null;
		}

		TrustMath math = ConfigManager.get().trust.math();
		long today = Days.today(level);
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
		double trust = math.trust(standing, grievance);
		TrustMath.Step step = math.step(trust, standing.step(), standing.deeds(), grievance);
		// Taken back after a penance: the step stays low for the scar's days.
		if (village.scarred(key, today)) {
			step = Outcasts.cap(step);
		}
		standing = standing.withStep(step);

		TrustMath.Village result = counted.with(key, standing);
		if (!result.equals(village)) {
			store(level, bell, result);
		}

		if (step != old.step() && near) {
			announce(level, online, adults, old.step(), step);
		}

		if (step != old.step() && online != null) {
			awards(online, step);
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

	/** The advancements for a step reached: every step up to it, and being One of us to two villages. */
	private static void awards(ServerPlayer player, TrustMath.Step step) {
		if (step == TrustMath.Step.OUTCAST) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.OUTCAST);
			return;
		}

		List<net.minecraft.resources.Identifier> earned = List.of(FairTradeAdvancements.ACQUAINTANCE, FairTradeAdvancements.REGULAR,
			FairTradeAdvancements.ONE_OF_US, FairTradeAdvancements.KEEPER);
		for (int i = 0; i < earned.size() && step.ordinal() >= TrustMath.Step.ACQUAINTANCE.ordinal() + i; i++) {
			FairTradeAdvancements.award(player, earned.get(i));
		}

		if (step.ordinal() >= TrustMath.Step.ONE_OF_US.ordinal()
			&& known(player).stream().filter(village -> village.view().step().ordinal() >= TrustMath.Step.ONE_OF_US.ordinal()).count() >= 2) {
			FairTradeAdvancements.award(player, FairTradeAdvancements.TWO_VILLAGES);
		}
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
		if (village == null) {
			return;
		}

		// The village knows it is one short, whoever is in sight.
		store(level, bell, village.lost());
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
		TrustMath.Village village = enabled() ? village(level, bell) : null;
		if (village == null) {
			return null;
		}

		TrustMath math = ConfigManager.get().trust.math();
		String key = player.getUUID().toString();
		TrustMath.Standing standing = math.deed(math.visited(village.standing(key), Days.today(level)), amount).withName(player.getScoreboardName());
		// Kept even if nothing else is known of the player yet: the count that follows drops what is empty.
		store(level, bell, village.withPlayers(with(village.players(), key, standing)));
		return refresh(level, bell, player.getUUID(), player, null);
	}

	/** For testing: puts a floor of this trust under the player at this village (0 takes it away), and counts the standing afresh. */
	public static @Nullable View grant(ServerLevel level, BlockPos bell, ServerPlayer player, double floor) {
		TrustMath.Village village = enabled() ? village(level, bell) : null;
		if (village == null) {
			return null;
		}

		String key = player.getUUID().toString();
		TrustMath.Standing standing = village.standing(key).withName(player.getScoreboardName()).withFloor(floor, Days.today(level));
		store(level, bell, village.with(key, standing));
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
