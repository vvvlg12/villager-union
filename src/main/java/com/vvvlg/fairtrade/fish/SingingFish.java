package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.FishScore;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.speech.Speech;
import com.vvvlg.fairtrade.speech.SpeechLines;
import com.vvvlg.fairtrade.text.ServerText;
import com.vvvlg.fairtrade.union.Union;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.ai.behavior.BlockPosTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The singing fish on its plaque: a press of its button (or a redstone signal) and it turns out from the plaque and
 * sings one of the songs it knows ({@link FishSongs}), with its kind's voice, a band playing along. Sneaking, the press
 * picks the next song instead. It runs on a battery that redstone dust charges; a dead one only twitches.
 *
 * <p>While it sings, villagers near come to listen and dance, cats come and stare. Too many songs a day and the
 * villagers grumble instead. Singing wakes villagers asleep near it, and the union holds that against whoever started
 * the song (for a redstone signal, whoever hung the fish). A comparator next to it reads the song's number while it sings.
 *
 * <p>The server plays every note and sends the clients the voice's notes and the start, and each client moves the fish
 * from them ({@link FishScore}), so all see it sing in time with what they hear.
 */
public final class SingingFish {
	static final long DAY = 24000L;

	/** The fish's day: the count of whole days of game time. */
	public static long today(ServerLevel level) {
		return Math.floorDiv(level.getGameTime(), DAY);
	}
	/** How far players read what the fish is singing, in blocks. */
	private static final double TELL = 16.0;
	/** Villagers this close to the fish dance; farther ones walk up. */
	private static final double DANCE = 4.5;
	/** A cat this near the spot in front of the fish (two blocks out) sits down there to watch it. */
	private static final double CAT_NEAR = 1.75;

	private SingingFish() {
	}

	/** What a fish keeps in the world. */
	public static final class Memory {
		/** The song picked by a sneaking press, by its id; "" for the first one. */
		public String song = "";
		/** Songs left in the battery; -1 for a full one (a fish not yet sung). */
		public int charge = -1;
		/** Songs it has sung, all told. */
		public int plays;
		/** The world's day of {@link #playsToday}. */
		public long day = -1;
		public int playsToday;
		/** Who hung it, as a UUID's text; "" for nobody known. */
		public String owner = "";
		/** Its name from an anvil, or "". */
		public String name = "";
		/** Nights it woke the village (each counted once), the last of them, and the day of the protest that earned. */
		public int wakeNights;
		public long lastWake = -1;
		public long protestDay = -1;
		/** Who woke them the last time, as a UUID's text: the protest is against their fish. */
		public String protestCulprit = "";
	}

	/** The song being sung: what the clients get, and what only the server keeps to play it. */
	public static final class Show {
		/** The game time of the press; -1 for none. */
		public long start = -1;
		public int stepTicks = 3;
		/** How many steps the song lasts (its longest part). */
		public int steps;
		/** The voice, in {@link FishScore} words. */
		public String voice = "";
		/** The chorus ranges, flat. */
		public int[] chorus = new int[0];
		/** The game time a dead battery twitched; -1 for none. */
		public long twitch = -1;
		/** The voice as steps, worked out once on a client. */
		@Nullable int[] parsed;
		// The server's own.
		@Nullable FishSong song;
		int number;
		float pitch = 1.0F;
		@Nullable UUID culprit;
		long restUntil;
		boolean powered;
		boolean ended = true;
		boolean grumbled;
		/** The cats that sat down to watch this song: they get up when it ends. */
		final java.util.Set<UUID> cats = new java.util.HashSet<>();

		public int[] voiceSteps() {
			if (this.parsed == null) {
				this.parsed = FishScore.parse(this.voice);
			}

			return this.parsed;
		}

		/** Whether the fish is anywhere in its show at this game time: turning out, singing or turning back. */
		public boolean on(long now) {
			return this.start >= 0 && now - this.start < FishScore.showTicks(this.steps, this.stepTicks);
		}
	}

