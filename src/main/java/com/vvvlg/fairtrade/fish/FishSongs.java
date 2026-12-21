package com.vvvlg.fairtrade.fish;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.core.NbsReader;
import com.vvvlg.fairtrade.holiday.HolidayManager;
import com.vvvlg.fairtrade.holiday.Holidays;
import com.vvvlg.fairtrade.platform.Platform;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jspecify.annotations.Nullable;

/**
 * Loads the singing fish's songs from data/&lt;namespace&gt;/fairtrade/fish_songs/&lt;name&gt;.json on every datapack
 * (re)load. A datapack teaches the fish a new song with a new file, or changes one of the mod's with a file of the same
 * name (an empty voice, "", takes it away).
 */
public final class FishSongs extends SimplePreparableReloadListener<Map<Identifier, FishSong>> {
	public static final FishSongs INSTANCE = new FishSongs();
	private static final FileToIdConverter LISTER = FileToIdConverter.json(FairTrade.MOD_ID + "/fish_songs");

	/** By id, sorted. */
	private volatile List<Entry> songs = List.of();

	private FishSongs() {
	}

	/** A song with the id of its file. */
	public record Entry(Identifier id, FishSong song) {
	}

	@Override
	protected Map<Identifier, FishSong> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<Identifier, FishSong> loaded = new HashMap<>();
		for (Map.Entry<Identifier, Resource> entry : LISTER.listMatchingResources(manager).entrySet()) {
			Identifier id = LISTER.fileToId(entry.getKey());
			try (Reader reader = entry.getValue().openAsReader()) {
				JsonElement json = JsonParser.parseReader(reader);
				FishSong.CODEC.parse(JsonOps.INSTANCE, json)
					.resultOrPartial(error -> FairTrade.LOGGER.error("Invalid fish song {} ({}): {}", id, entry.getKey(), error))
					.filter(song -> song.steps() > 0)
					.ifPresent(song -> loaded.put(id, song));
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read fish song {} ({})", id, entry.getKey(), e);
			}
		}

		files(loaded);
		return loaded;
	}

	/**
	 * Adds the Note Block Studio songs (.nbs) from the game's (or the server's) config/fairtrade/fish_songs folder: the
	 * server plays them, so everyone near hears them. Only deluxe fish sing them, as any other song.
	 */
	private static void files(Map<Identifier, FishSong> loaded) {
		FairTradeConfig.Fish config = ConfigManager.get().fish;
		if (!config.songFiles) {
			return;
		}

		Path folder = Platform.INSTANCE.configDir().resolve(FairTrade.MOD_ID).resolve("fish_songs");
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			FairTrade.LOGGER.warn("Could not make the fish songs folder {}", folder, e);
			return;
		}

		List<Path> songs;
		try (Stream<Path> listed = Files.list(folder)) {
			songs = listed.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".nbs")).sorted().toList();
		} catch (IOException e) {
			FairTrade.LOGGER.warn("Could not list the fish songs folder {}", folder, e);
			return;
		}

		for (Path path : songs) {
			String file = path.getFileName().toString();
			try {
				if (Files.size(path) > config.fileMaxKb * 1024L) {
					FairTrade.LOGGER.warn("Fish song {} is bigger than {} KB, left out", file, config.fileMaxKb);
					continue;
				}

				NbsReader.Score score = NbsReader.read(Files.readAllBytes(path), config.fileMaxSeconds * 20);
				String name = file.substring(0, file.length() - 4);
				String title = score.title().isEmpty() ? name : score.title();
				List<FishSong.Part> parts = score.parts().stream().map(part -> new FishSong.Part(part.instrument(), part.notes(), 0.6F)).toList();
				loaded.put(Identifier.fromNamespaceAndPath(FairTrade.MOD_ID, "nbs/" + id(name)),
					new FishSong(title, score.stepTicks(), "", score.voice(), parts, List.of(), 1, "", false, false));
			} catch (IOException e) {
				FairTrade.LOGGER.warn("Could not read fish song {}: {}", file, e.getMessage());
			}
		}
	}

	/** A file name as an id's path: lower case, other signs as _. */
	static String id(String name) {
		String id = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
		return id.isEmpty() ? "song" : id;
	}

	@Override
	protected void apply(Map<Identifier, FishSong> loaded, ResourceManager manager, ProfilerFiller profiler) {
		List<Entry> sorted = new ArrayList<>();
		loaded.forEach((id, song) -> sorted.add(new Entry(id, song)));
		sorted.sort(Comparator.comparing(entry -> entry.id().toString()));
		this.songs = List.copyOf(sorted);
		FairTrade.LOGGER.info("Loaded {} fish songs", sorted.size());
	}

	public List<Entry> all() {
		return this.songs;
	}

	/**
	 * The songs a fish sings in turn now: on a holiday that one's songs first (when holiday songs are on), then every
	 * song for always. A holiday's song is not sung on other days.
	 */
	public List<Entry> now(boolean holidaySongs) {
		HolidayManager.Entry holiday = Holidays.enabled() ? Holidays.activeEntry() : null;
		String today = holiday != null && holidaySongs ? holiday.id().toString() : null;
		List<Entry> festive = new ArrayList<>();
		List<Entry> always = new ArrayList<>();
		for (Entry entry : this.songs) {
			String when = entry.song().holiday();
			if (when.isEmpty()) {
				always.add(entry);
			} else if (when.equals(today)) {
				festive.add(entry);
			}
		}

		festive.addAll(always);
		return festive;
	}

	/** A song by its id, or null. */
	public @Nullable Entry get(String id) {
		for (Entry entry : this.songs) {
			if (entry.id().toString().equals(id)) {
				return entry;
			}
		}

		return null;
	}
}
