package com.vvvlg.fairtrade.union;

import com.mojang.serialization.Codec;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.calendar.Days;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.TraderAssessment;
import com.vvvlg.fairtrade.core.TraderState;
import com.vvvlg.fairtrade.core.WorkSchedule;
import com.vvvlg.fairtrade.crafting.WorkAnimation;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.PersonalSchedule;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.platform.Attachment;
import com.vvvlg.fairtrade.platform.Platform;
import com.vvvlg.fairtrade.speech.ChantSchedule;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.speech.SpeechStyle;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.trader.ConfinementCheck;
import com.vvvlg.fairtrade.village.Ranks;
import com.vvvlg.fairtrade.village.Villages;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The villagers' union. A village (its bell) holds it against a player who trades with its villagers kept locked up
 * or in a boat, kills them, works them into sick leave with a schedule they set, or locks up its children near them.
 * Once it holds enough against a player it warns them, and the next working day the villagers rally: at the bell, or
 * round the prisoner's cell, the children running round them. While they rally the village trades with nobody. The rally ends when the player puts things right, when somebody pays
 * the union off at the bell, or with the working day; rallies ignored often enough end in a boycott of that player.
 * Ignored rallies escalate: the picketers break the prisoner out themselves ({@link Breakout}), and the village's iron
 * golem gives the player a warning blow ({@link GolemWarning}).
 *
 * <p>A village with nothing to complain about now and then gathers at the bell the other way round: to thank the player
 * who trades with it most, with a small gift, once they come to the bell.
 *
 * <p>Nothing ticks on its own: the villagers of a village bring their union up to date once a second between them.
 */