	public static boolean enabled() {
		FairTradeConfig config = ConfigManager.get();
		return config.enabled && config.fish.enabled;
	}

	/** Songs a full battery holds; 0 with no battery. */
	private static int full() {
		return ConfigManager.get().fish.batterySongs;
	}

	private static int charge(Memory memory) {
		return memory.charge < 0 ? full() : Math.min(memory.charge, full());
	}

	// ---- Presses -------------------------------------------------------------------------------------------------------

	/** The button: sings the song picked. A player, or null for a redstone signal. */
	public static void press(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, @Nullable ServerPlayer player) {
		if (!enabled()) {
			tell(player, ServerText.tr("fairtrade.fish.off"));
			return;
		}

		long now = level.getGameTime();
		Show show = fish.show;
		if (show.on(now) || now < show.restUntil) {
			return;
		}

		FairTradeConfig.Fish config = ConfigManager.get().fish;
		Memory memory = fish.memory;
		List<FishSongs.Entry> songs = songs(state);
		if (songs.isEmpty() || full() > 0 && charge(memory) <= 0) {
			twitch(level, pos, state, fish);
			tell(player, ServerText.tr(songs.isEmpty() ? "fairtrade.fish.no_songs" : "fairtrade.fish.battery_dead"));
			return;
		}

		int index = index(songs, memory.song);
		FishSongs.Entry entry = songs.get(index);
		FishSong song = entry.song();
		boolean low = full() > 0 && charge(memory) <= Math.ceil(full() * config.lowBattery);
		if (full() > 0) {
			// A plain fish eats batteries: a song costs it more.
			memory.charge = Math.max(0, charge(memory) - (fancy(state) ? 1 : config.plainCost));
		}

		long day = Math.floorDiv(level.getGameTime(), DAY);
		if (memory.day != day) {
			memory.day = day;
			memory.playsToday = 0;
		}

		memory.plays++;
		memory.playsToday++;
		fish.setChanged();

		show.start = now;
		show.twitch = -1;
		show.song = song;
		show.stepTicks = song.step() + (low ? 1 : 0);
		show.voice = song.sungVoice();
		show.chorus = song.chorusSteps();
		show.parsed = null;
		show.steps = song.steps();
		show.number = index + 1;
		show.pitch = low ? 0.94F : 1.0F;
		show.culprit = player != null ? player.getUUID() : owner(memory);
		show.ended = false;
		show.grumbled = false;
		level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
		level.updateNeighbourForOutputSignal(pos, state.getBlock());

		Vec3 mouth = point(pos, state, 2.0, 8.5, 11.0);
		level.playSound(null, mouth.x, mouth.y, mouth.z, flop(state), SoundSource.RECORDS, 0.6F, 1.0F);
		Component title = ServerText.tr(song.title());
		MutableComponent singer = fish.memory.name.isEmpty() ? ServerText.tr("block.fairtrade.singing_fish") : Component.literal(fish.memory.name);
		MutableComponent line = ServerText.tr("fairtrade.fish.sings", singer.withStyle(ChatFormatting.AQUA), title.copy().withStyle(ChatFormatting.YELLOW));
		if (low) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.battery_low").withStyle(ChatFormatting.RED));
		}

		for (ServerPlayer near : level.getPlayers(p -> p.distanceToSqr(Vec3.atCenterOf(pos)) < TELL * TELL)) {
			near.sendOverlayMessage(line);
		}

		ServerPlayer credited = player != null ? player : nearest(level, pos);
		if (credited != null) {
			FairTradeAdvancements.award(credited, FairTradeAdvancements.SINGING_FISH);
			if (memory.plays >= config.enoughSongs) {
				FairTradeAdvancements.award(credited, FairTradeAdvancements.ENOUGH_ALREADY);
			}
		}

