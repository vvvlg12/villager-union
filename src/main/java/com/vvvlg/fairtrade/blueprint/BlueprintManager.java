package com.vvvlg.fairtrade.blueprint;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.config.ConfigManager;
import com.vvvlg.fairtrade.config.FairTradeConfig;
import com.vvvlg.fairtrade.market.MarketBoard;
import com.vvvlg.fairtrade.network.BlueprintPlanPayload;
import com.vvvlg.fairtrade.network.BlueprintRequestPayload;
import com.vvvlg.fairtrade.platform.Platform;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import org.jspecify.annotations.Nullable;

/**
 * Every blueprint the server knows: from the mod and data packs (data/&lt;namespace&gt;/fairtrade/blueprints/, reloaded
 * with the data packs) and the server's own folder config/fairtrade/blueprints (reloaded by /fairtrade reload and after
 * /fairtrade blueprint save). Each is a structure block's .nbt or a Litematica .litematic, with an optional .json of
 * the same name beside it ({@link BlueprintMeta}).
 */
public final class BlueprintManager extends SimplePreparableReloadListener<List<Blueprint>> {
	public static final BlueprintManager INSTANCE = new BlueprintManager();
	private static final String FOLDER = FairTrade.MOD_ID + "/blueprints";
	private static final FileToIdConverter STRUCTURES = new FileToIdConverter(FOLDER, ".nbt");
	private static final FileToIdConverter SCHEMATICS = new FileToIdConverter(FOLDER, ".litematic");
	private static final FileToIdConverter METAS = FileToIdConverter.json(FOLDER);
	/** A player asks for a blueprint's blocks at most this often, in ticks: each answer can be large. */
	private static final int REQUEST_TICKS = 5;

	private volatile List<Blueprint> builtin = List.of();
	private volatile List<Blueprint> own = List.of();
	private volatile @Nullable List<BlueprintSummary> summaries;
	private final Map<ServerPlayer, Long> lastRequest = new WeakHashMap<>();

	private BlueprintManager() {
	}

	// ---- Loading -------------------------------------------------------------------------------------------------

	@Override
	protected List<Blueprint> prepare(ResourceManager manager, ProfilerFiller profiler) {
		int maxSize = ConfigManager.get().blueprints.maxSize;
		Map<Identifier, BlueprintMeta> metas = new HashMap<>();
		for (Map.Entry<Identifier, Resource> entry : METAS.listMatchingResources(manager).entrySet()) {
			try (Reader reader = entry.getValue().openAsReader()) {
				metas.put(METAS.fileToId(entry.getKey()), meta(JsonParser.parseReader(reader), entry.getKey().toString()));
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read blueprint notes {}", entry.getKey(), e);
			}
		}

		List<Blueprint> loaded = new ArrayList<>();
		for (FileToIdConverter files : List.of(STRUCTURES, SCHEMATICS)) {
			for (Map.Entry<Identifier, Resource> entry : files.listMatchingResources(manager).entrySet()) {
				Identifier id = files.fileToId(entry.getKey());
				try (InputStream in = entry.getValue().open()) {
					BlueprintReader.Read read = BlueprintReader.read(in, files == SCHEMATICS, maxSize);
					String fileName = id.getPath().substring(id.getPath().lastIndexOf('/') + 1);
					loaded.add(blueprint(id, fileName, read, metas.getOrDefault(id, BlueprintMeta.NONE), false));
				} catch (Exception e) {
					FairTrade.LOGGER.error("Failed to read blueprint {}: {}", entry.getKey(), e.toString());
				}
			}
		}

		return loaded;
	}

	@Override
	protected void apply(List<Blueprint> loaded, ResourceManager manager, ProfilerFiller profiler) {
		this.builtin = sorted(loaded);
		this.own = sorted(readOwn());
		this.summaries = null;
		FairTrade.LOGGER.info("Loaded {} blueprints, {} of them from {}", this.builtin.size() + this.own.size(), this.own.size(), ownFolder());
	}

