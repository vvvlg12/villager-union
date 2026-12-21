package com.vvvlg.fairtrade.fish;

import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.affinity.Affinity;
import com.vvvlg.fairtrade.advancement.FairTradeAdvancements;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.content.FairTradeContent;
import com.vvvlg.fairtrade.contract.Contracts;
import com.vvvlg.fairtrade.core.CustomSong;
import com.vvvlg.fairtrade.core.FishCraze;
import com.vvvlg.fairtrade.core.FishFame;
import com.vvvlg.fairtrade.core.FishScore;
import com.vvvlg.fairtrade.laws.FatigueState;
import com.vvvlg.fairtrade.laws.Laws;
import com.vvvlg.fairtrade.laws.VillageLaws;
import com.vvvlg.fairtrade.market.Markets;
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
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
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
import net.minecraft.world.item.Items;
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
		/** Set with a clock: it sings at sunrise (alarmTime), once a day; the last day it did. */
		public boolean alarm;
		public long lastAlarm = -1;
		/** Songs since its last honey: past fish.hoarse_after it is hoarse. */
		public int wear;
		/** The songs it learned from sheets of music, by their ids. */
		public final List<String> learned = new ArrayList<>();
		/** A radio station: when it sings, the other fish around sing with it. */
		public boolean radio;
		/** Its fame (see FishFame), and the villages it sang in, by their bells (a bell's position as a long, in text). */
		public int fame;
		public final List<String> towns = new ArrayList<>();
		/** The day of the Fish Day it sang at last. */
		public long lastFishDay = -1;
		/** The songs players wrote that it learned, each as {@link com.vvvlg.fairtrade.core.CustomSong} encodes it. */
		public final List<String> custom = new ArrayList<>();
		/** Seconds it has hung over a lit campfire as a legend: enough of them and it is a Stalefish. */
		public int dried;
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
		public @Nullable Identifier songId;
		/** Sung along with another fish (voice only, so many fish don't make a din), so many semitones off its tune. */
		boolean follower;
		int transpose;
		/** Off key in a thunderstorm; hoarse. */
		boolean sour;
		boolean hoarse;
		/** The villagers that were glad of their favourite song, or asked for it, this song. */
		final java.util.Set<UUID> pleased = new java.util.HashSet<>();
		int number;
		float pitch = 1.0F;
		@Nullable UUID culprit;
		long restUntil;
		boolean powered;
		boolean ended = true;
		boolean grumbled;
		/** A hater grumbled at this song. */
		boolean hated;
		/** The most villagers that danced to this song at once, and whether it was the hit of the week. */
		public int dancers;
		public boolean hit;
		/** The wall band members that play along with this song, found when it starts. */
		final List<BlockPos> band = new ArrayList<>();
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
		sing(level, pos, state, fish, player, false, null);
	}

	/**
	 * Starts the song picked, or {@code forced} (the anthem) whatever it knows; {@code alarm}: the morning song of a fish set
	 * with a clock, which wakes nobody up.
	 */
	private static void sing(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, @Nullable ServerPlayer player, boolean alarm,
		FishSongs.@Nullable Entry forced) {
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
		List<FishSongs.Entry> songs = songs(state, fish.memory);
		if (songs.isEmpty() || full() > 0 && charge(memory) <= 0) {
			twitch(level, pos, state, fish);
			tell(player, ServerText.tr(songs.isEmpty() ? "fairtrade.fish.no_songs" : "fairtrade.fish.battery_dead"));
			return;
		}

		int index = forced != null ? Math.max(0, songs.indexOf(forced)) : index(songs, memory.song);
		FishSongs.Entry entry = forced != null ? forced : songs.get(index);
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
		boolean hoarse = hoarse(memory, config);
		memory.wear++;
		fish.setChanged();

		// The weather: rain makes it slow and low, a thunderstorm scares it off key.
		boolean rain = config.weather && level.isRaining();
		boolean thunder = config.weather && level.isThundering();
		show.start = now;
		show.twitch = -1;
		show.song = song;
		show.songId = entry.id();
		show.stepTicks = song.step() + (low ? 1 : 0) + (rain ? 1 : 0);
		show.voice = song.sungVoice();
		show.chorus = song.chorusSteps();
		show.parsed = null;
		show.steps = song.steps();
		show.number = index + 1;
		show.pitch = (low ? 0.94F : 1.0F) * (rain ? 0.94F : 1.0F);
		show.culprit = player != null ? player.getUUID() : owner(memory);
		show.ended = false;
		show.grumbled = false;
		show.follower = false;
		show.hated = false;
		show.dancers = 0;
		show.hit = isHit(level, entry);
		gatherBand(level, pos, show, config);
		show.transpose = 0;
		show.sour = thunder;
		show.hoarse = hoarse;
		show.pleased.clear();
		level.sendBlockUpdated(pos, state, state, Block.UPDATE_ALL);
		level.updateNeighbourForOutputSignal(pos, state.getBlock());
		int choir = 1 + choir(level, pos, entry, show, config);
		int radio = memory.radio && config.radioRadius > 0 ? broadcast(level, pos, show, config) : 0;

		Vec3 mouth = point(pos, state, 2.0, 8.5, 11.0);
		level.playSound(null, mouth.x, mouth.y, mouth.z, flop(state), SoundSource.RECORDS, 0.6F, 1.0F);
		Component title = ServerText.tr(song.title());
		MutableComponent singer = fish.memory.name.isEmpty() ? ServerText.tr("block.fairtrade.singing_fish") : Component.literal(fish.memory.name);
		int rank = config.fame ? FishFame.rank(memory.fame, config.fameStep) : 0;
		MutableComponent named = rank > 0 ? Component.empty().append(ServerText.tr("fairtrade.fish.rank." + rank).withStyle(ChatFormatting.GOLD)).append(" ").append(singer.withStyle(ChatFormatting.AQUA))
			: singer.withStyle(ChatFormatting.AQUA);
		MutableComponent line = ServerText.tr("fairtrade.fish.sings", named, title.copy().withStyle(ChatFormatting.YELLOW));
		boolean festival = fishDay(level);
		if (show.hit) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.hit.line").withStyle(ChatFormatting.GOLD));
		}

		if (festival) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.day.line").withStyle(ChatFormatting.LIGHT_PURPLE));
		}

		if (low) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.battery_low").withStyle(ChatFormatting.RED));
		}

		if (choir > 1) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.choir", choir).withStyle(ChatFormatting.GREEN));
		}

		if (radio > 0) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.radio.on_air", radio).withStyle(ChatFormatting.AQUA));
		}

		if (thunder) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.thunder").withStyle(ChatFormatting.GRAY));
		} else if (rain) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.rain").withStyle(ChatFormatting.GRAY));
		}

		if (hoarse) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.hoarse").withStyle(ChatFormatting.GRAY));
		}

		if (alarm) {
			line.append(" ").append(ServerText.tr("fairtrade.fish.alarm.morning").withStyle(ChatFormatting.GOLD));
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

			if (choir >= 3) {
				FairTradeAdvancements.award(credited, FairTradeAdvancements.FISH_CHOIR);
			}

			if (festival) {
				FairTradeAdvancements.award(credited, FairTradeAdvancements.FISH_DAY);
			}

			if (!show.band.isEmpty()) {
				FairTradeAdvancements.award(credited, FairTradeAdvancements.FISH_BAND);
			}
		}

		if (alarm) {
			morning(level, pos, fish, config);
		} else {
			wake(level, pos, fish, config);
		}
	}

	/** The intervals the fish that sing along take, in turn: a fifth up, an octave down, an octave up, a fourth down, a third up. */
	private static final int[] HARMONY = {7, -12, 12, -5, 4};

	/**
	 * The fish near one that starts a song and know it, quiet and charged, sing along: in time with it, the voice only, each
	 * in its own interval. How many joined.
	 */
	private static int choir(ServerLevel level, BlockPos pos, FishSongs.Entry entry, Show lead, FairTradeConfig.Fish config) {
		if (config.choirRadius <= 0 || config.choirSize <= 1) {
			return 0;
		}

		int radius = config.choirRadius;
		List<BlockPos> near = new ArrayList<>();
		for (BlockPos at : BlockPos.betweenClosed(pos.offset(-radius, -radius, -radius), pos.offset(radius, radius, radius))) {
			if (!at.equals(pos) && level.getBlockEntity(at) instanceof SingingFishBlockEntity) {
				near.add(at.immutable());
			}
		}

		near.sort(Comparator.comparingDouble(at -> at.distSqr(pos)));
		int joined = 0;
		for (BlockPos at : near) {
			if (joined + 1 >= config.choirSize) {
				break;
			}

			BlockState state = level.getBlockState(at);
			if (level.getBlockEntity(at) instanceof SingingFishBlockEntity other
				&& songs(state, other.memory).stream().anyMatch(song -> song.id().equals(entry.id()))
				&& follow(level, at, state, other, lead, HARMONY[joined % HARMONY.length], config)) {
				joined++;
			}
		}

		return joined;
	}

	/**
	 * Starts a quiet, charged fish singing along with another, in time with it, the voice only, so many semitones off (a
	 * battery's song paid). Whether it joined.
	 */
	private static boolean follow(ServerLevel level, BlockPos at, BlockState state, SingingFishBlockEntity other, Show lead, int transpose,
		FairTradeConfig.Fish config) {
		long now = level.getGameTime();
		Show show = other.show;
		Memory memory = other.memory;
		if (show.on(now) || now < show.restUntil || full() > 0 && charge(memory) <= 0) {
			return false;
		}

		if (full() > 0) {
			memory.charge = Math.max(0, charge(memory) - (fancy(state) ? 1 : config.plainCost));
		}

		memory.plays++;
		show.hoarse = hoarse(memory, config);
		memory.wear++;
		other.setChanged();
		if (fishDay(level)) {
			// Singing along on Fish Day is its song for the day.
			memory.lastFishDay = FishCraze.day(level.getOverworldClockTime());
		}

		show.start = now;
		show.twitch = -1;
		show.song = lead.song;
		show.songId = lead.songId;
		show.stepTicks = lead.stepTicks;
		show.voice = lead.voice;
		show.chorus = lead.chorus;
		show.parsed = null;
		show.steps = lead.steps;
		show.number = lead.number;
		show.pitch = lead.pitch;
		show.culprit = lead.culprit;
		show.ended = false;
		show.grumbled = true;
		show.follower = true;
		show.transpose = transpose;
		show.sour = lead.sour;
		show.pleased.clear();
		level.sendBlockUpdated(at, state, state, Block.UPDATE_ALL);
		level.updateNeighbourForOutputSignal(at, state.getBlock());
		level.playSound(null, at, flop(state), SoundSource.RECORDS, 0.5F, 1.1F);
		return true;
	}

	/** Fish loaded now, by where they are, and when each last said so (every second, as it ticks): for the radio and the anthem. */
	private static final java.util.Map<GlobalPos, Long> LOADED = new java.util.concurrent.ConcurrentHashMap<>();

	/** The nearest singing fish loaded within so many blocks of a spot, or null. */
	public static @Nullable BlockPos nearest(ServerLevel level, BlockPos center, double radius) {
		List<BlockPos> found = loaded(level, center, radius);
		return found.isEmpty() ? null : found.getFirst();
	}

	/** The fish loaded within so many blocks of a spot in this level, nearest first (gone ones are forgotten). */
	private static List<BlockPos> loaded(ServerLevel level, BlockPos center, double radius) {
		long now = level.getGameTime();
		List<BlockPos> found = new ArrayList<>();
		for (java.util.Map.Entry<GlobalPos, Long> entry : LOADED.entrySet()) {
			GlobalPos at = entry.getKey();
			if (!at.dimension().equals(level.dimension())) {
				continue;
			}

			if (now - entry.getValue() > 100 || !level.isLoaded(at.pos()) || !(level.getBlockEntity(at.pos()) instanceof SingingFishBlockEntity)) {
				LOADED.remove(at);
				continue;
			}

			if (at.pos().distSqr(center) <= radius * radius) {
				found.add(at.pos());
			}
		}

		found.sort(Comparator.comparingDouble(at -> at.distSqr(center)));
		return found;
	}

	/** The union's thanks: the player gets the anthem's sheet of music (if they have none yet), into the inventory or at their feet. */
	public static void anthemSheet(ServerPlayer player) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		ItemStack sheet = config.anthem.isEmpty() || !enabled() ? ItemStack.EMPTY : SongSheet.of(FishSongs.INSTANCE.get(config.anthem));
		if (sheet.isEmpty()) {
			return;
		}

		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack held = player.getInventory().getItem(i);
			if (held.getItem() instanceof SongSheet && SongSheet.song(held).equals(config.anthem)) {
				return;
			}
		}

		com.vvvlg.fairtrade.order.Orders.give(player, (ServerLevel) player.level(), sheet);

		player.sendSystemMessage(ServerText.tr("fairtrade.fish.sheet.anthem").withStyle(ChatFormatting.GOLD));
	}

	/** A radio station sings: every other quiet fish within the radio's reach sings along, in unison. How many did. */
	private static int broadcast(ServerLevel level, BlockPos pos, Show lead, FairTradeConfig.Fish config) {
		int joined = 0;
		for (BlockPos at : loaded(level, pos, config.radioRadius)) {
			BlockState state = level.getBlockState(at);
			if (!at.equals(pos) && level.getBlockEntity(at) instanceof SingingFishBlockEntity other && follow(level, at, state, other, lead, 0, config)) {
				joined++;
			}
		}

		return joined;
	}

	/**
	 * The union thanks a player at the bell: the fish nearest the bell sings the union's anthem (the fish around it join as
	 * a choir, and a radio station among them carries it on), whatever it knows. Whether one sang.
	 */
	public static boolean anthem(ServerLevel level, BlockPos bell, @Nullable ServerPlayer player) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		FishSongs.Entry anthem = config.anthem.isEmpty() ? null : FishSongs.INSTANCE.get(config.anthem);
		if (!enabled() || anthem == null) {
			return false;
		}

		for (BlockPos at : loaded(level, bell, config.anthemRadius)) {
			BlockState state = level.getBlockState(at);
			if (level.getBlockEntity(at) instanceof SingingFishBlockEntity fish && !fish.show.on(level.getGameTime())) {
				sing(level, at, state, fish, player, false, anthem);
				return fish.show.on(level.getGameTime());
			}
		}

		return false;
	}

	/** Reads the songs a fish learned, as saved (ids joined by ";"). */
	static void learned(Memory memory, String saved) {
		memory.learned.clear();
		for (String id : saved.split(";")) {
			if (!id.isBlank()) {
				memory.learned.add(id.trim());
			}
		}
	}

	private static boolean hoarse(Memory memory, FairTradeConfig.Fish config) {
		return config.hoarseAfter > 0 && memory.wear >= config.hoarseAfter;
	}

	/** A clock in hand: sets the fish to sing at sunrise, or no longer. Whether it took the clock. */
	public static boolean alarm(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, Player player) {
		fish.memory.alarm = !fish.memory.alarm;
		fish.setChanged();
		level.playSound(null, pos, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.5F, fish.memory.alarm ? 1.8F : 1.2F);
		tell(player, ServerText.tr(fish.memory.alarm ? "fairtrade.fish.alarm.on" : "fairtrade.fish.alarm.off"));
		return true;
	}

	/** A sheet of music: a deluxe fish learns its song (the sheet is used up); a plain one knows its one song only. */
	public static boolean learn(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, Player player, ItemStack sheet) {
		CustomSong written = SongSheet.custom(sheet);
		if (written != null && ConfigManager.get().fish.compose) {
			return learnWritten(level, pos, state, fish, player, sheet, written);
		}

		FishSongs.Entry entry = FishSongs.INSTANCE.get(SongSheet.song(sheet));
		if (entry == null) {
			tell(player, ServerText.tr("fairtrade.fish.sheet.blank"));
			return true;
		}

		Component title = ServerText.tr(entry.song().title()).withStyle(ChatFormatting.YELLOW);
		if (!fancy(state)) {
			tell(player, ServerText.tr("fairtrade.fish.sheet.plain"));
			return true;
		}

		String id = entry.id().toString();
		if (!entry.song().sheet() || fish.memory.learned.contains(id)) {
			tell(player, ServerText.tr("fairtrade.fish.sheet.known", title));
			return true;
		}

		fish.memory.learned.add(id);
		fish.memory.song = id;
		fish.setChanged();
		if (!player.getAbilities().instabuild) {
			sheet.shrink(1);
		}

		level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 1.0F);
		Vec3 at = Vec3.atCenterOf(pos);
		level.sendParticles(ParticleTypes.NOTE, at.x, at.y + 0.4, at.z, 5, 0.4, 0.2, 0.4, 1.0);
		tell(player, ServerText.tr("fairtrade.fish.sheet.learned", title));
		return true;
	}

	/** A sheet a player wrote a song on: a deluxe fish learns it too, up to the number of songs it keeps (see {@code composeSongs}). */
	private static boolean learnWritten(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, Player player, ItemStack sheet,
		CustomSong written) {
		Component title = Component.literal(written.title()).withStyle(ChatFormatting.YELLOW);
		if (!fancy(state)) {
			tell(player, ServerText.tr("fairtrade.fish.sheet.plain"));
			return true;
		}

		String line = written.encode();
		if (fish.memory.custom.contains(line)) {
			tell(player, ServerText.tr("fairtrade.fish.sheet.known", title));
			return true;
		}

		if (fish.memory.custom.size() >= ConfigManager.get().fish.composeSongs) {
			tell(player, ServerText.tr("fairtrade.fish.sheet.full", ConfigManager.get().fish.composeSongs));
			return true;
		}

		fish.memory.custom.add(line);
		fish.memory.song = customId(written).toString();
		fish.setChanged();
		if (!player.getAbilities().instabuild) {
			sheet.shrink(1);
		}

		level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0F, 1.0F);
		Vec3 at = Vec3.atCenterOf(pos);
		level.sendParticles(ParticleTypes.NOTE, at.x, at.y + 0.4, at.z, 5, 0.4, 0.2, 0.4, 1.0);
		tell(player, ServerText.tr("fairtrade.fish.sheet.learned", title));
		if (player instanceof ServerPlayer serverPlayer) {
			FairTradeAdvancements.award(serverPlayer, FairTradeAdvancements.FISH_COMPOSER);
		}

		return true;
	}

	/** The id a song a player wrote has among the fish's songs: the same tune, the same id. */
	static Identifier customId(CustomSong song) {
		return FairTrade.id("custom/" + song.id());
	}

	/** A song a player wrote, as a fish sings it: its own voice, no band, no chorus. */
	static FishSongs.Entry customEntry(CustomSong song) {
		return new FishSongs.Entry(customId(song), new FishSong(song.title(), song.step(), "", song.voice(), List.of(), List.of(), 1, "", false, false));
	}

	/** A lightning rod in hand: makes the fish a radio station (the fish around sing with it), or no longer. */
	public static boolean radio(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, Player player) {
		if (ConfigManager.get().fish.radioRadius <= 0) {
			return false;
		}

		fish.memory.radio = !fish.memory.radio;
		fish.setChanged();
		level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, 0.8F, fish.memory.radio ? 1.4F : 0.8F);
		tell(player, ServerText.tr(fish.memory.radio ? "fairtrade.fish.radio.on" : "fairtrade.fish.radio.off", ConfigManager.get().fish.radioRadius));
		return true;
	}

	/** A honey bottle: soothes a hoarse throat. Whether it took the honey. */
	public static boolean honey(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, Player player, ItemStack bottle) {
		if (fish.memory.wear <= 0 || ConfigManager.get().fish.hoarseAfter <= 0) {
			return false;
		}

		boolean was = hoarse(fish.memory, ConfigManager.get().fish);
		fish.memory.wear = 0;
		fish.setChanged();
		if (!player.getAbilities().instabuild) {
			bottle.shrink(1);
			ItemStack glass = new ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE);
			if (!player.getInventory().add(glass)) {
				Block.popResource(level, pos, glass);
			}
		}

		level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8F, 1.0F);
		Vec3 at = Vec3.atCenterOf(pos);
		level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y, at.z, 6, 0.3, 0.3, 0.3, 0.0);
		tell(player, ServerText.tr(was ? "fairtrade.fish.honey.cured" : "fairtrade.fish.honey.fresh"));
		return true;
	}

	/** Once a second: a fish set with a clock sings at sunrise, once a day. */
	private static void wakeUp(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		Memory memory = fish.memory;
		if (!memory.alarm) {
			return;
		}

		long clock = level.getOverworldClockTime();
		long day = Math.floorDiv(clock, DAY);
		long time = Math.floorMod(clock, DAY);
		int at = ConfigManager.get().fish.alarmTime;
		if (memory.lastAlarm == day || time < at || time >= at + 600) {
			return;
		}

		memory.lastAlarm = day;
		fish.setChanged();
		sing(level, pos, state, fish, null, true, null);
	}

	/** The morning song: the villagers near whose favourite it is start the day rested; one of the rest grumbles. */
	private static void morning(ServerLevel level, BlockPos pos, SingingFishBlockEntity fish, FairTradeConfig.Fish config) {
		Identifier song = fish.show.songId;
		Villager grumbler = null;
		for (Villager villager : level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(config.listenRadius), v -> v.isAlive() && !v.isBaby())) {
			if (config.favorites && song != null && song.equals(favorite(villager))) {
				FatigueState fatigue = Laws.fatigue(villager);
				Laws.setFatigue(villager, new FatigueState(Math.max(0.0, fatigue.value() - config.alarmRest), fatigue.collapsed(), fatigue.sickHoursLeft()));
				level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 2, 0.3, 0.2, 0.3, 0.0);
			} else if (grumbler == null) {
				grumbler = villager;
			}
		}

		if (grumbler != null) {
			Speech.say(Speech.line(grumbler, Speech.pick(SpeechLines.FISH_ALARM, grumbler.getRandom())));
		}
	}

	// ---- Favourite songs -------------------------------------------------------------------------------------------------

	/** A villager's request: its favourite song, from the player it asked, till when. Not saved: a request is for the day. */
	private record Request(Identifier song, @Nullable UUID player, long until) {
	}

	private static final java.util.Map<UUID, Request> REQUESTS = new java.util.concurrent.ConcurrentHashMap<>();

	public static void clear() {
		LOADED.clear();
		REQUESTS.clear();
		WATCHING.clear();
	}

	/** A villager's favourite song: one of the fish's own songs (not a holiday's, not a file's), the same for it always. */
	public static @Nullable Identifier favorite(Villager villager) {
		List<FishSongs.Entry> songs = new ArrayList<>();
		for (FishSongs.Entry entry : FishSongs.INSTANCE.all()) {
			if (entry.song().holiday().isEmpty() && entry.song().local()) {
				songs.add(entry);
			}
		}

		if (songs.isEmpty()) {
			return null;
		}

		songs.sort(Comparator.comparing(entry -> entry.id().toString()));
		return songs.get(Math.floorMod(villager.getUUID().hashCode(), songs.size())).id();
	}

	/**
	 * A villager dancing to the fish, once a song: glad of its favourite (it warms to whoever started it, as for a tip), or
	 * glad its request came true (as for a special order), or now and then it asks for its favourite.
	 */
	private static void favorites(ServerLevel level, Villager villager, Show show, FairTradeConfig.Fish config) {
		if (!config.favorites || show.songId == null || !show.pleased.add(villager.getUUID())) {
			return;
		}

		Identifier favorite = favorite(villager);
		if (favorite == null) {
			return;
		}

		ServerPlayer player = show.culprit != null ? level.getServer().getPlayerList().getPlayer(show.culprit) : null;
		Request request = REQUESTS.get(villager.getUUID());
		if (request != null && level.getGameTime() > request.until()) {
			REQUESTS.remove(villager.getUUID());
			request = null;
		}

		if (request != null && request.song().equals(show.songId)) {
			REQUESTS.remove(villager.getUUID());
			Speech.say(Speech.line(villager, Speech.pick(SpeechLines.FISH_REQUEST_DONE, villager.getRandom())).tone(ChatFormatting.GREEN));
			level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 4, 0.3, 0.2, 0.3, 0.0);
			if (player != null) {
				Affinity.onOrder(villager, level, player);
			}
		} else if (favorite.equals(show.songId)) {
			Speech.say(Speech.line(villager, Speech.pick(SpeechLines.FISH_FAVORITE, villager.getRandom())).tone(ChatFormatting.GREEN));
			level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 2, 0.3, 0.2, 0.3, 0.0);
			if (player != null) {
				Affinity.onTip(villager, level, player);
			}
		} else if (request == null && villager.getRandom().nextDouble() < config.requestChance) {
			FishSongs.Entry entry = FishSongs.INSTANCE.get(favorite.toString());
			if (entry != null) {
				REQUESTS.put(villager.getUUID(), new Request(favorite, show.culprit, level.getGameTime() + DAY));
				Speech.say(Speech.line(villager, Speech.pick(SpeechLines.FISH_REQUEST, villager.getRandom(),
					ServerText.tr(entry.song().title()).withStyle(ChatFormatting.YELLOW))));
			}
		}
	}

	/** A sneaking press: the next song, for the next press. */
	public static void cycle(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish, ServerPlayer player) {
		List<FishSongs.Entry> songs = songs(state, fish.memory);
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
		MutableComponent nextTitle = ServerText.tr(songs.get(next).song().title()).withStyle(ChatFormatting.YELLOW);
		if (isHit(level, songs.get(next))) {
			nextTitle.append(" ").append(ServerText.tr("fairtrade.fish.hit.mark").withStyle(ChatFormatting.GOLD));
		}

		tell(player, ServerText.tr("fairtrade.fish.next", nextTitle, next + 1, songs.size()));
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
			LOADED.put(GlobalPos.of(level.dimension(), pos.immutable()), level.getGameTime());
			FishProtest.second(level, pos, fish, Math.floorDiv(level.getGameTime(), DAY));
			wakeUp(level, pos, state, fish);
			festival(level, pos, state, fish);
			Stalefish.dry(level, pos, state, fish);
		}

		if (show.ended || show.song == null) {
			return;
		}

		long now = level.getGameTime();
		long sung = now - show.start - FishScore.LEAD;
		if (!show.on(now)) {
			// The fish lies flat again: the comparator goes quiet, and the fish rests a little.
			show.ended = true;
			bandRest(level, show);
			show.restUntil = now + ConfigManager.get().fish.pauseSeconds * 20L;
			if (!show.follower) {
				finish(level, pos, state, fish);
			}

			standUp(level, pos, show);
			level.updateNeighbourForOutputSignal(pos, state.getBlock());
			return;
		}

		if (sung >= 0 && sung % show.stepTicks == 0 && sung / show.stepTicks < show.steps) {
			play(level, pos, state, fish, (int) (sung / show.stepTicks));
		}

		// Who sings along leaves the listeners and the cats to the fish that started.
		if (!show.follower && sung >= 0 && sung % 20 == 0 && sung / show.stepTicks < show.steps) {
			listen(level, pos, state, fish);
		}

		if (!show.follower && sung >= 0 && sung / show.stepTicks < show.steps) {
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
			voice = harmony(voice + show.transpose);
			if (show.sour && level.getRandom().nextDouble() < ConfigManager.get().fish.thunderSour) {
				voice = Math.clamp(voice + (level.getRandom().nextBoolean() ? 1 : -1), 0, 24);
			}

			if (show.hoarse && level.getRandom().nextInt(6) == 0) {
				// A hoarse fish loses a note now and then to a cough.
				level.playSound(null, mouth.x, mouth.y, mouth.z, SoundEvents.PANDA_SNEEZE, SoundSource.RECORDS, loud * 0.5F, 1.6F);
				level.sendParticles(ParticleTypes.SMOKE, mouth.x, mouth.y, mouth.z, 2, 0.05, 0.05, 0.05, 0.01);
			} else {
				NoteBlockInstrument instrument = kind(state).voice();
				float rasp = show.hoarse ? 0.97F + level.getRandom().nextFloat() * 0.03F : 1.0F;
				level.playSound(null, mouth.x, mouth.y, mouth.z, instrument.getSoundEvent().value(), SoundSource.RECORDS, loud, FishScore.pitch(voice) * show.pitch * rasp);
				// A note particle out of the mouth, its colour by the note as a note block's.
				level.sendParticles(ParticleTypes.NOTE, mouth.x, mouth.y + 0.25, mouth.z, 0, voice / 24.0, 0.0, 0.0, 1.0);
			}
		}

		if (!show.follower) {
			band(level, show, step, loud);
		}

		if (show.follower) {
			return;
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

	/** A note moved by octaves into the two octaves a note block plays. */
	static int harmony(int note) {
		int moved = note;
		while (moved > 24) {
			moved -= 12;
		}

		while (moved < 0) {
			moved += 12;
		}

		return moved;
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
		if (config.listenRadius <= 0) {
			return;
		}

		// Fans come from farther off, and dance even to a fish the rest are sick of; haters never dance, they grumble.
		int rank = config.fame ? FishFame.rank(fish.memory.fame, config.fameStep) : 0;
		// A famous fish, and the hit of the week, draw their audience from farther.
		double near = config.listenRadius * FishFame.reach(rank, config.fameReach) * (fish.show.hit ? config.hitReach : 1.0);
		double reach = near * Math.max(1.0, config.fanReach);
		List<Villager> villagers = level.getEntitiesOfClass(Villager.class, new AABB(pos).inflate(reach), v -> v.isAlive() && !v.isBaby()
			&& !v.isSleeping() && !v.getBrain().isActive(Activity.REST) && v.getTradingPlayer() == null && Union.rallying(v) == null && !Contracts.isHired(v)
			&& (v.distanceToSqr(center) <= near * near || attitude(v) == Attitude.FAN));
		villagers.sort(Comparator.comparingDouble(v -> v.distanceToSqr(center)));
		Villager hater = null;
		Villager grumbler = null;
		int count = 0;
		int dancing = 0;
		for (Villager villager : villagers) {
			Attitude attitude = attitude(villager);
			if (attitude == Attitude.HATER) {
				hater = hater == null ? villager : hater;
				continue;
			}

			if (annoyed && attitude != Attitude.FAN) {
				grumbler = grumbler == null ? villager : grumbler;
				continue;
			}

			if (count++ >= config.listeners + rank * 2) {
				continue;
			}

			villager.getBrain().setMemory(MemoryModuleType.LOOK_TARGET, new BlockPosTracker(pos));
			if (villager.distanceToSqr(center) > DANCE * DANCE) {
				villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(spot, 0.5F, 2));
				continue;
			}

			favorites(level, villager, fish.show, config);
			dancing++;
			// Dancing: a hop now and then, a note over its head; a fan's hearts.
			villager.getLookControl().setLookAt(center.x, center.y, center.z);
			if (villager.getRandom().nextInt(attitude == Attitude.FAN ? 2 : 3) == 0 && villager.onGround()) {
				villager.getJumpControl().jump();
			}

			level.sendParticles(ParticleTypes.NOTE, villager.getX(), villager.getEyeY() + 0.6, villager.getZ(), 0, villager.getRandom().nextDouble(),
				0.0, 0.0, 1.0);
			if (attitude == Attitude.FAN && villager.getRandom().nextInt(4) == 0) {
				level.sendParticles(ParticleTypes.HEART, villager.getX(), villager.getEyeY() + 0.5, villager.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
			}

			if (villager.getRandom().nextInt(8) == 0) {
				villager.playSound(SoundEvents.VILLAGER_CELEBRATE, 0.6F, 1.0F);
			}
		}

		fish.show.dancers = Math.max(fish.show.dancers, dancing);
		if (grumbler != null && !fish.show.grumbled) {
			fish.show.grumbled = true;
			grumbler.getLookControl().setLookAt(center.x, center.y, center.z);
			Speech.say(Speech.line(grumbler, Speech.pick(SpeechLines.FISH_ANNOYED, grumbler.getRandom())));
		}

		if (hater != null && !fish.show.hated) {
			fish.show.hated = true;
			hater.getLookControl().setLookAt(center.x, center.y, center.z);
			hater.playSound(SoundEvents.VILLAGER_NO, 1.0F, 1.0F);
			level.sendParticles(ParticleTypes.ANGRY_VILLAGER, hater.getX(), hater.getEyeY() + 0.4, hater.getZ(), 1, 0.2, 0.1, 0.2, 0.0);
			Speech.say(Speech.line(hater, Speech.pick(SpeechLines.FISH_HATER, hater.getRandom())));
		}
	}

	/** How a villager takes to singing fish: the same always, by who it is. */
	public enum Attitude {
		FAN, NEUTRAL, HATER
	}

	/** A villager's taste for singing fish: a share of villagers are fans, a share haters (by its UUID, not saved). */
	public static Attitude attitude(Villager villager) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		double roll = Math.floorMod(villager.getUUID().getLeastSignificantBits() >>> 7, 1000L) / 1000.0;
		if (roll < config.fans) {
			return Attitude.FAN;
		}

		return roll >= 1.0 - config.haters ? Attitude.HATER : Attitude.NEUTRAL;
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
		BlockPos bell = grumbler.isBaby() ? null : Laws.bellOf(grumbler, level);
		VillageLaws laws = bell == null ? null : Laws.villageLaws(level, bell);
		boolean quiet = laws != null && laws.quiet();
		if (config.nightPoints > 0 && show.culprit != null && bell != null) {
			// The quiet nights law: the village takes it harder.
			int points = quiet ? (int) Math.round(config.nightPoints * config.quietTimes) : config.nightPoints;
			Union.fishNoise(level, bell, grumbler, show.culprit, config.nightDays, points);
		}

		if (quiet && show.culprit != null) {
			fine(level, show.culprit, config);
		}

		if (!grumbler.isBaby()) {
			FishProtest.woken(level, fish, show.culprit, grumbler, Math.floorDiv(level.getGameTime(), DAY));
		}
	}

	/**
	 * The quiet nights law broken: whoever started the fish pays the village a fine in emeralds, out of their inventory, as far
	 * as they have them (not online: nothing).
	 */
	private static void fine(ServerLevel level, UUID culprit, FairTradeConfig.Fish config) {
		ServerPlayer player = level.getServer().getPlayerList().getPlayer(culprit);
		if (player == null || config.quietFine <= 0) {
			return;
		}

		int paid = net.minecraft.world.ContainerHelper.clearOrCountMatchingItems(player.getInventory(), stack -> stack.is(Items.EMERALD), config.quietFine, false);
		if (paid > 0) {
			player.getInventory().setChanged();
		}

		player.sendSystemMessage(ServerText.tr(paid > 0 ? "fairtrade.fish.quiet.fined" : "fairtrade.fish.quiet.broken", paid).withStyle(ChatFormatting.RED));
	}

	// ---- The wall band ---------------------------------------------------------------------------------------------------

	/** Finds the wall band members within reach of a fish that starts a song. */
	private static void gatherBand(ServerLevel level, BlockPos pos, Show show, FairTradeConfig.Fish config) {
		show.band.clear();
		Block member = FairTradeContent.bandMember();
		if (member == null || config.bandRadius <= 0) {
			return;
		}

		int r = config.bandRadius;
		for (BlockPos at : BlockPos.betweenClosed(pos.offset(-r, -r, -r), pos.offset(r, r, r))) {
			if (level.getBlockState(at).is(member)) {
				show.band.add(at.immutable());
			}
		}
	}

	/**
	 * The band plays a step of the song: the crab drums (a bass drum on the bar, a snare on the off beat), the frog plays the
	 * bass a step in two under the tune, the turtle crashes its cymbals on the bar; each moves between its two beat poses.
	 */
	private static void band(ServerLevel level, Show show, int step, float loud) {
		if (show.band.isEmpty()) {
			return;
		}

		int voice = FishScore.noteAt(show.voiceSteps(), step);
		for (BlockPos at : show.band) {
			BlockState state = level.getBlockState(at);
			if (!(state.getBlock() instanceof BandMemberBlock)) {
				continue;
			}

			Vec3 spot = Vec3.atCenterOf(at);
			int pose = 1;
			switch (state.getValue(BandMemberBlock.KIND)) {
				case CRAB -> {
					pose = 1 + (step / 2) % 2;
					if (step % 4 == 0) {
						strike(level, spot, NoteBlockInstrument.BASEDRUM, loud * 0.9F, 0.9F);
					} else if (step % 4 == 2) {
						strike(level, spot, NoteBlockInstrument.SNARE, loud * 0.8F, 1.0F);
					}
				}
				case FROG -> {
					pose = 1 + (step / 4) % 2;
					if (step % 2 == 0 && voice >= 0) {
						strike(level, spot, NoteBlockInstrument.BASS, loud, FishScore.pitch(voice % 12));
					}
				}
				case TURTLE -> {
					pose = step % 8 < 4 ? 1 : 2;
					if (step % 8 == 0) {
						strike(level, spot, NoteBlockInstrument.CHIME, loud * 0.7F, 1.0F);
						strike(level, spot, NoteBlockInstrument.HAT, loud * 0.8F, 1.3F);
					} else if (step % 8 == 4) {
						strike(level, spot, NoteBlockInstrument.HAT, loud * 0.6F, 1.5F);
					}
				}
			}

			if (state.getValue(BandMemberBlock.POSE) != pose) {
				level.setBlockAndUpdate(at, state.setValue(BandMemberBlock.POSE, pose));
			}
		}
	}

	private static void strike(ServerLevel level, Vec3 at, NoteBlockInstrument instrument, float volume, float pitch) {
		level.playSound(null, at.x, at.y, at.z, instrument.getSoundEvent().value(), SoundSource.RECORDS, volume, pitch);
		level.sendParticles(ParticleTypes.NOTE, at.x, at.y + 0.7, at.z, 0, level.getRandom().nextDouble(), 0.0, 0.0, 1.0);
	}

	/** The song is over: the band members are at rest again. */
	private static void bandRest(ServerLevel level, Show show) {
		for (BlockPos at : show.band) {
			BlockState state = level.getBlockState(at);
			if (state.getBlock() instanceof BandMemberBlock && state.getValue(BandMemberBlock.POSE) != 0) {
				level.setBlockAndUpdate(at, state.setValue(BandMemberBlock.POSE, 0));
			}
		}

		show.band.clear();
	}

	// ---- Fame, the hit of the week and Fish Day ---------------------------------------------------------------------------

	/** The villages a fish keeps in mind, at most: the oldest is forgotten. */
	private static final int MAX_TOWNS = 12;

	/** Splits a saved list (parts joined by a separator) into the list. */
	static void list(List<String> into, String saved, String separator) {
		into.clear();
		for (String part : saved.split(java.util.regex.Pattern.quote(separator))) {
			if (!part.isBlank()) {
				into.add(part);
			}
		}
	}

	/** The songs the hit of the week is picked from: the mod's own, for always, not the union's anthem. */
	private static List<FishSongs.Entry> pool() {
		String anthem = ConfigManager.get().fish.anthem;
		return FishSongs.INSTANCE.all().stream().filter(entry -> entry.song().holiday().isEmpty() && entry.song().local() && !entry.id().toString().equals(anthem))
			.toList();
	}

	/** The song that is the village craze today; null with the craze off. */
	public static FishSongs.@Nullable Entry hit(ServerLevel level) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		if (!config.craze) {
			return null;
		}

		List<FishSongs.Entry> pool = pool();
		int index = FishCraze.hit(level.getOverworldClockTime(), config.crazeDays, pool.size(), level.getSeed());
		return index < 0 ? null : pool.get(index);
	}

	private static boolean isHit(ServerLevel level, FishSongs.Entry entry) {
		FishSongs.Entry hit = hit(level);
		return hit != null && hit.id().equals(entry.id());
	}

	/** Whether the Fish Day festival is on. */
	public static boolean fishDay(ServerLevel level) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		return config.fishDay && FishCraze.fishDay(level.getOverworldClockTime(), config.fishDayEvery, config.fishDayHour, config.fishDayLength);
	}

	/** The end of a song the fish started: fame for it, a new stop on its tour, and a new rank. */
	private static void finish(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		Show show = fish.show;
		Memory memory = fish.memory;
		if (!config.fame || show.song == null) {
			return;
		}

		int before = FishFame.rank(memory.fame, config.fameStep);
		int gain = FishFame.gain(config.fameBase, config.famePerDancer, show.dancers, show.hit, config.hitTimes, fishDay(level), config.fishDayTimes);
		boolean stop = false;
		BlockPos bell = config.tourBonus > 0 ? Markets.nearestBell(level, pos, config.tourRadius) : null;
		if (bell != null) {
			String key = Long.toString(bell.asLong());
			if (!memory.towns.contains(key)) {
				memory.towns.add(key);
				while (memory.towns.size() > MAX_TOWNS) {
					memory.towns.removeFirst();
				}

				gain += config.tourBonus;
				stop = true;
			}
		}

		memory.fame = (int) Math.min(1_000_000_000L, (long) memory.fame + gain);
		fish.setChanged();
		int after = FishFame.rank(memory.fame, config.fameStep);
		ServerPlayer credited = show.culprit != null ? level.getServer().getPlayerList().getPlayer(show.culprit) : null;
		if (credited == null) {
			credited = nearest(level, pos);
		}

		Vec3 at = Vec3.atCenterOf(pos);
		MutableComponent singer = memory.name.isEmpty() ? ServerText.tr("block.fairtrade.singing_fish") : Component.literal(memory.name);
		if (stop) {
			tellNear(level, pos, ServerText.tr("fairtrade.fish.tour.stop", singer.copy().withStyle(ChatFormatting.AQUA), memory.towns.size()).withStyle(ChatFormatting.GREEN));
			level.sendParticles(ParticleTypes.HAPPY_VILLAGER, at.x, at.y + 0.5, at.z, 12, 0.5, 0.4, 0.5, 0.0);
			if (credited != null && memory.towns.size() >= 3) {
				FairTradeAdvancements.award(credited, FairTradeAdvancements.FISH_TOUR);
			}
		}

		if (after > before) {
			tellNear(level, pos, ServerText.tr("fairtrade.fish.rank.up", singer.copy().withStyle(ChatFormatting.AQUA),
				ServerText.tr("fairtrade.fish.rank." + after).withStyle(ChatFormatting.GOLD)).withStyle(ChatFormatting.YELLOW));
			level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.8F, 1.2F);
			level.sendParticles(ParticleTypes.END_ROD, at.x, at.y + 0.5, at.z, 20, 0.5, 0.5, 0.5, 0.05);
			if (credited != null && after >= FishFame.MAX_RANK) {
				FairTradeAdvancements.award(credited, FairTradeAdvancements.FISH_STAR);
			}
		}
	}

	/** Once a second: on Fish Day every fish that did not sing yet today strikes up, the hit of the week if it can. */
	private static void festival(ServerLevel level, BlockPos pos, BlockState state, SingingFishBlockEntity fish) {
		if (!enabled() || !fishDay(level)) {
			return;
		}

		Memory memory = fish.memory;
		long day = FishCraze.day(level.getOverworldClockTime());
		long now = level.getGameTime();
		if (memory.lastFishDay == day || fish.show.on(now) || now < fish.show.restUntil) {
			return;
		}

		memory.lastFishDay = day;
		fish.setChanged();
		tellNear(level, pos, ServerText.tr("fairtrade.fish.day.start").withStyle(ChatFormatting.LIGHT_PURPLE));
		FishSongs.Entry hit = hit(level);
		sing(level, pos, state, fish, null, false, hit);
	}

	/** Tells the players near a spot what happened there. */
	private static void tellNear(ServerLevel level, BlockPos pos, Component message) {
		for (ServerPlayer near : level.getPlayers(p -> p.distanceToSqr(Vec3.atCenterOf(pos)) < TELL * TELL)) {
			near.sendOverlayMessage(message);
		}
	}

	// ---- Helpers ---------------------------------------------------------------------------------------------------------

	/**
	 * The songs this fish sings in turn: a deluxe one every song of the day, its homeland's first (after a holiday's); a plain
	 * one only its homeland's (or the one the settings name). A song only sheets teach a deluxe fish knows once it learned it.
	 */
	public static List<FishSongs.Entry> songs(BlockState state) {
		return songs(state, null);
	}

	/** The songs this fish sings in turn, with the songs it learned from sheets ({@code memory} null: none). */
	public static List<FishSongs.Entry> songs(BlockState state, @Nullable Memory memory) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		List<FishSongs.Entry> all = new ArrayList<>(FishSongs.INSTANCE.now(config.holidaySongs));
		if (config.sheets) {
			all.removeIf(entry -> entry.song().sheet() && (memory == null || !memory.learned.contains(entry.id().toString())));
		}

		if (memory != null && config.compose && fancy(state)) {
			for (String line : memory.custom) {
				CustomSong written = CustomSong.parse(line, config.composeSteps);
				if (written != null) {
					all.add(customEntry(written));
				}
			}
		}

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