public final class Union {
	/**
	 * On the bell's block entity, before 0.4.2: read once and moved to {@link #UNIONS} (see {@link #peek}). Registered
	 * even with rallies off, so saved data survives.
	 */
	public static final Attachment<UnionState> STATE = Platform.INSTANCE.attachment(FairTrade.id("union"), UnionState.CODEC);
	/**
	 * On each level: the unions of its bells, by the bell's position (since 0.4.2). Kept apart from the bell, so breaking
	 * a bell and putting one up again doesn't wipe what the village holds against players; a bell gone, its villagers
	 * take the union to their next bell (see {@link #carry}).
	 */
	private static final Attachment<Map<String, UnionState>> UNIONS = Platform.INSTANCE.attachment(FairTrade.id("unions"),
		Codec.unboundedMap(Codec.STRING, UnionState.CODEC));
	/** On a villager taking part in a rally now (not saved: the next update sets it again). */
	private static final Attachment<Rallying> RALLYING = Platform.INSTANCE.attachment(FairTrade.id("rallying"), null);
	/** Day by player, saved with a villager (since 0.4.2: a restart no longer lets the once-a-day limits count again). */
	private static final Codec<Map<UUID, Long>> DAYS = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG);
	/** On a villager: the day each player last traded with it while it was kept locked up. */
	private static final Attachment<Map<UUID, Long>> PRISONER_TRADES = Platform.INSTANCE.attachment(FairTrade.id("prisoner_trades"), DAYS);
	/** On a villager: the day each player last hit it, so a hit is held against them once a day. */
	private static final Attachment<Map<UUID, Long>> HITS = Platform.INSTANCE.attachment(FairTrade.id("hits"), DAYS);
	/** On a villager: the day each player last wrecked its home, so it is held against them once a day. */
	private static final Attachment<Map<UUID, Long>> WRECKED = Platform.INSTANCE.attachment(FairTrade.id("homes_wrecked"), DAYS);
	/** On a villager: the last player to put a block close to it (saved; see {@link #placedBlock}). */
	private static final Attachment<ChildTrace> BUILT_NEAR = Platform.INSTANCE.attachment(FairTrade.id("built_near"), ChildTrace.CODEC);
	/** On a boat or a minecart: the player who put it down (saved). */
	private static final Attachment<ChildTrace> PLACED_BY = Platform.INSTANCE.attachment(FairTrade.id("placed_by"), ChildTrace.CODEC);
	/** When each rally going on started (game time; not saved): it ends after rally_max_minutes, the clock stopped or not. */
	private static final Map<GlobalPos, Long> RALLY_SINCE = new HashMap<>();
	/** How far from a broken bed or workstation the villager that claimed it is looked for. */
	private static final double HOME_SEARCH = 48.0;
	/** On a child of a village (not saved): what the union saw of it, see {@link #watchChildren}. */
	private static final Attachment<ChildWatch> CHILD_WATCH = Platform.INSTANCE.attachment(FairTrade.id("child_watch"), null);
	/** On a villager of the rally demo (not saved): the picture its placard shows, whatever its id would pick. */
	public static final Attachment<String> PLACARD_PICTURE = Platform.INSTANCE.attachment(FairTrade.id("placard_picture"), null);

	/** Villagers this far from their bell still count as its village's (as for the village market). */
	public static final double VILLAGE_RADIUS = 128.0;
	/** Players this close to the bell hear how a rally goes. */
	private static final double NEWS_RADIUS = 48.0;
	/** A chant is a villager's cry this loud (heard further than one), a little higher or lower each time. */
	private static final float CHANT_VOLUME = 1.6F;
	private static final float CHANT_PITCH_LOW = 0.85F;
	private static final float CHANT_PITCH_HIGH = 1.15F;
	private static final int UPDATE_INTERVAL = 20;
	private static final int CHECK_SECONDS = 5;
	private static final int HAND_SECONDS = 2;
	private static final int BOYCOTT_CHECK_SECONDS = 30;
	private static final int CHILD_CHECK_SECONDS = 10;
	/** A child is first looked at this many ticks after its birth, so a breeder has time to let it out. */
	private static final int CHILD_SETTLE_TICKS = 20 * 10;
	/** A child first seen locked up younger than this (ticks) was born there. */
	private static final int NEWBORN_TICKS = 20 * 60;
	/** A child locked up is held against the nearest player this close to it. */
	/** A newborn's parents: the grown-ups this close to it, whose cell it was born in. */
	private static final double PARENT_RADIUS = 4.0;
	/** Ticks the villagers wait at the bell for the player they gathered to thank. */
	private static final int THANKS_TICKS = 20 * 60 * 3;
	/** Ticks the villagers take to gather before one of them goes to give the gift. */
	private static final int GATHER_TICKS = 20 * 15;
	/** Once the gathering has settled and the player they thank is this close to the bell, one of them takes them the gift. */
	private static final double GIFT_RADIUS = 8.0;
	/** The giver starts its speech this close to the player. */
	private static final double HAND_REACH = 2.5;
	/** The speech goes on while the player stays this close to the giver. */
	private static final double SPEECH_RANGE = 8.0;
	/** Seconds between the lines of the speech. */
	private static final int SPEECH_PAUSE = 3;
	/** Seconds the giver holds the gift up before handing it over. */
	private static final int GIFT_SHOWN_SECONDS = 2;
	/** How much each villager at the thanks thinks better of the player who got the gift. */
	private static final int THANKS_GOSSIP = 25;
	/** Players this close to the bell see the villagers they thank look at them. */
	private static final double THANKED_LOOK_RADIUS = 24.0;

	/** When each bell was last brought up to date, by game time: its villagers do it once a second between them. */
	private static final Map<GlobalPos, Long> UPDATED = new HashMap<>();
	/** The day each player was last told of a rally planned against them. */
	private static final Map<Warned, Long> WARNED = new HashMap<>();
	/** The villager taking the gift to the player, by bell (not saved: the next one to go is picked again). */
	private static final Map<GlobalPos, UUID> GIVERS = new HashMap<>();
	/** The giver's speech going on, by bell (not saved). */
	private static final Map<GlobalPos, Address> SPEECHES = new HashMap<>();
	/** When the gathering at each bell last chanted, game time. */
	private static final Map<GlobalPos, Long> LAST_CHANT = new HashMap<>();
	/**
	 * Bells whose rally is the demo's, or whose thanks an operator started (not saved): it goes on outside working hours
	 * too, till stopped or the day ends.
	 */
	private static final Set<GlobalPos> DEMOS = new HashSet<>();

	private Union() {
	}

	/**
	 * Where a villager rallies, or gathers to thank a player.
	 *
	 * @param center   the bell, or the prisoner the rally pickets
	 * @param picket   round a prisoner rather than at the bell
	 * @param rally    the rally, for its culprit and demands; null at a thanks
	 * @param child    a child, running round the rally rather than standing in it
	 * @param thanked  the player the village thanks; null at a rally
	 * @param giver    at a thanks, the villager taking the player the gift: it goes to them rather than standing in the ring
	 * @param walkTo   where it goes straight to rather than to its place in the ring: the picketer breaking the prisoner
	 *                 out to the block it breaks, the prisoner set free to the bell (see {@link Breakout}); else null
	 */
	public record Rallying(BlockPos bell, BlockPos center, boolean picket, UnionState.@Nullable Rally rally, boolean child, @Nullable UUID thanked,
		boolean giver, @Nullable BlockPos walkTo) {
		/** Gathered to thank a player rather than to rally against one. */
		public boolean thanks() {
			return this.thanked != null;
		}
	}

	/**
	 * The giver's speech going on.
	 *
	 * @param giver    the villager speaking
	 * @param seconds  seconds since it started
	 */
	private record Address(UUID giver, int seconds) {
	}

	/**
	 * What the union saw of a child of the village.
	 *
	 * @param seenFree   it has been out of a cell since the union first saw it
	 * @param countedDay the day it was last held against a player for being locked up; -1 for never
	 */
	private record ChildWatch(boolean seenFree, long countedDay) {
	}

	/** Loads the class, which registers the attachment types. */
	public static void init() {
	}

	public static void clear() {
		UPDATED.clear();
		RALLY_SINCE.clear();
		WARNED.clear();
		DEMOS.clear();
		GIVERS.clear();
		SPEECHES.clear();
		LAST_CHANT.clear();
		Breakout.clear();
		GolemWarning.clear();
		UnionTablet.clear();
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.rallies.enabled;
	}

	// ---- The state at a bell ---------------------------------------------------------------------------------------

	/**
	 * The union at this bell, only if its chunk is loaded already; for what a client asks about, which mustn't make the
	 * server load (or generate) the world wherever it likes.
	 */
	public static @Nullable UnionState atLoaded(ServerLevel level, BlockPos bell) {
		return level.isLoaded(bell) ? at(level, bell) : null;
	}

	/**
	 * The union at this bell as far as it can be told without loading the bell's chunk: as {@link #at} while the chunk is
	 * loaded, else as the level keeps it (nothing kept: no grievances), brought up to today without storing anything. For
	 * a tablet that hears a far village over its antenna every second.
	 */
	public static UnionState heard(ServerLevel level, BlockPos bell) {
		if (level.isLoaded(bell)) {
			UnionState state = at(level, bell);
			return state != null ? state : UnionState.EMPTY;
		}

		UnionState kept = kept(level, bell);
		UnionState state = kept != null ? kept : UnionState.EMPTY;
		long now = Days.today(level);
		if (state.day() > now && !state.isEmpty()) {
			state = UnionMath.setBack(state, now);
		}

		return UnionMath.newDay(state, now, ConfigManager.get().rallies);
	}

	/** The union at this bell brought up to today, or null if there is no bell there. */
	public static @Nullable UnionState at(ServerLevel level, BlockPos bell) {
		UnionState state = peek(level, bell);
		if (state == null) {
			return null;
		}

		long now = Days.today(level);
		if (state.day() > now && !state.isEmpty()) {
			// Kept on a day still to come: the world's clock was set back before the mod counted its own days, and the
			// union stood still since. Its days move back to today, and it goes on from here.
			FairTrade.LOGGER.info("The union of the bell at {} was kept on day {}, {} days ahead of today: its days are moved back", bell,
				state.day(), state.day() - now);
			state = UnionMath.setBack(state, now);
			store(level, bell, state);
		}

		UnionState today = UnionMath.newDay(state, now, ConfigManager.get().rallies);
		if (today != state && !state.isEmpty()) {
			store(level, bell, today);
		}

		return today;
	}

	/**
	 * The union at this bell as kept, not brought up to today; null if there is no bell there. A union still kept on the
	 * bell's block entity (before 0.4.2) moves to the level here.
	 */
	public static @Nullable UnionState peek(ServerLevel level, BlockPos bell) {
		if (!(level.getBlockEntity(bell) instanceof BellBlockEntity entity)) {
			return null;
		}

		UnionState legacy = STATE.get(entity);
		if (legacy != null) {
			STATE.remove(entity);
			entity.setChanged();
			store(level, bell, legacy);
			return legacy;
		}

		UnionState kept = UNIONS.getOrElse(level, Map.of()).get(key(bell));
		return kept != null ? kept : UnionState.EMPTY;
	}

	/** The level keeps a union for this spot, whether a bell still stands there or not. */
	public static boolean keeps(ServerLevel level, BlockPos bell) {
		return kept(level, bell) != null;
	}

	/** The union the level keeps for this spot, as kept, whether a bell still stands there or not; null if none. */
	public static @Nullable UnionState kept(ServerLevel level, BlockPos bell) {
		return UNIONS.getOrElse(level, Map.of()).get(key(bell));
	}

	static void save(ServerLevel level, BlockPos bell, UnionState state) {
		if (level.getBlockEntity(bell) instanceof BellBlockEntity) {
			store(level, bell, state);
		}
	}

	/**
	 * A villager whose bell is gone took another (see {@link com.vvvlg.fairtrade.laws.BellLink}): what the village held
	 * against players at the old bell goes to the new one, merged with what is held there (the larger of each, never
	 * twice). True once done, or nothing to do; false while the old spot isn't loaded, to try again later.
	 */
	public static boolean carry(ServerLevel level, GlobalPos from, BlockPos to) {
		ServerLevel fromLevel = level.getServer().getLevel(from.dimension());
		if (fromLevel == null) {
			return true;
		}

		if (!fromLevel.isLoaded(from.pos())) {
			return false;
		}

		UnionState left = UNIONS.getOrElse(fromLevel, Map.of()).get(key(from.pos()));
		if (left == null || fromLevel.getBlockEntity(from.pos()) instanceof BellBlockEntity) {
			// Nothing left there, or the bell still stands (the villager just took to another one).
			return true;
		}

		UnionState there = at(level, to);
		if (there == null) {
			return true;
		}

		store(fromLevel, from.pos(), null);
		// Brought to the new bell's day first: on from its own, or back from a day still to come (see at).
		store(level, to, UnionMath.merge(there, UnionMath.newDay(UnionMath.setBack(left, there.day()), there.day(), ConfigManager.get().rallies)));
		FairTrade.debug("The union of the bell that was at {} went with its villagers to {}", from, to);
		return true;
	}

	/**
	 * Once in a while: the unions kept where a bell was and is no longer (its spot loaded, no bell there) for longer than
	 * lost_bell_days are dropped; their villagers had time to take them to another bell.
	 */
	public static void forgetLostBells(MinecraftServer server) {
		int days = ConfigManager.get().rallies.lostBellDays;
		for (ServerLevel level : server.getAllLevels()) {
			Map<String, UnionState> unions = UNIONS.get(level);
			if (unions == null) {
				continue;
			}

			long today = Days.today(level);
			for (Map.Entry<String, UnionState> entry : unions.entrySet()) {
				BlockPos bell = BlockPos.of(Long.parseLong(entry.getKey()));
				if (!level.isLoaded(bell) || level.getBlockEntity(bell) instanceof BellBlockEntity) {
					continue;
				}

				if (entry.getValue().day() > today) {
					// Kept on a day still to come (see at): its days of waiting start today.
					store(level, bell, UnionMath.setBack(entry.getValue(), today));
				} else if (today - entry.getValue().day() > days) {
					store(level, bell, null);
				}
			}
		}
	}

	/** Keeps the union of the bell there in the level; an empty one is dropped. */
	private static void store(ServerLevel level, BlockPos bell, @Nullable UnionState state) {
		Map<String, UnionState> unions = new HashMap<>(UNIONS.getOrElse(level, Map.of()));
		if (state == null || state.isEmpty()) {
			if (unions.remove(key(bell)) == null) {
				return;
			}
		} else {
			unions.put(key(bell), state);
		}

		UNIONS.set(level, unions.isEmpty() ? null : unions);
	}

	private static String key(BlockPos bell) {
		return Long.toString(bell.asLong());
	}

	/** A tip softens what the village at this bell holds against the player by these points. */
	public static void soften(ServerLevel level, BlockPos bell, UUID player, int points) {
		UnionState state = at(level, bell);
		if (state != null) {
			save(level, bell, UnionMath.soften(state, player, points));
		}
	}

	/** The villagers whose village this bell is. */
	public static List<Villager> villagersOf(ServerLevel level, BlockPos bell) {
		return level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(VILLAGE_RADIUS), v -> v.isAlive() && bell.equals(Laws.bellOf(v, level)));
	}

	/** The time of day now, for the journal: 0 to {@link UnionJournal#DAY_TICKS}. */
	static int tick(ServerLevel level) {
		return (int) Math.floorMod(level.getOverworldClockTime(), (long) UnionJournal.DAY_TICKS);
	}

	/** Whom an offence was about, for the journal: the villager's profession, or a child. */
	static String who(Villager villager) {
		return villager.isBaby() ? UnionJournal.Entry.CHILD
			: villager.getVillagerData().profession().unwrapKey().map(key -> key.identifier().toString()).orElse("");
	}

	// ---- Offences ----------------------------------------------------------------------------------------------------

	public static void repeatCure(ServerLevel level, BlockPos bell, Villager villager, UUID identity, UUID healer, long until, int points) {
		UnionState state = atLoaded(level, bell);
		if (state != null) {
			ServerPlayer online = level.getServer().getPlayerList().getPlayer(healer);
			String name = online == null ? state.grievance(healer).name() : online.getScoreboardName();
			save(level, bell, UnionMath.repeatCure(state, healer, name, identity, until, points, tick(level), who(villager)));
		}
	}

	/**
	 * A singing fish woke villagers of the village at night: timed points against whoever started it, for these days
	 * (another night's song renews them, see {@link UnionMath#fishNoise}).
	 */
	public static void fishNoise(ServerLevel level, BlockPos bell, Villager woken, UUID culprit, int days, int points) {
		if (!enabled()) {
			return;
		}

		UnionState state = atLoaded(level, bell);
		if (state != null) {
			ServerPlayer online = level.getServer().getPlayerList().getPlayer(culprit);
			String name = online == null ? state.grievance(culprit).name() : online.getScoreboardName();
			save(level, bell, UnionMath.fishNoise(state, culprit, name, Days.today(level) + days, points, tick(level), who(woken)));
		}
	}

	private static void offend(ServerLevel level, BlockPos bell, UUID player, String name, UnionState.Reason reason, UnionState.Cause cause,
		int points, String who, @Nullable UUID prisoner) {
		UnionState state = at(level, bell);
		if (state == null || points <= 0) {
			return;
		}

		save(level, bell, UnionMath.offend(state, player, name, reason, cause, points, state.day(), tick(level), who, prisoner));
		FairTrade.debug("The village at {} holds {} against {} for {}", bell, points, name, cause.key());
	}

	/**
	 * At the start of a trade, once the villager's state is known: trading with a villager locked up or in a boat is held
	 * against the player, once a day for each villager, whether the villager trades or refuses.
	 */
	public static void onTradeStart(Villager villager, ServerLevel level, ServerPlayer player, TraderAssessment assessment) {
		if (!enabled() || !assessment.penalties().contains(TraderState.CONFINED) && !assessment.penalties().contains(TraderState.IN_VEHICLE)) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		if (bell == null) {
			return;
		}

		long today = Days.today(level);
		Map<UUID, Long> counted = new HashMap<>(PRISONER_TRADES.getOrElse(villager, Map.of()));
		if (Objects.equals(counted.get(player.getUUID()), today)) {
			return;
		}

		counted.put(player.getUUID(), today);
		PRISONER_TRADES.set(villager, Map.copyOf(counted));
		UnionState.Cause cause = assessment.penalties().contains(TraderState.IN_VEHICLE) ? UnionState.Cause.BOATS : UnionState.Cause.CELLS;
		offend(level, bell, player.getUUID(), player.getScoreboardName(), UnionState.Reason.PRISONERS, cause, ConfigManager.get().rallies.prisonerPoints,
			who(villager), villager.getUUID());
	}

	/**
	 * A living entity died or turned into another: a villager is nobody's prisoner to let out any more, and one killed by a
	 * player is held against them.
	 */
	public static void gone(Entity entity) {
		if (!(entity instanceof Villager villager) || !(villager.level() instanceof ServerLevel level) || !enabled()) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		UnionState state = bell != null ? at(level, bell) : null;
		if (state == null) {
			return;
		}

		UnionState released = UnionMath.released(state, villager.getUUID());
		if (released != state) {
			save(level, bell, released);
		}

		Player killer = villager.getLastHurtByPlayer();
		if (villager.isDeadOrDying() && killer != null && villager.getLastHurtByPlayerMemoryTime() > 0) {
			// Noticed always (the village finds the body), in full only if someone saw it.
			int points = ConfigManager.get().rallies.killingPoints;
			if (Witnesses.enabled()) {
				Villager witness = Witnesses.witness(level, bell, killer, villager.blockPosition(), villager, null);
				if (witness != null) {
					Witnesses.saw(witness, killer);
				}

				points = Witnesses.killingPoints(points, witness != null, ConfigManager.get().witness.unseenKillShare);
			}

			offend(level, bell, killer.getUUID(), killer.getScoreboardName(), UnionState.Reason.KILLING, UnionState.Cause.KILLING, points, who(villager), null);
		}
	}

	/**
	 * Once a second for each villager: a player hit it (the villager remembers who for a few seconds) is held against
	 * them, once a day for each villager. Counted with killings for the rally's demands: it can't be put right.
	 */
	private static void hit(Villager villager, ServerLevel level, BlockPos bell) {
		int points = ConfigManager.get().rallies.hitPoints;
		Player player = villager.getLastHurtByPlayer();
		if (points <= 0 || player == null || villager.getLastHurtByPlayerMemoryTime() <= 0 || villager.isDeadOrDying()) {
			return;
		}

		long today = Days.today(level);
		Map<UUID, Long> counted = new HashMap<>(HITS.getOrElse(villager, Map.of()));
		if (Objects.equals(counted.get(player.getUUID()), today)) {
			return;
		}

		counted.put(player.getUUID(), today);
		HITS.set(villager, Map.copyOf(counted));
		offend(level, bell, player.getUUID(), player.getScoreboardName(), UnionState.Reason.HITS, UnionState.Cause.HIT, points, who(villager), null);
	}

	/**
	 * A player broke a block: the bed or the workstation a villager of a village claimed is that villager's home wrecked,
	 * held against the player once a day for each villager. The rally then demands it gets one again (see {@link #fixed}).
	 * Called before or right after the block goes (the loaders differ): the villager still remembers it either way.
	 */
	public static void onBlockBroken(Player player, Level level, BlockPos pos, BlockState state) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer) || player.isSpectator() || !enabled() || !config.homes
			|| config.homePoints <= 0) {
			return;
		}

		// A bed's home is its head; either half broken breaks it.
		boolean bed = state.getBlock() instanceof BedBlock;
		BlockPos home = bed && state.getValue(BedBlock.PART) == BedPart.FOOT ? pos.relative(state.getValue(BedBlock.FACING)) : pos;
		GlobalPos spot = GlobalPos.of(level.dimension(), home);
		for (Villager villager : serverLevel.getEntitiesOfClass(Villager.class, new AABB(home).inflate(HOME_SEARCH), Villager::isAlive)) {
			boolean claimed = bed ? villager.getBrain().getMemory(MemoryModuleType.HOME).filter(spot::equals).isPresent()
				: villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).filter(spot::equals).isPresent();
			BlockPos bell = claimed ? Laws.bellOf(villager, serverLevel) : null;
			if (bell == null) {
				continue;
			}

			long today = Days.today(serverLevel);
			Map<UUID, Long> counted = new HashMap<>(WRECKED.getOrElse(villager, Map.of()));
			if (Objects.equals(counted.get(player.getUUID()), today)) {
				continue;
			}

			// A home wrecked unseen is a home wrecked by nobody; the one whose bed it is wakes and sees.
			if (Witnesses.enabled()) {
				Villager witness = Witnesses.witness(serverLevel, bell, player, home, null, bed ? villager : null);
				if (witness == null) {
					continue;
				}

				Witnesses.saw(witness, player);
			}

			counted.put(player.getUUID(), today);
			WRECKED.set(villager, Map.copyOf(counted));
			offend(serverLevel, bell, player.getUUID(), player.getScoreboardName(), UnionState.Reason.HOMES, UnionState.Cause.HOMES, config.homePoints,
				who(villager), null);
			UnionState now = at(serverLevel, bell);
			if (now != null) {
				save(serverLevel, bell, UnionMath.wrecked(now, player.getUUID(), new UnionState.Wrecked(villager.getUUID(), bed)));
			}
		}
	}

	/** A villager went on sick leave from exhaustion: held against the player who set the schedule it worked to. */
	public static void onCollapse(Villager villager, ServerLevel level) {
		if (!enabled()) {
			return;
		}

		Laws.Governing governing = Laws.governing(villager, level);
		if (governing.bell() == null) {
			return;
		}

		PersonalSchedule personal = Laws.PERSONAL_SCHEDULE.get(villager);
		VillageLaws village = governing.village();
		Optional<UUID> who = Optional.empty();
		String name = "";
		if (governing.source() == Laws.Source.PERSONAL && personal != null) {
			who = personal.setBy();
			name = personal.setByName();
		} else if (governing.source() == Laws.Source.VILLAGE && village != null) {
			who = village.owner();
			name = village.ownerName();
		}

		if (who.isPresent()) {
			offend(level, governing.bell(), who.get(), name, UnionState.Reason.OVERWORK, UnionState.Cause.OVERWORK,
				ConfigManager.get().rallies.overworkPoints, who(villager), null);
		}
	}

	// ---- Trading ---------------------------------------------------------------------------------------------------

	/**
	 * At the start of a trade: a rallying village trades with nobody, and a boycotted player with nobody of it. True if the
	 * villager refuses. A player the village plans to rally against hears of it here too (once a day).
	 */
	public static boolean refuses(Villager villager, ServerLevel level, ServerPlayer player) {
		if (!enabled()) {
			return false;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		UnionState state = bell != null ? at(level, bell) : null;
		if (state == null) {
			return false;
		}

		Optional<UnionState.Rally> active = state.activeRally();
		if (active.isPresent()) {
			refuse(villager, player, Speech.pick(SpeechLines.STRIKING, villager.getRandom(), active.get().culpritName()));
			return true;
		}

		long daysLeft = UnionMath.boycottDaysLeft(state, player.getUUID(), state.day());
		if (daysLeft > 0) {
			refuse(villager, player, Speech.pick(SpeechLines.BOYCOTTING, villager.getRandom(), daysLeft));
			return true;
		}

		// Hits can't be put right, so they bring no rally: the village just won't trade with whoever hits its villagers,
		// while the points last. Everybody else trades as usual.
		if (UnionMath.refusedForHits(state, player.getUUID())) {
			refuse(villager, player, ServerText.tr("fairtrade.union.hits_refused"));
			return true;
		}

		state.rally().filter(r -> r.culprit().equals(player.getUUID())).ifPresent(r -> warn(player, bell, r, state.day()));
		return false;
	}

	private static void refuse(Villager villager, ServerPlayer player, Component words) {
		villager.setUnhappyCounter(40);
		villager.makeSound(SoundEvents.VILLAGER_NO);
		Speech.sayTo(player, Speech.line(villager, words).overlay().tone(ChatFormatting.RED));
	}

	// ---- The rally ---------------------------------------------------------------------------------------------------

	/** Where the villager rallies, if it takes part in a rally now. */
	public static @Nullable Rallying rallying(Villager villager) {
		return RALLYING.get(villager);
	}

	/** Called every server tick of every villager; does its work once a second. */
	public static void tick(Villager villager, ServerLevel level) {
		if ((villager.tickCount + villager.getId()) % UPDATE_INTERVAL != 0) {
			return;
		}

		Rallying now = null;
		if (enabled()) {
			BlockPos bell = Laws.bellOf(villager, level);
			if (bell != null) {
				hit(villager, level, bell);
			}

			UnionState state = bell != null ? update(level, bell) : null;
			Optional<UnionState.Rally> rally = state != null ? state.activeRally() : Optional.empty();
			if (rally.isPresent()) {
				now = joins(villager, level, bell, rally.get(), null);
			} else if (state != null && state.thanks().isPresent()) {
				now = joins(villager, level, bell, null, state.thanks().get().player());
			}
		}

		// Or out against a singing fish that keeps the village up at night.
		if (now == null) {
			now = com.vvvlg.fairtrade.fish.FishProtest.rallying(villager, level);
		}

		if (!Objects.equals(now, RALLYING.get(villager))) {
			RALLYING.set(villager, now);
		}

		// A placard left in its hand by a rally that didn't stop properly (the game stopped during it).
		if (now == null && villager.getTradingPlayer() == null && (RallyBehavior.isPlacard(villager.getMainHandItem())
			|| ThanksGift.isShown(villager.getMainHandItem()))) {
			villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
		}
	}

	/**
	 * Where the villager rallies (or gathers to thank the player thanked), or null if it doesn't take part. Children run
	 * round it, if the config lets them.
	 */
	private static @Nullable Rallying joins(Villager villager, ServerLevel level, BlockPos bell, UnionState.@Nullable Rally rally, @Nullable UUID thanked) {
		boolean child = villager.isBaby();
		if (rally != null && rally.prisoner().filter(villager.getUUID()::equals).isPresent()) {
			// The prisoner itself: only once the picketers broke it out, on its way to the bell.
			BlockPos free = Breakout.walkTo(level, bell, villager);
			return free != null && !villager.isPassenger() ? new Rallying(bell, bell, false, rally, child, null, false, free) : null;
		}

		if (child && !ConfigManager.get().rallies.childrenJoin || villager.isPassenger() || villager.isSleeping() || Contracts.isHired(villager) || Laws.fatigue(villager).collapsed()) {
			return null;
		}

		// Locked up itself, it can't come; checked once, as it joins (round the prisoner's cell is no cell).
		FairTradeConfig.Detection detection = ConfigManager.get().detection;
		if (!RALLYING.has(villager) && ConfinementCheck.isConfined(villager, detection.minFreeArea, detection.floodFillLimit)) {
			return null;
		}

		if (rally != null && rally.prisoner().isPresent() && level.getEntity(rally.prisoner().get()) instanceof Villager prisoner && prisoner.isAlive()
			&& prisoner.blockPosition().closerThan(bell, VILLAGE_RADIUS)) {
			return new Rallying(bell, prisoner.blockPosition(), true, rally, child, null, false, child ? null : Breakout.walkTo(level, bell, villager));
		}

		boolean giver = thanked != null && villager.getUUID().equals(GIVERS.get(GlobalPos.of(level.dimension(), bell)));
		return new Rallying(bell, bell, false, rally, child, thanked, giver, null);
	}

	/** Brings the union at the bell up to date, once a second at most; null without a bell. */
	private static @Nullable UnionState update(ServerLevel level, BlockPos bell) {
		UnionState state = at(level, bell);
		if (state == null) {
			return null;
		}

		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		long now = level.getGameTime();
		Long last = UPDATED.get(key);
		if (last != null && now >= last && now - last < UPDATE_INTERVAL) {
			return state;
		}

		UPDATED.put(key, now);
		return run(level, bell, state, now / UPDATE_INTERVAL);
	}

	private static UnionState run(ServerLevel level, BlockPos bell, UnionState state, long second) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		long today = state.day();
		boolean workHours = workHours(level, bell);
		if (second % CHILD_CHECK_SECONDS == 0) {
			UnionState watched = watchChildren(level, state, bell);
			if (watched != state) {
				save(level, bell, watched);
				state = watched;
			}
		}

		state = GolemWarning.step(level, bell, state, second % CHECK_SECONDS == 0, config);

		Optional<UnionState.Rally> rally = state.rally();
		if (rally.isPresent() && rally.get().active()) {
			UnionState.Rally r = rally.get();
			GlobalPos key = GlobalPos.of(level.dimension(), bell);
			long since = RALLY_SINCE.computeIfAbsent(key, k -> level.getGameTime());
			// Also when the day's clock stands still (advance_time off): the rally can't wait for an evening that never comes.
			boolean tooLong = level.getGameTime() - since > config.rallyMaxMinutes * 1200L;
			if (r.day() != today || (!workHours || tooLong) && !DEMOS.contains(key)) {
				return finish(level, bell, state, UnionMath.Outcome.IGNORED, null);
			}

			// The prisoner let out died or vanished on its way to the bell, or break-outs were switched off meanwhile: the
			// rally goes on as if nobody had been let out, and ends as the demands stand.
			if (Breakout.freeing(level, bell) && (!config.jailbreak || r.prisoner().map(level::getEntity).filter(Entity::isAlive).isEmpty())) {
				Breakout.end(level, bell);
			}

			if (breakOut(level, bell, state, r, config)) {
				return finish(level, bell, state, UnionMath.Outcome.FREED, null);
			}

			// The prisoner the picketers let out walks to the bell first.
			if (second % CHECK_SECONDS == 0 && !Breakout.freeing(level, bell) && demandsMet(level, bell, state, r)) {
				return finish(level, bell, state, UnionMath.Outcome.MET, null);
			}

			if (config.chants) {
				chant(level, bell, state, r);
			}

			return state;
		}

		if (rally.isEmpty() && state.thanks().isPresent()) {
			// Switched off meanwhile: it ends with nothing given.
			return config.thanks ? thanking(level, bell, state, second, workHours) : endThanks(level, bell, state, null, null);
		}

		// The demo's rally is over.
		DEMOS.remove(GlobalPos.of(level.dimension(), bell));
		// Also while a rally against somebody else is planned.
		if (second % BOYCOTT_CHECK_SECONDS == 0) {
			state = endBoycotts(level, bell, state);
		}

		if (rally.isPresent()) {
			UnionState.Rally r = rally.get();
			ServerPlayer culprit = level.getServer().getPlayerList().getPlayer(r.culprit());
			// Every few seconds, and at the moment the rally would start.
			boolean due = today >= r.day() && workHours && culprit != null;
			if (r.signed() && (second % CHECK_SECONDS == 0 || due)
				&& UnionMath.kept(r, fixed(level, bell, r.demands(), state.grievance(r.culprit()), Optional.empty()), today)) {
				return finish(level, bell, state, UnionMath.Outcome.KEPT, null);
			}

			// Handed over before the rally comes: not when it would start the next moment.
			if (r.petition().isEmpty() && culprit != null && (today < r.day() || !workHours) && second % HAND_SECONDS == 0 && Petitions.enabled()) {
				UnionState handed = Petitions.hand(level, bell, state, r, culprit);
				if (handed != state) {
					save(level, bell, handed);
					return handed;
				}
			}

			// Nobody of this village is about: there is nobody to rally (the culprit would just be ignored for nothing).
			if (today < r.day() || !workHours || culprit == null || villagersOf(level, bell).isEmpty()) {
				return state;
			}

			if (demandsMet(level, bell, state, r)) {
				// Put right before the villagers got going: called off.
				UnionState forgiven = UnionMath.end(state, UnionMath.Outcome.MET, today, tick(level), config);
				save(level, bell, forgiven);
				tell(level, bell, r.culprit(), ServerText.tr("fairtrade.union.called_off", Villages.whose(level, bell), Villages.at(bell)).withStyle(ChatFormatting.GREEN));
				return forgiven;
			}

			Optional<UUID> prisoner = prisoner(level, bell, r.demands(), state.grievance(r.culprit()));
			UnionState.Rally going = r.started(today, prisoner);
			UnionState started = UnionMath.start(state, going, today, tick(level));
			save(level, bell, started);
			FairTrade.debug("The village at {} rallies against {}", bell, r.culpritName());
			Ranks.rallied(level, bell);
			award(level, r.culprit(), FairTradeAdvancements.FIRST_RALLY);
			if (going.promiseBroken()) {
				award(level, r.culprit(), FairTradeAdvancements.BROKEN_PROMISE);
			}

			int payoff = UnionMath.payoff(started, going, today, config);
			tell(level, bell, r.culprit(), ServerText.tr(going.promiseBroken() ? "fairtrade.union.started_broken" : "fairtrade.union.started",
				Villages.whose(level, bell), Villages.at(bell), r.culpritName(), demands(r.demands()), payoff)
				.withStyle(going.promiseBroken() ? ChatFormatting.RED : ChatFormatting.GOLD));
			return started;
		}

		Optional<UUID> culprit = UnionMath.culprit(state, today, config);
		if (culprit.isEmpty()) {
			return workHours && second % CHECK_SECONDS == 0 ? maybeThank(level, bell, state, config) : state;
		}

		UnionState planned = UnionMath.plan(state, culprit.get(), today);
		save(level, bell, planned);
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(culprit.get());
		if (player != null) {
			warn(player, bell, planned.rally().orElseThrow(), today);
		}

		return planned;
	}

	/**
	 * The picketers break the prisoner out, if the culprit ignored rallies before (see {@link Breakout}); true once it
	 * is out and at the bell.
	 */
	private static boolean breakOut(ServerLevel level, BlockPos bell, UnionState state, UnionState.Rally rally, FairTradeConfig.Rallies config) {
		if (rally.prisoner().isEmpty() || !(level.getEntity(rally.prisoner().get()) instanceof Villager prisoner) || !prisoner.isAlive()
			|| !UnionMath.breaksOut(state, config, Breakout.mayBreakOut(level, bell))) {
			return false;
		}

		List<Villager> picketers = new ArrayList<>();
		for (Villager villager : villagersOf(level, bell)) {
			Rallying rallying = RALLYING.get(villager);
			if (rallying != null && rallying.picket() && !rallying.child()) {
				picketers.add(villager);
			}
		}

		return Breakout.step(level, bell, rally, prisoner, picketers);
	}

	/** The working day of the village's laws (vanilla's without them) is on. */
	private static boolean workHours(ServerLevel level, BlockPos bell) {
		VillageLaws laws = ConfigManager.get().laws.enabled ? Laws.villageLaws(level, bell) : null;
		WorkSchedule schedule = laws != null ? laws.schedule() : WorkSchedule.VANILLA;
		return schedule.slotAt(level.getOverworldClockTime()) == WorkSchedule.Slot.WORK;
	}

	/**
	 * What the rally demands is put right: what it was planned for and what the culprit did since (see
	 * {@link UnionMath#demandsNow}); a killing can't be put right.
	 */
	static boolean demandsMet(ServerLevel level, BlockPos bell, UnionState state, UnionState.Rally rally) {
		return demandsMet(level, bell, UnionMath.demandsNow(state, rally), state.grievance(rally.culprit()), rally.prisoner());
	}

	/**
	 * What the village holds against the player is put right: none of their prisoners kept locked up or in a boat, no
	 * child of the village locked up, no working day longer than fair_work_hours. A killing can't be put right.
	 */
	public static boolean demandsMet(ServerLevel level, BlockPos bell, Set<UnionState.Reason> demands, UnionState.Grievance grievance,
		Optional<UUID> picketed) {
		return !demands.isEmpty() && !demands.contains(UnionState.Reason.KILLING) && fixed(level, bell, demands, grievance, picketed);
	}

	/**
	 * What can be put right of the demands is (a killing can't, so it doesn't count here). The prisoners are the ones the
	 * player traded with ({@link UnionState.Grievance#prisoners}), each looked up wherever it is; a grievance saved before
	 * they were kept means any of the village. A prisoner out of sight (its chunk not loaded) can't be seen let out: not
	 * put right yet. One dead or turned is no longer anybody's (see {@link #gone}).
	 */
	static boolean fixed(ServerLevel level, BlockPos bell, Set<UnionState.Reason> demands, UnionState.Grievance grievance, Optional<UUID> picketed) {
		FairTradeConfig config = ConfigManager.get();
		boolean anyPrisoner = demands.contains(UnionState.Reason.PRISONERS);
		if (anyPrisoner && !grievance.prisoners().isEmpty()) {
			for (UUID id : grievance.prisoners()) {
				if (!(level.getEntity(id) instanceof Villager prisoner) || prisoner.isAlive() && isPrisoner(prisoner, config)) {
					return false;
				}
			}

			anyPrisoner = false;
		}

		if (picketed.isPresent() && level.getEntity(picketed.get()) == null) {
			return false;
		}

		// Each villager whose home the player wrecked has a bed (or a workstation) again; one out of sight can't be seen to.
		if (demands.contains(UnionState.Reason.HOMES)) {
			for (UnionState.Wrecked home : grievance.wrecked()) {
				if (!(level.getEntity(home.villager()) instanceof Villager villager) || villager.isAlive() && !housed(level, villager, home.bed())) {
					return false;
				}
			}
		}

		for (Villager villager : villagersOf(level, bell)) {
			if (anyPrisoner && isPrisoner(villager, config)
				|| demands.contains(UnionState.Reason.CHILDREN) && isLockedUpChild(villager, config)
				|| demands.contains(UnionState.Reason.OVERWORK) && overworked(villager, level, config)) {
				return false;
			}
		}

		return true;
	}

	/**
	 * The villager has a bed (or a workstation) again: it remembers one, and it is still there (a villager standing still
	 * remembers the one broken for a while).
	 */
	static boolean housed(ServerLevel level, Villager villager, boolean bed) {
		return villager.getBrain().getMemory(bed ? MemoryModuleType.HOME : MemoryModuleType.JOB_SITE)
			.filter(at -> at.dimension().equals(level.dimension()) && level.getPoiManager().getType(at.pos()).isPresent()).isPresent();
	}

	/** Works a longer day than fair_work_hours, by the laws that govern it. */
	public static boolean overworked(Villager villager, ServerLevel level, FairTradeConfig config) {
		return Laws.appliesTo(villager) && Laws.governing(villager, level).schedule().workHours() > config.rallies.fairWorkHours;
	}

	/** Kept in a boat or locked up, grown-up or child: what a village's rank counts. */
	public static boolean keptLocked(Villager villager) {
		FairTradeConfig config = ConfigManager.get();
		return isPrisoner(villager, config) || isLockedUpChild(villager, config);
	}

	/** The village of this bell rallies against somebody now, or boycotts somebody. */
	public static boolean unrest(ServerLevel level, BlockPos bell) {
		UnionState state = enabled() ? atLoaded(level, bell) : null;
		return state != null && (state.rally().filter(UnionState.Rally::active).isPresent()
			|| state.grievances().values().stream().anyMatch(grievance -> grievance.boycotted(state.day())));
	}

	/** Kept in a boat or locked up; asleep or on sick leave in a small bedroom it isn't. */
	static boolean isPrisoner(Villager villager, FairTradeConfig config) {
		if (villager.isBaby() || villager.isSleeping() || Laws.fatigue(villager).collapsed() || Contracts.isHired(villager)) {
			return false;
		}

		return lockedUp(villager, config);
	}

	/** A child kept locked up or in a boat; asleep in a small bedroom it isn't. */
	static boolean isLockedUpChild(Villager villager, FairTradeConfig config) {
		return villager.isBaby() && !villager.isSleeping() && lockedUp(villager, config);
	}

	private static boolean lockedUp(Villager villager, FairTradeConfig config) {
		return villager.isPassenger() || ConfinementCheck.isConfined(villager, config.detection.minFreeArea, config.detection.floodFillLimit);
	}

	/**
	 * The children of the village, every few seconds. One that was free and is now locked up (or in a boat) is held
	 * against the player nearest to it, once a day; one born where it can't get out (a breeder that doesn't let the
	 * children out) only a little, once. One the union first sees locked up when older (the game was restarted, say)
	 * counts only after it has been free.
	 */
	private static UnionState watchChildren(ServerLevel level, UnionState state, BlockPos bell) {
		FairTradeConfig config = ConfigManager.get();
		for (Villager child : villagersOf(level, bell)) {
			int age = child.getAge() - AgeableMob.BABY_START_AGE;
			ChildWatch watch = CHILD_WATCH.get(child);
			if (!child.isBaby() || child.isSleeping() || watch == null && age < CHILD_SETTLE_TICKS) {
				continue;
			}

			boolean locked = lockedUp(child, config);
			if (watch == null) {
				if (locked && age < NEWBORN_TICKS) {
					state = blame(level, bell, state, child, config.rallies.birthPoints);
				}

				CHILD_WATCH.set(child, new ChildWatch(!locked, -1L));
			} else if (!watch.seenFree()) {
				if (!locked) {
					CHILD_WATCH.set(child, new ChildWatch(true, watch.countedDay()));
				}
			} else if (locked && watch.countedDay() != state.day()) {
				UnionState blamed = blame(level, bell, state, child, config.rallies.childPoints);
				if (blamed != state) {
					state = blamed;
					CHILD_WATCH.set(child, new ChildWatch(true, state.day()));
				}
			}
		}

		return state;
	}

	/**
	 * A player put a block down: the villagers close to it (child_trace_radius) remember who, in case they turn out shut
	 * in (see {@link #blame}).
	 */
	public static void placedBlock(ServerLevel level, BlockPos pos, ServerPlayer player) {
		if (!enabled()) {
			return;
		}

		ChildTrace trace = new ChildTrace(player.getUUID(), player.getScoreboardName(), Days.today(level));
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(ConfigManager.get().rallies.childTraceRadius))) {
			BUILT_NEAR.set(villager, trace);
		}
	}

	/** A player put down a boat or a minecart: it remembers who, should a child of a village be found sitting in it. */
	public static void placedVehicle(Entity vehicle, @Nullable Player player) {
		if (player instanceof ServerPlayer serverPlayer && serverPlayer.level() instanceof ServerLevel level && enabled()) {
			PLACED_BY.set(vehicle, new ChildTrace(player.getUUID(), player.getScoreboardName(), Days.today(level)));
		}
	}

	/** Who put this boat or minecart down; null if no player did, or nobody knows. */
	public static @Nullable ChildTrace placerOf(Entity vehicle) {
		return PLACED_BY.get(vehicle);
	}

	/**
	 * Holds the child locked up against the player who shut it in (see {@link UnionMath#childCulprit}): who put down the
	 * boat or minecart it sits in, else who last put a block close to it, or, for a newborn, close to a grown-up beside
	 * it (its parents' cell). Without such a trace, nobody: a player who just stands near is not to blame (0.4.2).
	 */
	private static UnionState blame(ServerLevel level, BlockPos bell, UnionState state, Villager child, int points) {
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		Entity vehicle = child.getVehicle();
		ChildTrace own = BUILT_NEAR.get(child);
		if (own == null) {
			own = level.getEntitiesOfClass(Villager.class, child.getBoundingBox().inflate(PARENT_RADIUS), v -> !v.isBaby() && BUILT_NEAR.has(v))
				.stream().map(BUILT_NEAR::get).max(Comparator.comparingLong(ChildTrace::day)).orElse(null);
		}

		Optional<ChildTrace> culprit = UnionMath.childCulprit(vehicle != null ? placerOf(vehicle) : null, vehicle != null, own, state.day(),
			config.childTraceDays);
		if (culprit.isEmpty() || points <= 0) {
			return state;
		}

		ChildTrace trace = culprit.get();
		FairTrade.debug("The village at {} holds {} against {} for a child locked up", bell, points, trace.name());
		return UnionMath.offend(state, trace.player(), trace.name(), UnionState.Reason.CHILDREN, UnionState.Cause.CHILDREN, points,
			state.day(), tick(level), UnionJournal.Entry.CHILD);
	}

	/**
	 * Whom the rally pickets: a villager kept locked up or in a boat that the culprit traded with (any of the village, for
	 * a grievance saved before they were kept), or a child, when the village demands the children out; the nearest to
	 * the bell. None without such demands.
	 */
	private static Optional<UUID> prisoner(ServerLevel level, BlockPos bell, Set<UnionState.Reason> demands, UnionState.Grievance grievance) {
		boolean adults = demands.contains(UnionState.Reason.PRISONERS);
		boolean children = demands.contains(UnionState.Reason.CHILDREN);
		if (!adults && !children) {
			return Optional.empty();
		}

		FairTradeConfig config = ConfigManager.get();
		List<UUID> blamed = grievance.prisoners();
		Villager nearest = null;
		for (Villager villager : villagersOf(level, bell)) {
			boolean theirs = blamed.isEmpty() || blamed.contains(villager.getUUID());
			boolean prisoner = adults && theirs && isPrisoner(villager, config) || children && isLockedUpChild(villager, config);
			if (prisoner && (nearest == null || villager.distanceToSqr(Vec3.atCenterOf(bell)) < nearest.distanceToSqr(Vec3.atCenterOf(bell)))) {
				nearest = villager;
			}
		}

		return Optional.ofNullable(nearest).map(Entity::getUUID);
	}

	/** Ends the rally; the villagers go back to work. Payer: who paid the union off. */
	private static UnionState finish(ServerLevel level, BlockPos bell, UnionState state, UnionMath.Outcome outcome, @Nullable ServerPlayer payer) {
		UnionState.Rally rally = state.rally().orElseThrow();
		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		long today = state.day();
		UnionState ended = UnionMath.end(state, outcome, today, tick(level), config);
		save(level, bell, ended);
		RALLY_SINCE.remove(GlobalPos.of(level.dimension(), bell));
		Breakout.end(level, bell);
		FairTrade.debug("The rally at {} against {} ends: {}", bell, rally.culpritName(), outcome);
		Ranks.rallied(level, bell);

		// A kind word for putting things right: a little, and once in met_gossip_days at most (it used to be the most a
		// villager can say, from every rallier, each time: rallies could be set up for the discount).
		boolean kindWord = outcome == UnionMath.Outcome.MET && UnionMath.metGossipDue(ended, rally.culprit(), today, config);
		if (kindWord) {
			ended = ended.withStanding(rally.culprit(), ended.standingOf(rally.culprit()).withMetGossip(today));
			save(level, bell, ended);
		}

		List<Villager> villagers = villagersOf(level, bell);
		for (Villager villager : villagers) {
			if (RALLYING.has(villager)) {
				RALLYING.remove(villager);
				if (kindWord) {
					villager.getGossips().add(rally.culprit(), GossipType.MINOR_POSITIVE, config.metGossip);
				}
			}
		}

		Component whose = Villages.whose(level, bell);
		Component at = Villages.at(bell);
		MutableComponent message = switch (outcome) {
			case MET -> ServerText.tr("fairtrade.union.met", whose, at).withStyle(ChatFormatting.GREEN);
			case KEPT -> ServerText.tr("fairtrade.union.kept", whose, at).withStyle(ChatFormatting.GREEN);
			case FREED -> ServerText.tr("fairtrade.union.freed", whose, at).withStyle(ChatFormatting.GOLD);
			case PAID -> ServerText.tr("fairtrade.union.paid", payer != null ? payer.getDisplayName() : Component.literal("?"), whose, at)
				.withStyle(ChatFormatting.YELLOW);
			case IGNORED -> {
				UnionState.Grievance g = ended.grievance(rally.culprit());
				yield g.boycotted(today)
					? ServerText.tr("fairtrade.union.boycott_started", whose, at, rally.culpritName(), g.boycottUntil() - today)
					.withStyle(ChatFormatting.DARK_RED)
					: ServerText.tr("fairtrade.union.ignored", whose, at, g.ignored(), config.boycottAfter).withStyle(ChatFormatting.RED);
			}
			case CALLED_OFF -> ServerText.tr("fairtrade.union.called_off", whose, at).withStyle(ChatFormatting.GRAY);
		};
		tell(level, bell, rally.culprit(), message);
		switch (outcome) {
			case MET -> award(level, rally.culprit(), FairTradeAdvancements.DEMANDS_MET);
			case KEPT -> award(level, rally.culprit(), FairTradeAdvancements.KEPT_WORD);
			case FREED -> award(level, rally.culprit(), FairTradeAdvancements.JAILBREAK);
			case PAID -> {
				if (payer != null) {
					FairTradeAdvancements.award(payer, FairTradeAdvancements.PAID_OFF);
				}
			}
			case IGNORED -> {
				if (ended.grievance(rally.culprit()).boycotted(today)) {
					award(level, rally.culprit(), FairTradeAdvancements.BOYCOTT);
				}
			}
			default -> {
			}
		}

		return ended;
	}

	/** The player gets the advancement, if they are online. */
	static void award(ServerLevel level, UUID player, Identifier advancement) {
		ServerPlayer online = level.getServer().getPlayerList().getPlayer(player);
		if (online != null) {
			FairTradeAdvancements.award(online, advancement);
		}
	}

	/** Boycotts end early once the player put right what the village held against them. */
	private static UnionState endBoycotts(ServerLevel level, BlockPos bell, UnionState state) {
		for (Map.Entry<UUID, UnionState.Grievance> entry : state.grievances().entrySet()) {
			UnionState.Grievance g = entry.getValue();
			if (g.boycotted(state.day()) && demandsMet(level, bell, g.reasons(), g, Optional.empty())) {
				state = UnionMath.forgive(state, entry.getKey(), UnionJournal.Kind.BOYCOTT_ENDED, state.day(), tick(level));
				save(level, bell, state);
				tell(level, bell, entry.getKey(), ServerText.tr("fairtrade.union.boycott_over", Villages.whose(level, bell), Villages.at(bell)).withStyle(ChatFormatting.GREEN));
			}
		}

		return state;
	}

	/**
	 * The rally chants, no more often than every few seconds (rallies.chant_seconds): a demand, now and then for a
	 * villager by name ("Free the librarian!"), and every other time a broken promise once there is one.
	 */
	private static void chant(ServerLevel level, BlockPos bell, UnionState state, UnionState.Rally rally) {
		List<Villager> rallying = rallying(level, bell);
		if (rallying.isEmpty() || rally.demands().isEmpty() || !chantNow(level, bell)) {
			return;
		}

		RandomSource random = level.getRandom();
		if (rally.promiseBroken() && random.nextBoolean()) {
			chant(level, rallying, Speech.pick(SpeechLines.chant("broken"), random, rally.culpritName()), SpeechStyle.Look.CHANT);
			return;
		}

		List<UnionState.Reason> demands = List.copyOf(rally.demands());
		UnionState.Reason demand = demands.get(random.nextInt(demands.size()));
		Component words = random.nextBoolean() ? personalChant(level, state, rally, demand) : null;
		chant(level, rallying, words != null ? words : Speech.pick(SpeechLines.chant(demand.key()), random, rally.culpritName()), SpeechStyle.Look.CHANT);
	}

	/**
	 * A chant for the very villager the demand is about, named in Russian's dative: the prisoner the rally is for, the
	 * villager whose bed or workstation the player broke. Null when there is nobody to name.
	 */
	private static @Nullable Component personalChant(ServerLevel level, UnionState state, UnionState.Rally rally, UnionState.Reason demand) {
		RandomSource random = level.getRandom();
		if (demand == UnionState.Reason.PRISONERS) {
			Entity prisoner = rally.prisoner().map(level::getEntity).orElse(null);
			return prisoner instanceof Villager villager ? Speech.pick(SpeechLines.chant("free"), random, dative(villager)) : null;
		}

		if (demand == UnionState.Reason.HOMES) {
			List<UnionState.Wrecked> wrecked = state.grievance(rally.culprit()).wrecked();
			if (!wrecked.isEmpty()) {
				UnionState.Wrecked home = wrecked.get(random.nextInt(wrecked.size()));
				if (level.getEntity(home.villager()) instanceof Villager villager) {
					return Speech.pick(SpeechLines.chant(home.bed() ? "bed" : "station"), random, dative(villager));
				}
			}
		}

		return null;
	}

	/** The villager as a chant for it names it: its own name, or its profession in the dative ("библиотекарю"). */
	private static Component dative(Villager villager) {
		if (villager.hasCustomName()) {
			return villager.getDisplayName();
		}

		String who = who(villager);
		String key = JournalWords.whoKey(who, JournalWords.Form.TO);
		return key != null ? ServerText.tr(key)
			: ServerText.tr(JournalWords.otherKey(JournalWords.Form.TO), Component.translatable(JournalWords.professionKey(who)));
	}

	/** The villagers taking part in the rally (or the thanks) at the bell. */
	private static List<Villager> rallying(ServerLevel level, BlockPos bell) {
		List<Villager> rallying = new ArrayList<>();
		for (Villager villager : villagersOf(level, bell)) {
			if (RALLYING.has(villager)) {
				rallying.add(villager);
			}
		}

		return rallying;
	}

	/** Whether the gathering at the bell chants now; if so, the next chant is a few seconds off. */
	private static boolean chantNow(ServerLevel level, BlockPos bell) {
		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		long now = level.getGameTime();
		if (!ChantSchedule.due(now, LAST_CHANT.getOrDefault(key, -1L), ConfigManager.get().rallies.chantSeconds)) {
			return false;
		}

		LAST_CHANT.put(key, now);
		return true;
	}

	/**
	 * One villager shouts the line, or now and then a chorus: a few of them, one a moment after the other, each with a
	 * villager's cry a little higher or lower and a puff of anger (or of joy, at a rally of thanks).
	 */
	private static void chant(ServerLevel level, List<Villager> rallying, Component words, SpeechStyle.Look look) {
		RandomSource random = level.getRandom();
		List<Integer> voices = ChantSchedule.voices(rallying.size(), random::nextInt);
		List<Villager> order = new ArrayList<>(rallying);
		for (int i = 0; i < voices.size(); i++) {
			// The next voice: one of those who haven't shouted yet.
			int pick = i + random.nextInt(order.size() - i);
			Villager voice = order.get(pick);
			order.set(pick, order.get(i));
			order.set(i, voice);
			int delay = voices.get(i);
			if (delay == 0) {
				shout(level, voice, words, look);
			} else {
				Speech.later(voice, delay, () -> shout(level, voice, words, look));
			}
		}
	}

	private static void shout(ServerLevel level, Villager villager, Component words, SpeechStyle.Look look) {
		if (!RALLYING.has(villager)) {
			return;
		}

		boolean cheer = look == SpeechStyle.Look.CHEER;
		float pitch = CHANT_PITCH_LOW + level.getRandom().nextFloat() * (CHANT_PITCH_HIGH - CHANT_PITCH_LOW);
		level.playSound(null, villager.getX(), villager.getEyeY(), villager.getZ(), cheer ? SoundEvents.VILLAGER_CELEBRATE : SoundEvents.VILLAGER_NO,
			SoundSource.NEUTRAL, CHANT_VOLUME, pitch);
		level.sendParticles(cheer ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.ANGRY_VILLAGER, villager.getX(), villager.getEyeY() + 0.5,
			villager.getZ(), cheer ? 4 : 2, 0.3, 0.2, 0.3, 0.0);
		Speech.say(Speech.line(villager, words).look(look).overlay().tone(cheer ? ChatFormatting.GREEN : ChatFormatting.GOLD));
	}

	/** Tells the culprit (wherever they are) and the players near the bell. */
	static void tell(ServerLevel level, BlockPos bell, UUID culprit, Component message) {
		tell(level, bell, culprit, message, message);
	}

	/** Tells the player (wherever they are) one thing, and the other players near the bell another. */
	private static void tell(ServerLevel level, BlockPos bell, UUID player, Component message, Component others) {
		ServerPlayer told = level.getServer().getPlayerList().getPlayer(player);
		if (told != null) {
			told.sendSystemMessage(message);
		}

		for (ServerPlayer near : level.players()) {
			if (near.blockPosition().closerThan(bell, NEWS_RADIUS) && !near.getUUID().equals(player)) {
				near.sendSystemMessage(others);
			}
		}
	}

	/** Who was told of the rally planned at which bell. */
	private record Warned(UUID player, GlobalPos bell) {
	}

	/** Tells the player of the rally planned against them, once a day for each village. */
	private static void warn(ServerPlayer player, BlockPos bell, UnionState.Rally rally, long today) {
		Warned key = new Warned(player.getUUID(), GlobalPos.of(player.level().dimension(), bell));
		if (Objects.equals(WARNED.get(key), today)) {
			return;
		}

		WARNED.put(key, today);
		Component whose = Villages.whose(player.level(), bell);
		if (rally.signed()) {
			long left = rally.petition().orElseThrow().deadline() - today;
			player.sendSystemMessage(ServerText.tr("fairtrade.union.waiting", whose, Villages.at(bell), demands(rally.demands()), Math.max(0L, left))
				.withStyle(ChatFormatting.YELLOW));
			return;
		}

		player.sendSystemMessage(ServerText.tr("fairtrade.union.unrest", whose, Villages.at(bell), demands(rally.demands())).withStyle(ChatFormatting.GOLD));
	}

	/** What the villagers demand, as a list: "free the prisoners, a fair working day". */
	public static Component demands(Set<UnionState.Reason> demands) {
		List<Component> parts = new ArrayList<>();
		for (UnionState.Reason reason : UnionState.Reason.values()) {
			if (demands.contains(reason)) {
				parts.add(ServerText.tr("fairtrade.union.demand." + reason.key()));
			}
		}

		return ComponentUtils.formatList(parts, Component.literal(", "));
	}

	// ---- Thanks ------------------------------------------------------------------------------------------------------

	/** After a completed trade: counted to the player, for the village's thanks, and for its quiet week. */
	public static void onTradeCompleted(Villager villager, ServerLevel level, ServerPlayer player) {
		if (!enabled()) {
			return;
		}

		BlockPos bell = Laws.bellOf(villager, level);
		UnionState state = bell != null ? at(level, bell) : null;
		if (state != null) {
			UnionState traded = UnionMath.traded(state, player.getUUID(), player.getScoreboardName(), state.day());
			save(level, bell, traded);
			if (UnionMath.quietDays(traded, player.getUUID(), traded.day()) >= UnionMath.QUIET_WEEK) {
				FairTradeAdvancements.award(player, FairTradeAdvancements.QUIET_WEEK);
			}
		}
	}

	/**
	 * All is well in the village: it has grown-ups, and none of it is kept locked up or in a boat (children included) or
	 * works a longer day than fair_work_hours.
	 */
	static boolean allWell(ServerLevel level, BlockPos bell) {
		FairTradeConfig config = ConfigManager.get();
		boolean grownUps = false;
		for (Villager villager : villagersOf(level, bell)) {
			if (isPrisoner(villager, config) || isLockedUpChild(villager, config) || overworked(villager, level, config)) {
				return false;
			}

			grownUps |= !villager.isBaby();
		}

		return grownUps;
	}

	/**
	 * Gathers the villagers to thank the player who trades with the village most, if today is a day for it, the player is
	 * about the village and all is well in it.
	 */
	private static UnionState maybeThank(ServerLevel level, BlockPos bell, UnionState state, FairTradeConfig.Rallies config) {
		Optional<UUID> patron = UnionMath.patron(state, state.day(), config);
		if (patron.isEmpty() || !UnionMath.thanksDay(bell.asLong(), state.day(), config.thanksChance)) {
			return state;
		}

		ServerPlayer player = level.getServer().getPlayerList().getPlayer(patron.get());
		if (player == null || player.level() != level || player.isSpectator() || !player.blockPosition().closerThan(bell, VILLAGE_RADIUS)
			|| !allWell(level, bell)) {
			return state;
		}

		return thank(level, bell, state, player);
	}

	private static UnionState thank(ServerLevel level, BlockPos bell, UnionState state, ServerPlayer player) {
		UnionState thanking = UnionMath.thank(state, player.getUUID(), player.getScoreboardName(), state.day(), level.getGameTime() + THANKS_TICKS);
		save(level, bell, thanking);
		FairTrade.debug("The village at {} gathers to thank {}", bell, player.getScoreboardName());
		Component whose = Villages.whose(level, bell);
		tell(level, bell, player.getUUID(), ServerText.tr("fairtrade.union.thanks.gathering", whose, Villages.at(bell)).withStyle(ChatFormatting.GREEN),
			ServerText.tr("fairtrade.union.thanks.gathering_others", whose, Villages.at(bell), player.getDisplayName()).withStyle(ChatFormatting.GREEN));
		return thanking;
	}

	/**
	 * The thanks going on: the gift for the player once they come to the bell. The villagers go back to work if the player
	 * doesn't come in time, with the working day, or when the village finds something to complain about.
	 */
	private static UnionState thanking(ServerLevel level, BlockPos bell, UnionState state, long second, boolean workHours) {
		UnionState.Thanks thanks = state.thanks().orElseThrow();
		boolean anytime = DEMOS.contains(GlobalPos.of(level.dimension(), bell));
		if (thanks.day() != state.day() || level.getGameTime() > thanks.until() || !workHours && !anytime
			|| second % CHECK_SECONDS == 0 && !anytime && !allWell(level, bell)) {
			return endThanks(level, bell, state, null, null);
		}

		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(thanks.player());
		boolean present = player != null && player.level() == level && !player.isSpectator();
		Address speech = SPEECHES.get(key);
		if (speech != null) {
			Villager speaker = level.getEntity(speech.giver()) instanceof Villager known && gathered(known) ? known : null;
			if (speaker != null && present && speaker.distanceTo(player) <= SPEECH_RANGE) {
				return speak(level, bell, state, speech, speaker, player);
			}

			// The player walked off, or the speaker is gone: another goes when the player is back.
			SPEECHES.remove(key);
			GIVERS.remove(key);
			if (speaker != null && ThanksGift.isShown(speaker.getMainHandItem())) {
				speaker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			}
		}

		// Once they have gathered and the player is at the bell, the villager nearest to them goes up to them.
		boolean settled = level.getGameTime() >= thanks.until() - THANKS_TICKS + GATHER_TICKS;
		if (settled && present && player.position().closerThan(Vec3.atCenterOf(bell), GIFT_RADIUS)) {
			UUID chosen = GIVERS.get(key);
			Villager giver = chosen != null && level.getEntity(chosen) instanceof Villager known && gathered(known) ? known : null;
			if (giver == null) {
				for (Villager villager : villagersOf(level, bell)) {
					if (gathered(villager) && (giver == null || villager.distanceToSqr(player) < giver.distanceToSqr(player))) {
						giver = villager;
					}
				}

				if (giver != null) {
					GIVERS.put(key, giver.getUUID());
				}
			}

			if (giver != null && giver.distanceTo(player) <= HAND_REACH) {
				return speak(level, bell, state, new Address(giver.getUUID(), 0), giver, player);
			}
		} else {
			// The player went away: the giver goes back to its place.
			GIVERS.remove(key);
		}

		List<Villager> gathered = rallying(level, bell);
		if (ConfigManager.get().rallies.chants && !gathered.isEmpty() && chantNow(level, bell)) {
			chant(level, gathered, Speech.pick(SpeechLines.chant("thanks"), level.getRandom(), thanks.name()), SpeechStyle.Look.CHEER);
		}

		return state;
	}

	/**
	 * The giver's speech, a second at a time: a few words with a pause after each, then it takes out the gift, holds it up
	 * and hands it over.
	 */
	private static UnionState speak(ServerLevel level, BlockPos bell, UnionState state, Address speech, Villager speaker, ServerPlayer player) {
		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		int second = speech.seconds();
		SPEECHES.put(key, new Address(speech.giver(), second + 1));
		speaker.getLookControl().setLookAt(player);
		if (second == 0) {
			say(level, speaker, ServerText.tr("fairtrade.union.thanks.speech.open", player.getDisplayName()));
		} else if (second == SPEECH_PAUSE) {
			say(level, speaker, Speech.pick(SpeechLines.THANKS, level.getRandom()));
		} else if (second == 2 * SPEECH_PAUSE) {
			say(level, speaker, ServerText.tr("fairtrade.union.thanks.speech.close"));
			WorkAnimation.swing(level, speaker);
		} else if (second == 3 * SPEECH_PAUSE) {
			// Takes out the gift and holds it up.
			speaker.setItemSlot(EquipmentSlot.MAINHAND, ThanksGift.shown());
			speaker.playSound(SoundEvents.BUNDLE_INSERT, 1.0F, 1.0F);
		} else if (second >= 3 * SPEECH_PAUSE + GIFT_SHOWN_SECONDS) {
			SPEECHES.remove(key);
			if (ThanksGift.isShown(speaker.getMainHandItem())) {
				speaker.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
			}

			return endThanks(level, bell, state, speaker, player);
		}

		return state;
	}

	/** The villager says the line of its speech to the players near it. */
	private static void say(ServerLevel level, Villager speaker, Component line) {
		speaker.playSound(SoundEvents.VILLAGER_AMBIENT, 1.0F, 1.0F);
		Speech.say(Speech.line(speaker, line).tone(ChatFormatting.YELLOW));
	}

	/** A grown-up gathered at the bell to thank a player. */
	private static boolean gathered(Villager villager) {
		Rallying rallying = RALLYING.get(villager);
		return villager.isAlive() && !villager.isBaby() && rallying != null && rallying.thanks();
	}

	/** Ends the thanks: the giver hands the player the gift, or (without them) the villagers go back to work. */
	private static UnionState endThanks(ServerLevel level, BlockPos bell, UnionState state, @Nullable Villager giver, @Nullable ServerPlayer player) {
		UnionState.Thanks thanks = state.thanks().orElseThrow();
		boolean given = giver != null && player != null;
		UnionState ended = UnionMath.endThanks(state, given, state.day(), ConfigManager.get().rallies);
		save(level, bell, ended);
		DEMOS.remove(GlobalPos.of(level.dimension(), bell));
		GIVERS.remove(GlobalPos.of(level.dimension(), bell));
		SPEECHES.remove(GlobalPos.of(level.dimension(), bell));
		FairTrade.debug("The thanks at {} for {} ends: {}", bell, thanks.name(), given ? "given" : "not given");

		for (Villager villager : villagersOf(level, bell)) {
			if (RALLYING.has(villager)) {
				RALLYING.remove(villager);
				if (given) {
					villager.getGossips().add(thanks.player(), GossipType.MINOR_POSITIVE, THANKS_GOSSIP);
				}
			}
		}

		if (giver == null || player == null) {
			ServerPlayer thanked = level.getServer().getPlayerList().getPlayer(thanks.player());
			if (thanked != null) {
				thanked.sendSystemMessage(ServerText.tr("fairtrade.union.thanks.missed", Villages.whose(level, bell), Villages.at(bell)).withStyle(ChatFormatting.GRAY));
			}

			return ended;
		}

		gift(level, bell, giver, player);
		// A singing fish near the bell strikes up the union's anthem, and the player gets its sheet of music.
		com.vvvlg.fairtrade.fish.SingingFish.anthem(level, bell, player);
		com.vvvlg.fairtrade.fish.SingingFish.anthemSheet(player);
		FairTradeAdvancements.award(player, FairTradeAdvancements.THANKED);
		FairTradeAdvancements.awardNext(player, FairTradeAdvancements.THREE_THANKS);
		Component whose = Villages.whose(level, bell);
		tell(level, bell, player.getUUID(),
			ServerText.tr("fairtrade.union.thanks.given", giver.getDisplayName(), whose, Villages.at(bell)).withStyle(ChatFormatting.GREEN),
			ServerText.tr("fairtrade.union.thanks.given_others", whose, Villages.at(bell), player.getDisplayName()).withStyle(ChatFormatting.GREEN));
		return ended;
	}

	/**
	 * The gift, wrapped: thanks_gift emeralds, a flower and something more by luck inside (see {@link UnionMath#gift}),
	 * into the player's inventory (at their feet if it is full).
	 */
	private static void gift(ServerLevel level, BlockPos bell, Villager giver, ServerPlayer player) {
		List<UnionMath.GiftItem> gift = UnionMath.gift(ConfigManager.get().rallies.thanksGift, level.getRandom()::nextInt);
		ThanksGift.give(level, player, ThanksGift.item(giver.getDisplayName(), level, bell, gift));
		giver.getLookControl().setLookAt(player);
		WorkAnimation.swing(level, giver);
		giver.playSound(SoundEvents.VILLAGER_CELEBRATE, 1.0F, 1.0F);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getEyeY(), player.getZ(), 10, 0.5, 0.5, 0.5, 0.0);
		level.playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.0F);
	}

	/** Whom the villagers gathered at the bell look at: the player they thank, while close enough; else null. */
	public static @Nullable Player thanked(ServerLevel level, Rallying rallying) {
		if (rallying.thanked() == null || !(level.getPlayerByUUID(rallying.thanked()) instanceof Player player) || player.isSpectator()
			|| !player.blockPosition().closerThan(rallying.bell(), THANKED_LOOK_RADIUS)) {
			return null;
		}

		return player;
	}

	// ---- Paying the union off --------------------------------------------------------------------------------------

	/** A player right-clicks a bell with emeralds while its village rallies: payoff emeralds end the rally. */
	public static InteractionResult onUseBlock(Player player, Level level, InteractionHand hand, BlockHitResult hit) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer) || player.isSpectator()
			|| player.isSecondaryUseActive() || !enabled()) {
			return InteractionResult.PASS;
		}

		ItemStack held = player.getItemInHand(hand);
		BlockPos bell = hit.getBlockPos();
		if (!held.is(Items.EMERALD) || !(serverLevel.getBlockEntity(bell) instanceof BellBlockEntity)) {
			return InteractionResult.PASS;
		}

		UnionState state = at(serverLevel, bell);
		if (state == null || state.activeRally().isEmpty()) {
			return InteractionResult.PASS;
		}

		int payoff = UnionMath.payoff(state, state.activeRally().get(), state.day(), ConfigManager.get().rallies);
		if (held.getCount() < payoff && !player.hasInfiniteMaterials()) {
			serverPlayer.sendOverlayMessage(ServerText.tr("fairtrade.union.payoff_needed", payoff).withStyle(ChatFormatting.RED));
			return InteractionResult.FAIL;
		}

		held.consume(payoff, player);
		finish(serverLevel, bell, state, UnionMath.Outcome.PAID, serverPlayer);
		return InteractionResult.SUCCESS;
	}

	// ---- Reports ---------------------------------------------------------------------------------------------------

	/** The villager's village is rallying: it trades with nobody. */
	public static boolean striking(Villager villager, ServerLevel level) {
		BlockPos bell = enabled() ? Laws.bellOf(villager, level) : null;
		UnionState state = bell != null ? at(level, bell) : null;
		return state != null && state.activeRally().isPresent();
	}

	/** The line for a villager's report: its village is on strike, or grumbling; null if neither. */
	public static @Nullable Component villagerLine(Villager villager, ServerLevel level) {
		BlockPos bell = enabled() ? Laws.bellOf(villager, level) : null;
		UnionState state = bell != null ? at(level, bell) : null;
		UnionState.Rally rally = state != null ? state.rally().orElse(null) : null;
		if (rally == null) {
			return state != null ? state.thanks().map(t -> ServerText.tr("fairtrade.union.inspect.thanking", t.name()).withStyle(ChatFormatting.GREEN))
				.orElse(null) : null;
		}

		return rally.active()
			? ServerText.tr("fairtrade.union.inspect.striking", rally.culpritName(), demands(rally.demands())).withStyle(ChatFormatting.RED)
			: ServerText.tr("fairtrade.union.inspect.grumbling", rally.culpritName()).withStyle(ChatFormatting.GOLD);
	}

	/** What the union at the bell is up to, line by line: the rally, then what it holds against each player. */
	public static List<Component> report(ServerLevel level, BlockPos bell) {
		List<Component> lines = new ArrayList<>();
		UnionState state = enabled() ? at(level, bell) : null;
		if (state == null) {
			return lines;
		}

		state.rally().ifPresent(r -> lines.add(ServerText.tr(r.active() ? "fairtrade.union.report.rallying" : "fairtrade.union.report.planned",
			r.culpritName(), demands(r.demands())).withStyle(r.active() ? ChatFormatting.RED : ChatFormatting.GOLD)));
		state.rally().map(r -> Petitions.reportLine(r, state.day())).ifPresent(lines::add);
		state.rally().filter(r -> !r.active() && state.day() >= r.day()).ifPresent(r ->
			lines.add(ServerText.tr("fairtrade.union.report.waiting", r.culpritName()).withStyle(ChatFormatting.GRAY)));
		if (state.rally().isEmpty() && state.nextRallyDay() > state.day()) {
			lines.add(ServerText.tr("fairtrade.union.report.break", state.nextRallyDay() - state.day()).withStyle(ChatFormatting.GRAY));
		}

		FairTradeConfig.Rallies config = ConfigManager.get().rallies;
		state.thanks().ifPresent(t -> lines.add(ServerText.tr("fairtrade.union.report.thanks", t.name()).withStyle(ChatFormatting.GREEN)));
		if (config.thanks && state.thanks().isEmpty()) {
			UnionState.Patron best = UnionState.Patron.NONE;
			for (UnionState.Patron patron : state.patrons().values()) {
				if (patron.trades() > best.trades()) {
					best = patron;
				}
			}

			if (best.trades() > 0) {
				lines.add(ServerText.tr("fairtrade.union.report.patron", best.name(), best.trades(), config.thanksMinTrades).withStyle(ChatFormatting.GRAY));
			}

			if (state.nextThanksDay() > state.day()) {
				lines.add(ServerText.tr("fairtrade.union.report.thanks_break", state.nextThanksDay() - state.day()).withStyle(ChatFormatting.GRAY));
			}
		}

		for (UnionState.Grievance g : state.grievances().values()) {
			if (g.boycotted(state.day())) {
				lines.add(ServerText.tr("fairtrade.union.report.boycott", g.name(), g.boycottUntil() - state.day()).withStyle(ChatFormatting.DARK_RED));
			} else if (g.points() > 0) {
				lines.add(ServerText.tr("fairtrade.union.report.grievance", g.name(), g.points(), config.threshold, demands(g.reasons()))
					.withStyle(ChatFormatting.YELLOW));
			}

			if (g.ignored() > 0 && !g.boycotted(state.day())) {
				lines.add(ServerText.tr("fairtrade.union.report.ignored", g.name(), g.ignored(), config.boycottAfter).withStyle(ChatFormatting.GRAY));
			}
		}

		// The union goes on through its villagers: with none left, its days stand still.
		if (!lines.isEmpty() && level.getEntitiesOfClass(Villager.class, new AABB(bell).inflate(VILLAGE_RADIUS),
			villager -> bell.equals(Laws.bellOf(villager, level))).isEmpty()) {
			lines.add(ServerText.tr("fairtrade.union.report.deserted").withStyle(ChatFormatting.GRAY));
		}

		return lines;
	}

	/**
	 * For /fairtrade rally debug: why the picketers don't break the prisoner out or what they break now, and what the
	 * village's iron golem does about each player the union holds something against.
	 */
	public static List<Component> debug(ServerLevel level, BlockPos bell) {
		List<Component> lines = new ArrayList<>();
		UnionState state = enabled() ? at(level, bell) : null;
		if (state == null) {
			lines.add(ServerText.tr("fairtrade.union.debug.off").withStyle(ChatFormatting.GRAY));
			return lines;
		}

		lines.add(ServerText.tr("fairtrade.union.debug.breakout", Breakout.status(level, bell, state)).withStyle(ChatFormatting.GOLD));
		List<Component> golem = GolemWarning.status(level, bell, state);
		if (golem.isEmpty()) {
			lines.add(ServerText.tr("fairtrade.union.debug.golem", ServerText.tr("fairtrade.union.debug.golem.nobody")).withStyle(ChatFormatting.GOLD));
		}

		for (Component line : golem) {
			lines.add(ServerText.tr("fairtrade.union.debug.golem", line).withStyle(ChatFormatting.GOLD));
		}

		return lines;
	}

	// ---- Commands ----------------------------------------------------------------------------------------------------

	/** Starts a rally against the player now (an operator's command), whatever the village holds against them. */
	public static boolean start(ServerLevel level, BlockPos bell, ServerPlayer culprit) {
		UnionState state = at(level, bell);
		if (state == null) {
			return false;
		}

		if (state.rally().isPresent()) {
			state = UnionMath.end(state, UnionMath.Outcome.CALLED_OFF, state.day(), ConfigManager.get().rallies);
			// The old rally's break-out is no business of the new one's.
			Breakout.end(level, bell);
		}

		UnionState.Grievance g = state.grievance(culprit.getUUID());
		Set<UnionState.Reason> rallying = UnionMath.rallying(g.reasons());
		Set<UnionState.Reason> demands = rallying.isEmpty() ? Set.of(UnionState.Reason.PRISONERS) : rallying;
		Optional<UUID> prisoner = prisoner(level, bell, demands, g);
		UnionState.Rally rally = new UnionState.Rally(culprit.getUUID(), culprit.getScoreboardName(), demands, state.day(), true, prisoner,
			Optional.empty());
		UnionState started = UnionMath.start(state, rally, state.day(), tick(level)).withDay(state.day(), state.grievances(), 0L)
			.withThanks(Optional.empty(), state.nextThanksDay());
		save(level, bell, started);
		UPDATED.remove(GlobalPos.of(level.dimension(), bell));
		tell(level, bell, culprit.getUUID(), ServerText.tr("fairtrade.union.started", Villages.whose(level, bell), Villages.at(bell), rally.culpritName(), demands(demands),
			UnionMath.payoff(started, rally, state.day(), ConfigManager.get().rallies)).withStyle(ChatFormatting.GOLD));
		return true;
	}

	/**
	 * The rally demo: the village holds every kind of grievance against the player (a point each) and rallies against
	 * them now, demanding it all put right; out of working hours too, till stopped or the day ends.
	 */
	public static boolean startDemo(ServerLevel level, BlockPos bell, ServerPlayer culprit) {
		UnionState state = at(level, bell);
		if (state == null) {
			return false;
		}

		// Everything a rally may demand (hits never are).
		for (UnionState.Reason reason : UnionState.Reason.values()) {
			if (!reason.rallies()) {
				continue;
			}

			state = UnionMath.offend(state, culprit.getUUID(), culprit.getScoreboardName(), reason, 1, state.day());
		}

		save(level, bell, state);
		DEMOS.add(GlobalPos.of(level.dimension(), bell));
		return start(level, bell, culprit);
	}

	/**
	 * Plans a rally against the player for tomorrow (an operator's command) and hands them its petition at once:
	 * demanding what the village holds against them, or everything that can be put right if nothing.
	 */
	public static boolean petition(ServerLevel level, BlockPos bell, ServerPlayer culprit) {
		UnionState state = at(level, bell);
		if (state == null) {
			return false;
		}

		if (state.rally().isPresent()) {
			state = finish(level, bell, state, UnionMath.Outcome.CALLED_OFF, null);
		}

		UnionState.Grievance g = state.grievance(culprit.getUUID());
		Set<UnionState.Reason> rallying = UnionMath.rallying(g.reasons());
		Set<UnionState.Reason> demands = rallying.isEmpty()
			? Set.of(UnionState.Reason.PRISONERS, UnionState.Reason.OVERWORK, UnionState.Reason.CHILDREN) : rallying;
		UnionState.Rally rally = new UnionState.Rally(culprit.getUUID(), culprit.getScoreboardName(), demands, state.day() + 1, false, Optional.empty(),
			Optional.empty());
		UnionState planned = state.withRally(Optional.of(rally)).withDay(state.day(), state.grievances(), 0L).withThanks(Optional.empty(),
			state.nextThanksDay());
		save(level, bell, Petitions.give(level, bell, planned, rally, culprit, ServerText.tr("fairtrade.petition.from_village")));
		UPDATED.remove(GlobalPos.of(level.dimension(), bell));
		return true;
	}

	/**
	 * Gathers the villagers at the bell to thank the player now (an operator's command), whatever they traded and whatever
	 * the village is like; out of working hours too, till the player comes, it is stopped or the day ends. A rally there
	 * is called off.
	 */
	public static boolean startThanks(ServerLevel level, BlockPos bell, ServerPlayer player) {
		UnionState state = at(level, bell);
		if (state == null) {
			return false;
		}

		if (state.rally().isPresent()) {
			state = finish(level, bell, state, UnionMath.Outcome.CALLED_OFF, null);
		}

		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		DEMOS.add(key);
		UPDATED.remove(key);
		thank(level, bell, state.withThanks(Optional.empty(), state.nextThanksDay()), player);
		return true;
	}

	/** Calls off the rally at the bell, planned or going on, or the thanks; false if there is neither. */
	public static boolean stop(ServerLevel level, BlockPos bell) {
		UnionState state = at(level, bell);
		if (state != null && state.rally().isEmpty() && state.thanks().isPresent()) {
			endThanks(level, bell, state, null, null);
			return true;
		}

		if (state == null || state.rally().isEmpty()) {
			return false;
		}

		finish(level, bell, state, UnionMath.Outcome.CALLED_OFF, null);
		return true;
	}

	/** Forgets everything the village holds against the player, boycott included. */
	public static boolean forgive(ServerLevel level, BlockPos bell, UUID player) {
		UnionState state = at(level, bell);
		if (state == null || !state.grievances().containsKey(player)) {
			return false;
		}

		if (state.rally().filter(r -> r.culprit().equals(player) && r.active()).isPresent()) {
			state = finish(level, bell, state, UnionMath.Outcome.CALLED_OFF, null);
		}

		save(level, bell, UnionMath.forgive(state, player, UnionJournal.Kind.FORGIVEN, state.day(), tick(level)));
		return true;
	}

	// ---- Debug tools (/fairtrade debug) ------------------------------------------------------------------------------

	/**
	 * Holds points against the player as if they had just done it, without the once-a-day limits of the real offences.
	 * The villager it was about (or null) goes into the journal, and for cells and boats is the prisoner to let out. The
	 * break after the last rally is over, so the points bring a rally on at once rather than in a few days.
	 */
	public static boolean debugOffend(ServerLevel level, BlockPos bell, ServerPlayer player, UnionState.Reason reason, UnionState.Cause cause, int points,
		@Nullable Villager about) {
		UnionState state = enabled() ? at(level, bell) : null;
		if (state == null) {
			return false;
		}

		if (state.nextRallyDay() > state.day()) {
			save(level, bell, state.withDay(state.day(), state.grievances(), state.day()));
		}

		boolean prisoner = about != null && (cause == UnionState.Cause.CELLS || cause == UnionState.Cause.BOATS);
		offend(level, bell, player.getUUID(), player.getScoreboardName(), reason, cause, points, about != null ? who(about) : "",
			prisoner ? about.getUUID() : null);
		UPDATED.remove(GlobalPos.of(level.dimension(), bell));
		return true;
	}

	/**
	 * Sets what the player's grievance escalated to: the rallies they ignored, and a boycott from today (or none). The
	 * golem's warning is due again today, at once.
	 */
	public static boolean debugEscalate(ServerLevel level, BlockPos bell, ServerPlayer player, int ignored, boolean boycott) {
		UnionState state = enabled() ? at(level, bell) : null;
		if (state == null) {
			return false;
		}

		UnionState.Grievance g = state.grievance(player.getUUID());
		long until = boycott ? state.day() + Math.max(1, ConfigManager.get().rallies.boycottDays) : 0L;
		save(level, bell, state.withGrievance(player.getUUID(), new UnionState.Grievance(player.getScoreboardName(), g.ordinaryPoints(), g.reasons(), g.lastDay(),
			Math.max(0, ignored), until, -1L, g.causes(), g.prisoners(), g.wrecked(), g.cures())));
		GolemWarning.clear();
		UPDATED.remove(GlobalPos.of(level.dimension(), bell));
		return true;
	}

	/** Forgets everything the union at the bell knows: the rally or thanks called off, every grievance, the breaks between rallies. */
	public static boolean debugReset(ServerLevel level, BlockPos bell) {
		UnionState state = enabled() ? at(level, bell) : null;
		if (state == null) {
			return false;
		}

		stop(level, bell);
		Breakout.end(level, bell);
		GlobalPos key = GlobalPos.of(level.dimension(), bell);
		DEMOS.remove(key);
		GIVERS.remove(key);
		SPEECHES.remove(key);
		UPDATED.remove(key);
		save(level, bell, UnionState.EMPTY);
		return true;
	}
}