	/** Reads the server's own folder again; the mod's and data packs' blueprints stay. */
	public void reloadOwn() {
		this.own = sorted(readOwn());
		this.summaries = null;
	}

	public static Path ownFolder() {
		return Platform.INSTANCE.configDir().resolve(FairTrade.MOD_ID).resolve("blueprints");
	}

	private static List<Blueprint> readOwn() {
		Path folder = ownFolder();
		List<Blueprint> loaded = new ArrayList<>();
		try {
			Files.createDirectories(folder);
		} catch (IOException e) {
			FairTrade.LOGGER.error("Can't create {}", folder, e);
			return loaded;
		}

		int maxSize = ConfigManager.get().blueprints.maxSize;
		Set<Identifier> taken = new HashSet<>();
		try (Stream<Path> files = Files.list(folder)) {
			for (Path file : files.sorted().toList()) {
				String fileName = file.getFileName().toString();
				String lower = fileName.toLowerCase(Locale.ROOT);
				boolean litematic = lower.endsWith(".litematic");
				if (!litematic && !lower.endsWith(".nbt") || !Files.isRegularFile(file)) {
					continue;
				}

				String base = fileName.substring(0, fileName.lastIndexOf('.'));
				Identifier id = ownId(base, taken);
				try (InputStream in = Files.newInputStream(file)) {
					BlueprintReader.Read read = BlueprintReader.read(in, litematic, maxSize);
					loaded.add(blueprint(id, base, read, ownMeta(folder.resolve(base + ".json")), true));
				} catch (Exception e) {
					FairTrade.LOGGER.error("Failed to read blueprint {}: {}", file, e.toString());
				}
			}
		} catch (IOException e) {
			FairTrade.LOGGER.error("Can't list {}", folder, e);
		}

		return loaded;
	}

