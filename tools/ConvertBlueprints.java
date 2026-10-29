import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Converts a whole folder of structure .nbt files built in a newer game for an older one, and checks every block of
 * the result against what that version has. Run from the project root:
 *   java tools/ConvertBlueprints.java <in dir> <out dir> <26.3|26.2|1.21.1> [--markers block,block]
 * - 26.3 keeps the format: only the markers go and the blocks are checked.
 * - 26.2: data version 4903, palette entries as "Name"/"Properties" (26.2 reads no "id"/"properties").
 * - 1.21.1: the same at data version 3955, and the blocks 1.21.1 lacks swapped as the mod's own 1.21.1 data does
 *   (the cartographer's shelf as a lectern, its map stand there; see {@link #SWAPS_1_21_1}).
 * --markers: blocks a builder marked the corners with (to click them with the stick); on any of the box's eight corners
 * they are left out (the cell keeps whatever stands there when the house is placed). Inside the house they stay.
 * What is checked: the version's own block report (versions/<mc>/fabric/build/data-reports/out/reports/blocks.json,
 * written by `./gradlew :fabric-<mc>:dataReports`); every block, property and value it lacks is printed as
 * "file: what" and the exit code is 1. A block of the mod (fairtrade:) is taken as existing.
 */
public class ConvertBlueprints {
	static final Map<String, Integer> DATA_VERSIONS = Map.of("26.3", 5023, "26.2", 4903, "1.21.1", 3955);
	/** Blocks 1.21.1 doesn't have, by the blocks it does. */
	static final List<String> SWAPS_1_21_1 = List.of(
		"minecraft:iron_chain=minecraft:chain",
		"minecraft:oak_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:spruce_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:birch_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:jungle_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:acacia_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:dark_oak_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:mangrove_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:cherry_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:pale_oak_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:bamboo_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:crimson_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:warped_shelf=minecraft:lectern[facing;has_book=false,powered=false]",
		"minecraft:bush=minecraft:short_grass[]"
	);

	public static void main(String[] args) throws Exception {
		if (args.length < 3 || !DATA_VERSIONS.containsKey(args[2])) {
			System.err.println("Usage: java tools/ConvertBlueprints.java <in dir> <out dir> <26.3|26.2|1.21.1> [--markers block,block]");
			System.exit(2);
		}

		Path in = Path.of(args[0]);
		Path out = Path.of(args[1]);
		String version = args[2];
		Set<String> markers = new HashSet<>();
		for (int i = 3; i < args.length; i++) {
			if (args[i].equals("--markers") && i + 1 < args.length) {
				markers.addAll(List.of(args[++i].split(",")));
			}
		}

		Map<String, DowngradeBlueprint.Swap> swaps = new LinkedHashMap<>();
		if (version.equals("1.21.1")) {
			for (String text : SWAPS_1_21_1) {
				DowngradeBlueprint.Swap swap = DowngradeBlueprint.Swap.parse(text);
				swaps.put(swap.from(), swap);
			}
		}

		Map<String, Map<String, List<String>>> known = blocks(Path.of("versions", version, "fabric", "build", "data-reports", "out", "reports", "blocks.json"));
		Files.createDirectories(out);
		List<String> problems = new ArrayList<>();
		Map<String, Integer> swapCounts = new TreeMap<>();
		int files = 0;
		int markersLeftOut = 0;
		try (DirectoryStream<Path> list = Files.newDirectoryStream(in, "*.nbt")) {
			for (Path file : list) {
				Map<String, Nbt.Tag> root = Nbt.read(file);
				markersLeftOut += dropCornerMarkers(root, markers);
				if (!version.equals("26.3")) {
					root.put("DataVersion", Nbt.Tag.of(DATA_VERSIONS.get(version)));
				}

				List<Nbt.Tag> palette = root.get("palette").list().items();
				Set<Integer> swapped = new HashSet<>();
				for (int i = 0; i < palette.size(); i++) {
					Map<String, Nbt.Tag> entry = palette.get(i).compound();
					String name = Nbt.blockName(entry);
					Map<String, String> properties = Nbt.properties(entry);
					DowngradeBlueprint.Swap swap = swaps.get(name);
					if (swap != null) {
						swapCounts.merge(swap.from() + " -> " + swap.to(), 1, Integer::sum);
						name = swap.to();
						properties = swap.apply(properties);
						swapped.add(i);
					}

					check(file.getFileName() + "", name, properties, known, problems);
					if (!version.equals("26.3")) {
						palette.set(i, new Nbt.Tag(Nbt.COMPOUND, entry(name, properties)));
					}
				}

				// A swapped block's own data (a shelf's items) belongs to the block it was.
				for (Nbt.Tag block : root.get("blocks").list().items()) {
					if (swapped.contains((Integer) block.compound().get("state").value())) {
						block.compound().remove("nbt");
					}
				}

				Nbt.write(out.resolve(file.getFileName()), root);
				files++;
			}
		}

		System.out.println(files + " files " + in + " -> " + out + " (" + version + "), " + markersLeftOut + " corner markers left out");
		swapCounts.forEach((swap, count) -> System.out.println("  " + swap + ": in " + count + " files"));
		if (problems.isEmpty()) {
			System.out.println("Every block is in " + version + ".");
			return;
		}

		System.out.println(problems.size() + " problem(s) in " + version + ":");
		problems.forEach(problem -> System.out.println("  " + problem));
		System.exit(1);
	}