		wake(level, pos, fish, config);
	}

	/** A sneaking press: the next song, for the next press. */
	public static void cycle(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, ServerPlayer player) {
		List<FishSongs.Entry> songs = songs(state);
		if (songs.isEmpty()) {
			tell(player, ServerText.tr("fairtrade.fish.no_songs"));
			return;
		}

		if (!fancy(state)) {
			// A plain fish knows one song.
			tell(player, ServerText.tr("fairtrade.fish.one_song", ServerText.tr(songs.getFirst().song().title()).withStyle(ChatFormatting.YELLOW)));
			return;
		}

		int next = (index(songs, fish.memory.song) + 1) % songs.size();
		fish.memory.song = songs.get(next).id().toString();
		fish.setChanged();
		level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.4F, 1.6F);
		tell(player, ServerText.tr("fairtrade.fish.next", ServerText.tr(songs.get(next).song().title()).withStyle(ChatFormatting.YELLOW), next + 1, songs.size()));
	}

	/** Redstone dust in hand: charges the battery. Whether it took the dust. */
	public static boolean charge(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, Player player, ItemStack dust) {
		if (full() <= 0) {
			return false;
		}

		Memory memory = fish.memory;
		if (charge(memory) >= full()) {
			tell(player, ServerText.tr("fairtrade.fish.battery_full", full()));
			return true;
		}

		memory.charge = Math.min(full(), charge(memory) + ConfigManager.get().fish.chargePerDust);
		fish.setChanged();
		if (!player.getAbilities().instabuild) {
			dust.shrink(1);
		}

		level.playSound(null, pos, SoundEvents.COMPARATOR_CLICK, SoundSource.BLOCKS, 0.6F, 1.4F);
		Vec3 at = Vec3.atCenterOf(pos);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 8, 0.3, 0.3, 0.3, 0.05);
		tell(player, ServerText.tr("fairtrade.fish.battery", memory.charge, full()));
		return true;
	}

	/** A dead battery or no songs: a twitch and a sad flop. */
	private static void twitch(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		long now = level.getGameTime();
		if (fish.show.twitch >= 0 && now - fish.show.twitch < FishScore.TWITCH) {
			return;
		}

		fish.show.twitch = now;
		level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
		level.playSound(null, pos, flop(state), SoundSource.RECORDS, 0.4F, 0.7F);
	}

	// ---- The song -------------------------------------------------------------------------------------------------------

	/** Every tick, on the server: a redstone signal coming on starts a song; the song plays note by note. */
	public static void tick(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		Show show = fish.show;
		boolean powered = level.hasNeighborSignal(pos);
		if (powered && !show.powered) {
			press(level, pos, state, fish, null);
		}

		show.powered = powered;
		if ((level.getGameTime() + pos.hashCode()) % 20 == 0) {
			FishProtest.second(level, pos, fish, Math.floorDiv(level.getGameTime(), DAY));
		}

		if (show.ended || show.song == null) {
			return;
		}

		long now = level.getGameTime();
		long sung = now - show.start - FishScore.LEAD;
		if (!show.on(now)) {
			// The fish lies flat again: the comparator goes quiet, and the fish rests a little.
			show.ended = true;
			show.restUntil = now + ConfigManager.get().fish.pauseSeconds * 20L;
			standUp(level, pos, show);
			level.updateNeighbourForOutputSignal(pos, state.getBlock());
			return;
		}

		if (sung >= 0 && sung % show.stepTicks == 0 && sung / show.stepTicks < show.steps) {
			play(level, pos, state, fish, (int) (sung / show.stepTicks));
		}

		if (sung >= 0 && sung % 20 == 0 && sung / show.stepTicks < show.steps) {
			listen(level, pos, state, fish);
		}

		if (sung >= 0 && sung / show.stepTicks < show.steps) {
			watch(level, pos, state, fish, sung % 10 == 0);
		}
	}

	private static void play(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, int step) {
		Show show = fish.show;
		FishSong song = show.song;
		if (song == null) {
			return;
		}

		float loud = (float) ConfigManager.get().fish.volume;
		Vec3 mouth = point(pos, state, 2.0, 8.5, 10.5);
		int voice = FishScore.noteAt(show.voiceSteps(), step);
		if (voice >= 0) {
			NoteBlockInstrument instrument = kind(state).voice();
			level.playSound(null, mouth.x, mouth.y, mouth.z, instrument.getSoundEvent().value(), SoundSource.RECORDS, loud, FishScore.pitch(voice) * show.pitch);
			// A note particle out of the mouth, its colour by the note as a note block's.
			level.sendParticles(ParticleTypes.NOTE, mouth.x, mouth.y + 0.25, mouth.z, 0, voice / 24.0, 0.0, 0.0, 1.0);
		}

		Vec3 middle = Vec3.atCenterOf(pos);
		FishKind kind = kind(state);
		boolean home = ConfigManager.get().fish.homeBands && song.local() && !song.home().equals(kind.getSerializedName());
		int tuned = 0;
		for (FishSong.Part part : song.parts()) {
			Optional<NoteBlockInstrument> instrument = part.sound();
			if (home && instrument.isPresent()) {
				NoteBlockInstrument own = instrument.get();
				instrument = Optional.of(kind.band(own, tuned));
				if (FishKind.tuned(own)) {
					tuned++;
				}
			}

			int note = FishScore.noteAt(FishScore.parse(part.notes()), step % song.length());
			if (note >= 0 && instrument.isPresent()) {
				level.playSound(null, middle.x, middle.y, middle.z, instrument.get().getSoundEvent().value(), SoundSource.RECORDS, loud * part.volume(),
					FishScore.pitch(note) * show.pitch);
			}
		}
	}

	/** What a comparator next to the fish reads: the song's number while it sings (1 the first), 0 when it is quiet. */
	public static int signal(SingingFishBlockEntity fish, long now) {
		Show show = fish.show;
		return !show.ended && show.on(now) ? Math.min(15, Math.max(1, show.number)) : 0;
	}

	// ---- Listeners -------------------------------------------------------------------------------------------------------

	/** Once a second while it sings: villagers come to listen and dance (or grumble at a fish sung too much), cats stare. */
	private static void listen(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		Vec3 front = point(pos, state, 8.0, 0.0, -24.0);
		BlockPos spot = BlockPos.containing(front.x, pos.getY(), front.z);
		Vec3 center = Vec3.atCenterOf(pos);
		boolean annoyed = config.annoyAfter > 0 && fish.memory.playsToday > config.annoyAfter;
		if (config.listenRadius > 0) {
			List<Villager> villagers = level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(config.listenRadius), v -> v.isAlive() && !v.isBaby()
				&& !v.isSleeping() && !v.getBrain().isActive(Activity.REST) && v.getTradingPlayer() == null && Union.rallying(v) == null && !Contracts.isHired(v));
			villagers.sort(Comparator.comparingDouble(v -> v.distanceToSqr(center)));
			if (annoyed) {
				if (!fish.show.grumbled && !villagers.isEmpty()) {
					fish.show.grumbled = true;
					Villager grumbler = villagers.getFirst();
					grumbler.getLookControl().setLookAt(center.x, center.y, center.z);
					Speech.say(Speech.line(grumbler, Speech.pick(SpeechLines.FISH_ANNOYED, grumbler.getRandom())));
				}
			} else {
				int count = 0;
				for (Villager villager : villagers) {
					if (count++ >= config.listeners) {
						break;
					}

					villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(pos));
					if (villager.distanceToSqr(center) > DANCE * DANCE) {
						villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(spot, 0.5F, 2));
						continue;
					}

					// Dancing: a hop now and then, a note over its head.
					villager.getLookControl().setLookAt(center.x, center.y, center.z);
					if (villager.getRandom().nextInt(3) == 0 && villager.onGround()) {
						villager.getJumpControl().jump();
					}

					level.sendParticles(ParticleTypes.NOTE, villager.getX(), villager.getEyeY() + 0.6, villager.getZ(), 0, villager.getRandom().nextDouble(),
						0.0, 0.0, 1.0);
					if (villager.getRandom().nextInt(8) == 0) {
						villager.playSound(SoundEvents.VILLAGER_CELEBRATE, 0.6F, 1.0F);
					}
				}
			}
		}

	}

	/**
	 * Every tick while it sings: cats near come up to the fish, sit down in front of it and stare until the song ends (their
	 * own wandering would take them off again, so they are held). The way there is looked up now and then, not every tick.
	 */
	private static void watch(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, boolean walk) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		if (config.catRadius <= 0) {
			return;
		}

		Vec3 center = Vec3.atCenterOf(pos);
		Vec3 front = point(pos, state, 8.0, 0.0, -24.0);
		for (Cat cat : level.getEntitiesOfClass(Cat.class, new AABB(pos).inflate(config.catRadius), c -> c.isAlive() && !c.isOrderedToSit()
			&& !c.isLeashed() && !c.isPassenger() && !c.isBaby())) {
			if (!claim(cat, pos, level.getGameTime())) {
				continue;
			}

			cat.getLookControl().setLookAt(center.x, center.y, center.z, 30.0F, 30.0F);
			if (cat.distanceToSqr(front.x, cat.getY(), front.z) > CAT_NEAR * CAT_NEAR) {
				// A wild cat shies away from players: the fish draws it back whenever that took its way, not only now and then.
				if (walk || level.getGameTime() % 4 == 0 && !BlockPos.containing(front).equals(cat.getNavigation().getTargetPos())) {
					cat.getNavigation().moveTo(front.x, front.y, front.z, 0.9);
				}

				continue;
			}

			cat.getNavigation().stop();
			cat.setInSittingPose(true);
			if (fish.show.cats.add(cat.getUUID())) {
				cat.playAmbientSound();
			} else if (walk && cat.getRandom().nextInt(8) == 0) {
				cat.playAmbientSound();
			}
		}
	}

	/** Which fish each cat watches (and when it last did): one cat, one fish, the nearest singing one. */
	private static final java.util.Map<UUID, Watching> WATCHING = new java.util.concurrent.ConcurrentHashMap<>();

	private record Watching(BlockPos fish, long time) {
	}

	/** Whether this fish has the cat: it had it, or the cat watches none now, or this one is nearer. */
	private static boolean claim(Cat cat, BlockPos pos, long now) {
		Watching had = WATCHING.get(cat.getUUID());
		boolean mine = had == null || had.fish().equals(pos) || now - had.time() > 5
			|| cat.distanceToSqr(Vec3.atCenterOf(pos)) < cat.distanceToSqr(Vec3.atCenterOf(had.fish())) - 1.0;
		if (mine) {
			WATCHING.put(cat.getUUID(), new Watching(pos.immutable(), now));
		}

		return mine;
	}

	/** The song is over: the cats that sat to watch it get up and go about their day. */
	private static void standUp(ServerLevel level, BlockPos pos, Show show) {
		for (UUID id : show.cats) {
			WATCHING.remove(id);
			if (level.getEntity(id) instanceof Cat cat && !cat.isOrderedToSit()) {
				cat.setInSittingPose(false);
			}
		}

		show.cats.clear();
		WATCHING.values().removeIf(watching -> watching.fish().equals(pos));
	}

	/** At the start of a song: villagers asleep near wake up, grumble, and the union holds it against whoever started it. */
	private static void wake(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, FairTradeConfig.Fish config) {
		Show show = fish.show;
		if (config.wakeRadius <= 0) {
			return;
		}

		List<Villager> woken = new ArrayList<>();
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(config.wakeRadius), v -> v.isAlive() && v.isSleeping())) {
			villager.stopSleeping();
			woken.add(villager);
		}

		if (woken.isEmpty()) {
			return;
		}

		Villager grumbler = woken.getFirst();
		Speech.say(Speech.line(grumbler, Speech.pick(SpeechLines.FISH_WOKEN, grumbler.getRandom())).tone(ChatFormatting.RED));
		if (config.nightPoints > 0 && show.culprit != null && !grumbler.isBaby()) {
			BlockPos bell = Laws.bellOf(grumbler, level);
			if (bell != null) {
				Union.fishNoise(level, bell, grumbler, show.culprit, config.nightDays, config.nightPoints);
			}
		}

		if (!grumbler.isBaby()) {
			FishProtest.woken(level, fish, show.culprit, grumbler, Math.floorDiv(level.getGameTime(), DAY));
		}
	}

	// ---- Helpers ---------------------------------------------------------------------------------------------------------

	/**
	 * The songs this fish sings in turn: a deluxe one every song of the day, its homeland's first (after a holiday's); a plain
	 * one only its homeland's (or the one the settings name).
	 */
	public static List<FishSongs.Entry> songs(BlockState state) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		List<FishSongs.Entry> all = FishSongs.INSTANCE.now(config.holidaySongs);
		if (all.isEmpty()) {
			return all;
		}

		String kind = kind(state).getSerializedName();
		FishSongs.Entry own = null;
		for (FishSongs.Entry entry : all) {
			if (entry.song().home().equals(kind)) {
				own = entry;
				break;
			}
		}

		if (fancy(state)) {
			if (own == null) {
				return all;
			}

			List<FishSongs.Entry> sorted = new ArrayList<>(all);
			sorted.remove(own);
			int festive = 0;
			while (festive < sorted.size() && !sorted.get(festive).song().holiday().isEmpty()) {
				festive++;
			}

			sorted.add(festive, own);
			return sorted;
		}

		FishSongs.Entry named = config.plainSong.equals("home") ? null : FishSongs.INSTANCE.get(config.plainSong);
		return List.of(named != null ? named : own != null ? own : all.getFirst());
	}

	public static boolean fancy(BlockState state) {
		return state.hasProperty(SingingFishBlock.FANCY) && state.getValue(SingingFishBlock.FANCY);
	}

	private static int index(List<FishSongs.Entry> songs, String id) {
		for (int i = 0; i < songs.size(); i++) {
			if (songs.get(i).id().toString().equals(id)) {
				return i;
			}
		}

		return 0;
	}

	private static @Nullable UUID owner(Memory memory) {
		try {
			return memory.owner.isEmpty() ? null : UUID.fromString(memory.owner);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	private static @Nullable ServerPlayer nearest(ServerLevel level, BlockPos pos) {
		Player player = level.getNearestPlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, TELL, false);
		return player instanceof ServerPlayer serverPlayer ? serverPlayer : null;
	}

	private static void tell(@Nullable Player player, Component message) {
		if (player != null) {
			player.sendOverlayMessage(message);
		}
	}

	public static FishKind kind(BlockState state) {
		return state.hasProperty(SingingFishBlock.KIND) ? state.getValue(SingingFishBlock.KIND) : FishKind.COD;
	}

	private static SoundEvent flop(BlockState state) {
		return switch (kind(state)) {
			case SALMON -> SoundEvents.SALMON_FLOP;
			case TROPICAL -> SoundEvents.TROPICAL_FISH_FLOP;
			case PUFFERFISH -> SoundEvents.PUFFER_FISH_FLOP;
			default -> SoundEvents.COD_FLOP;
		};
	}

	/**
	 * A point of the fish's model (x, y, z in sixteenths, as the fish faces north) in the world, turned the way the fish
	 * faces: as the renderer turns it.
	 */
	public static Vec3 point(BlockPos pos, BlockState state, double x, double y, double z) {
		Direction facing = state.hasProperty(SingingFishBlock.FACING) ? state.getValue(SingingFishBlock.FACING) : Direction.NORTH;
		double angle = Math.toRadians(yaw(facing));
		double dx = x / 16.0 - 0.5;
		double dz = z / 16.0 - 0.5;
		double rx = dx * Math.cos(angle) + dz * Math.sin(angle);
		double rz = -dx * Math.sin(angle) + dz * Math.cos(angle);
		return new Vec3(pos.getX() + 0.5 + rx, pos.getY() + y / 16.0, pos.getZ() + 0.5 + rz);
	}

	/** How far the fish's model is turned about the up axis for a facing, in degrees: north is as drawn. */
	public static float yaw(Direction facing) {
		return 180.0F - facing.toYRot();
	}
}
