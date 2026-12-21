package com.vvvlg.fairtrade.fish;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.holiday.HolidayManager;
import com.vvvlg.fairtrade.holiday.Holidays;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

		return loaded;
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