	/** Leaves out the marker blocks standing on a corner of the box; how many. */
	static int dropCornerMarkers(Map<String, Nbt.Tag> root, Set<String> markers) {
		if (markers.isEmpty()) {
			return 0;
		}

		List<Nbt.Tag> palette = root.get("palette").list().items();
		Set<Integer> markerStates = new HashSet<>();
		for (int i = 0; i < palette.size(); i++) {
			if (markers.contains(Nbt.blockName(palette.get(i).compound()))) {
				markerStates.add(i);
			}
		}

		List<Nbt.Tag> size = root.get("size").list().items();
		int[] max = new int[3];
		for (int i = 0; i < 3; i++) {
			max[i] = (Integer) size.get(i).value() - 1;
		}

		List<Nbt.Tag> blocks = root.get("blocks").list().items();
		int before = blocks.size();
		blocks.removeIf(block -> {
			if (!markerStates.contains((Integer) block.compound().get("state").value())) {
				return false;
			}

			List<Nbt.Tag> pos = block.compound().get("pos").list().items();
			for (int i = 0; i < 3; i++) {
				int c = (Integer) pos.get(i).value();
				if (c != 0 && c != max[i]) {
					return false;
				}
			}

			return true;
		});
		return before - blocks.size();
	}

	static Map<String, Nbt.Tag> entry(String name, Map<String, String> properties) {
		Map<String, Nbt.Tag> entry = new LinkedHashMap<>();
		entry.put("Name", Nbt.Tag.of(name));
		if (!properties.isEmpty()) {
			Map<String, Nbt.Tag> props = new LinkedHashMap<>();
			properties.forEach((key, value) -> props.put(key, Nbt.Tag.of(value)));
			entry.put("Properties", new Nbt.Tag(Nbt.COMPOUND, props));
		}

		return entry;
	}

	static void check(String file, String name, Map<String, String> properties, Map<String, Map<String, List<String>>> known, List<String> problems) {
		if (name.startsWith("fairtrade:")) {
			return;
		}

		Map<String, List<String>> block = known.get(name);
		if (block == null) {
			problems.add(file + ": no block " + name);
			return;
		}

		properties.forEach((key, value) -> {
			List<String> values = block.get(key);
			if (values == null) {
				problems.add(file + ": " + name + " has no property " + key);
			} else if (!values.contains(value)) {
				problems.add(file + ": " + name + " has no " + key + "=" + value);
			}
		});
	}

	@SuppressWarnings("unchecked")
	static Map<String, Map<String, List<String>>> blocks(Path report) throws Exception {
		if (!Files.isRegularFile(report)) {
			throw new IllegalStateException("No block report " + report + ": run ./gradlew :fabric-<version>:dataReports first");
		}

		Map<String, Map<String, List<String>>> blocks = new TreeMap<>();
		((Map<String, Object>) CheckData.Json.parse(Files.readString(report))).forEach((id, value) -> {
			Map<String, List<String>> properties = new TreeMap<>();
			if (((Map<String, Object>) value).get("properties") instanceof Map<?, ?> map) {
				map.forEach((key, values) -> properties.put((String) key, (List<String>) values));
			}

			blocks.put(id, properties);
		});
		return blocks;
	}
}