	private static BlueprintMeta ownMeta(Path file) {
		if (!Files.isRegularFile(file)) {
			return BlueprintMeta.NONE;
		}

		try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
			return meta(JsonParser.parseReader(reader), file.toString());
		} catch (Exception e) {
			FairTrade.LOGGER.error("Failed to read blueprint notes {}", file, e);
			return BlueprintMeta.NONE;
		}
	}

	private static BlueprintMeta meta(JsonElement json, String source) {
		return BlueprintMeta.CODEC.parse(JsonOps.INSTANCE, json)
			.resultOrPartial(error -> FairTrade.LOGGER.error("Invalid blueprint notes {}: {}", source, error))
			.orElse(BlueprintMeta.NONE);
	}

	/** fairtrade:own/&lt;file name&gt;, made of what an id may hold. */
	private static Identifier ownId(String base) {
		return FairTrade.id("own/" + base.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_"));
	}

	/** {@link #ownId}, with a number added when two file names come out the same. */
	private static Identifier ownId(String base, Set<Identifier> taken) {
		Identifier first = ownId(base);
		Identifier id = first;
		for (int n = 2; !taken.add(id); n++) {
			id = first.withSuffix("_" + n);
		}

		return id;
	}

	/** @param fileName  the name when neither the notes nor the file give one */
	private static Blueprint blueprint(Identifier id, String fileName, BlueprintReader.Read read, BlueprintMeta meta, boolean own) {
		if (read.unknown() > 0) {
			FairTrade.LOGGER.warn("Blueprint {}: {} kinds of blocks this game doesn't know are left out (from a mod that isn't installed, or saved in a "
				+ "newer game version: save blueprints in the oldest version they are for)", id, read.unknown());
		}

		String name = meta.name().or(read::name).orElse(fileName);
		String author = meta.author().or(read::author).orElse("");
		BlueprintShape shape = read.shape();
		Optional<Holder.Reference<VillagerProfession>> profession = meta.profession().isPresent()
			? meta.profession().flatMap(BuiltInRegistries.VILLAGER_PROFESSION::get)
			: profession(shape);
		if (meta.profession().isPresent() && profession.isEmpty()) {
			FairTrade.LOGGER.warn("Blueprint {} is for {}, a profession the game doesn't know", id, meta.profession().get());
		}

		Optional<BlockPos> workstation = profession.flatMap(holder -> shape.find(state -> isJobSite(state, holder.value())));
		return new Blueprint(id, name, author, profession.map(holder -> holder.key().identifier()), meta.tier(), own, shape, workstation);
	}

	/**
	 * The profession whose workstation stands in the building. Where there are several (a lectern as a
	 * cartographer's map stand), the one standing alone: decoration tends to come in numbers.
	 */
	private static Optional<Holder.Reference<VillagerProfession>> profession(BlueprintShape shape) {
		Map<BlockState, Integer> counts = shape.counts();
		List<Holder.Reference<VillagerProfession>> found = new ArrayList<>();
		Map<Holder.Reference<VillagerProfession>, Integer> blocks = new HashMap<>();
		BuiltInRegistries.VILLAGER_PROFESSION.listElements()
			.filter(holder -> !holder.is(VillagerProfession.NONE) && !holder.is(VillagerProfession.NITWIT))
			.forEach(holder -> counts.forEach((state, count) -> {
				if (isJobSite(state, holder.value())) {
					if (!blocks.containsKey(holder)) {
						found.add(holder);
					}

					blocks.merge(holder, count, Integer::sum);
				}
			}));

		return found.stream().filter(holder -> blocks.get(holder) == 1).findFirst().or(() -> found.stream().findFirst());
	}

	private static boolean isJobSite(BlockState state, VillagerProfession profession) {
		return PoiTypes.forState(state).map(profession.heldJobSite()::test).orElse(false);
	}

	private static List<Blueprint> sorted(List<Blueprint> blueprints) {
		return blueprints.stream()
			.sorted(Comparator.comparing((Blueprint blueprint) -> blueprint.profession().map(Identifier::toString).orElse("~"))
				.thenComparing(Blueprint::name))
			.toList();
	}

	// ---- Using ---------------------------------------------------------------------------------------------------

	/** The mod's and data packs' blueprints, then the server's own. */
	public List<Blueprint> all() {
		List<Blueprint> all = new ArrayList<>(this.builtin);
		all.addAll(this.own);
		return all;
	}

	public Optional<Blueprint> find(Identifier id) {
		return this.all().stream().filter(blueprint -> blueprint.id().equals(id)).findFirst();
	}

	/** What the ledger book lists; built once and kept until the blueprints change. */
	public List<BlueprintSummary> summaries() {
		List<BlueprintSummary> known = this.summaries;
		if (known == null) {
			known = this.all().stream().map(BlueprintManager::summary).toList();
			this.summaries = known;
		}

		return known;
	}

	private static BlueprintSummary summary(Blueprint blueprint) {
		ItemStack icon = blueprint.profession().flatMap(BuiltInRegistries.VILLAGER_PROFESSION::get)
			.map(holder -> new ItemStack(MarketBoard.workstationIcon(holder)))
			.orElseGet(() -> new ItemStack(Items.PAPER));
		BlueprintShape shape = blueprint.shape();
		return new BlueprintSummary(blueprint.id(), blueprint.name(), blueprint.author(), blueprint.profession(), icon, blueprint.tier(),
			shape.size(), shape.blockCount(), BlueprintMaterials.of(shape), blueprint.own(), blueprint.workstation());
	}

	/** Sends the blocks of a blueprint to a player who opened it in the book. */
	public static void sendPlan(ServerPlayer player, BlueprintRequestPayload request) {
		FairTradeConfig config = ConfigManager.get();
		if (!config.enabled || !config.blueprints.enabled || !Platform.INSTANCE.canSend(player, BlueprintPlanPayload.TYPE)) {
			return;
		}

		long now = player.level().getGameTime();
		Long last = INSTANCE.lastRequest.get(player);
		if (last != null && now - last < REQUEST_TICKS && now >= last) {
			return;
		}

		INSTANCE.lastRequest.put(player, now);
		INSTANCE.find(request.id()).ifPresent(blueprint -> Platform.INSTANCE.send(player, new BlueprintPlanPayload(blueprint.id(), blueprint.shape())));
	}

	/**
	 * Saves the blocks between two corners to the server's own folder, with a note of who saved it, and loads it.
	 *
	 * @return the saved blueprint
	 */
	public Blueprint save(ServerLevel level, BlockPos from, BlockPos to, String name, String author) throws IOException {
		BlockPos min = BlockPos.min(from, to);
		Vec3i size = BlueprintSelection.size(from, to);
		if (!BlueprintSelection.fits(size, ConfigManager.get().blueprints.maxSize)) {
			throw new IllegalArgumentException(size.getX() + "x" + size.getY() + "x" + size.getZ());
		}

		StructureTemplate template = new StructureTemplate();
		template.fillFromWorld(level, min, size, false, List.of(Blocks.STRUCTURE_VOID));
		template.setAuthor(author);
		CompoundTag saved = template.save(new CompoundTag());
		dropMarkers(saved, List.of(from.subtract(min), to.subtract(min)));
		Path folder = ownFolder();
		Files.createDirectories(folder);
		NbtIo.writeCompressed(saved, folder.resolve(name + ".nbt"));
		// Saved again over an older one: its notes (name, profession) stay, only the author is new.
		Path notesFile = folder.resolve(name + ".json");
		JsonObject notes = new JsonObject();
		if (Files.isRegularFile(notesFile)) {
			try (Reader reader = Files.newBufferedReader(notesFile, StandardCharsets.UTF_8)) {
				if (JsonParser.parseReader(reader) instanceof JsonObject old) {
					notes = old;
				}
			} catch (Exception e) {
				FairTrade.LOGGER.warn("Replacing unreadable blueprint notes {}: {}", notesFile, e.toString());
			}
		}

		notes.addProperty("author", author);
		Files.writeString(notesFile, new GsonBuilder().setPrettyPrinting().create().toJson(notes), StandardCharsets.UTF_8);
		this.reloadOwn();
		Identifier id = ownId(name);
		return this.own.stream().filter(blueprint -> blueprint.id().equals(id)).findFirst()
			.orElseThrow(() -> new IOException("The saved blueprint didn't load, see the log"));
	}

	/**
	 * Leaves out a marker block (blueprints.marker_blocks) standing on one of the two corners the area was picked by:
	 * a builder marks the corners to click them. Left out, the cell keeps whatever stands there when it is placed.
	 *
	 * @param corners  the two corners, from the area's lowest corner
	 */
	private static void dropMarkers(CompoundTag structure, List<BlockPos> corners) {
		Set<Block> markers = new HashSet<>();
		for (String id : ConfigManager.get().blueprints.markerBlocks) {
			Identifier key = Identifier.tryParse(id);
			if (key != null && BuiltInRegistries.BLOCK.containsKey(key)) {
				markers.add(BuiltInRegistries.BLOCK.getValue(key));
			}
		}

		if (markers.isEmpty()) {
			return;
		}

		ListTag palette = structure.getListOrEmpty("palette");
		Set<Integer> markerStates = new HashSet<>();
		for (int i = 0; i < palette.size(); i++) {
			if (markers.contains(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, palette.getCompoundOrEmpty(i)).getBlock())) {
				markerStates.add(i);
			}
		}

		if (markerStates.isEmpty()) {
			return;
		}

		ListTag blocks = structure.getListOrEmpty("blocks");
		blocks.removeIf(entry -> entry instanceof CompoundTag block && markerStates.contains(block.getIntOr("state", -1))
			&& corners.stream().anyMatch(corner -> isAt(block.getListOrEmpty("pos"), corner)));
	}

	private static boolean isAt(ListTag pos, BlockPos corner) {
		return pos.getIntOr(0, Integer.MIN_VALUE) == corner.getX() && pos.getIntOr(1, Integer.MIN_VALUE) == corner.getY()
			&& pos.getIntOr(2, Integer.MIN_VALUE) == corner.getZ();
	}
}
