import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Checks that the mod's data names only what the game version it is built for has: the blocks, fluids, points of
 * interest and tags in the shop rules, the entries of the mod's own tags, and the blocks and block properties of the
 * shipped blueprints. A block or tag a version lacks fails quietly in the game (a tag matches nothing, a blueprint block
 * turns into air), so this runs at build time, per version (`./gradlew :fabric-<mc>:checkData`, see
 * gradle/checkdata.gradle):
 *   java tools/CheckData.java <version> <reports dir> <jar list file> <resources dir>...
 * The reports dir is the game's own `--reports` output (blocks.json and registries.json); the jar list names jars whose
 * data/<ns>/tags/ count as existing tags (the vanilla server jar, the loader's conventional c: tags); the resources dirs
 * are the mod's processed resources for that version. Every problem is printed as "version  file: what"; the exit code
 * is 1 when there is any.
 */
public class CheckData {
	private final String version;
	private final Map<String, Map<String, List<String>>> blocks = new TreeMap<>();
	private final Set<String> modBlocks = new HashSet<>();
	private final Set<String> fluids = new HashSet<>();
	private final Set<String> pois = new HashSet<>();
	private final Set<String> blockTags = new HashSet<>();
	private final Set<String> fluidTags = new HashSet<>();
	private final Set<String> poiTags = new HashSet<>();
	private final List<String> problems = new ArrayList<>();

	private CheckData(String version) {
		this.version = version;
	}

	public static void main(String[] args) throws Exception {
		if (args.length < 4) {
			System.err.println("Usage: java tools/CheckData.java <version> <reports dir> <jar list file> <resources dir>...");
			System.exit(2);
		}
		CheckData check = new CheckData(args[0]);
		Path reports = Path.of(args[1]);
		check.readReports(reports);
		for (String jar : Files.readAllLines(Path.of(args[2]), StandardCharsets.UTF_8)) {
			if (!jar.isBlank() && jar.endsWith(".jar") && Files.isRegularFile(Path.of(jar))) {
				check.readJarTags(Path.of(jar));
			}
		}
		List<Path> resources = new ArrayList<>();
		for (int i = 3; i < args.length; i++) {
			Path dir = Path.of(args[i]);
			if (Files.isDirectory(dir)) {
				resources.add(dir);
				check.readOwnNames(dir);
			}
		}
		for (Path dir : resources) {
			check.checkRules(dir);
			check.checkTags(dir);
			check.checkBlueprints(dir);
		}

		if (check.problems.isEmpty()) {
			System.out.println("Data check " + args[0] + ": OK");
			return;
		}
		System.out.println("Data check " + args[0] + ": " + check.problems.size() + " problem(s)");
		check.problems.forEach(problem -> System.out.println("  " + problem));
		System.exit(1);
	}

	// --- What the game has

	@SuppressWarnings("unchecked")
	private void readReports(Path reports) throws IOException {
		Map<String, Object> blockReport = (Map<String, Object>) Json.parse(Files.readString(reports.resolve("blocks.json")));
		blockReport.forEach((id, value) -> {
			Map<String, List<String>> properties = new TreeMap<>();
			Object props = ((Map<String, Object>) value).get("properties");
			if (props instanceof Map<?, ?> map) {
				map.forEach((name, values) -> properties.put((String) name, (List<String>) values));
			}
			this.blocks.put(id, properties);
		});
		Map<String, Object> registries = (Map<String, Object>) Json.parse(Files.readString(reports.resolve("registries.json")));
		this.fluids.addAll(entries(registries, "minecraft:fluid"));
		this.pois.addAll(entries(registries, "minecraft:point_of_interest_type"));
	}

	@SuppressWarnings("unchecked")
	private static Set<String> entries(Map<String, Object> registries, String registry) {
		Object value = registries.get(registry);
		if (!(value instanceof Map<?, ?> map) || !(map.get("entries") instanceof Map<?, ?> entries)) {
			return Set.of();
		}
		return ((Map<String, Object>) entries).keySet();
	}

	private void readJarTags(Path jar) throws IOException {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			zip.stream().map(ZipEntry::getName).forEach(this::addTag);
		}
	}

	/** The mod's own tags and blocks (a block of the mod has a blockstates file). */
	private void readOwnNames(Path dir) throws IOException {
		try (Stream<Path> files = Files.walk(dir)) {
			files.filter(Files::isRegularFile).forEach(file -> {
				String path = dir.relativize(file).toString().replace('\\', '/');
				addTag(path);
				String[] parts = path.split("/");
				if (parts.length == 4 && parts[0].equals("assets") && parts[2].equals("blockstates") && parts[3].endsWith(".json")) {
					this.modBlocks.add(parts[1] + ":" + parts[3].substring(0, parts[3].length() - 5));
				}
			});
		}
	}

	/** Adds the tag a data path stands for, e.g. data/c/tags/block/chests.json; 1.21+ names the folders singular. */
	private void addTag(String path) {
		if (!path.startsWith("data/") || !path.endsWith(".json")) {
			return;
		}
		String[] parts = path.split("/", 5);
		if (parts.length < 5 || !parts[2].equals("tags")) {
			return;
		}
		String id = parts[1] + ":" + parts[4].substring(0, parts[4].length() - 5);
		switch (parts[3]) {
			case "block", "blocks" -> this.blockTags.add(id);
			case "fluid", "fluids" -> this.fluidTags.add(id);
			case "point_of_interest_type" -> this.poiTags.add(id);
			default -> {
			}
		}
	}

	private boolean blockExists(String id) {
		return this.blocks.containsKey(id) || this.modBlocks.contains(id);
	}

	// --- Checks

	private void checkRules(Path dir) throws IOException {
		for (Path file : files(dir, "glob:data/*/fairtrade/shop_rules/*.json")) {
			Object json = Json.parse(Files.readString(file));
			walk(json, (key, value) -> {
				switch (key) {
					case "blocks" -> names(value).forEach(name -> need(file, dir, name, this.blockTags, this::blockExists, "block"));
					case "fluid" -> names(value).forEach(name -> need(file, dir, name, this.fluidTags, this.fluids::contains, "fluid"));
					case "poi" -> names(value).forEach(name -> need(file, dir, name, this.poiTags, this.pois::contains, "point of interest"));
					default -> {
					}
				}
			});
		}
	}

	@SuppressWarnings("unchecked")
	private void checkTags(Path dir) throws IOException {
		for (Path file : files(dir, "glob:data/*/tags/{block,blocks}/**.json")) {
			Object json = Json.parse(Files.readString(file));
			if (!(json instanceof Map<?, ?> map) || !(map.get("values") instanceof List<?> values)) {
				continue;
			}
			for (Object value : values) {
				String name;
				if (value instanceof Map<?, ?> entry) {
					if (Boolean.FALSE.equals(entry.get("required"))) {
						continue;
					}
					name = (String) entry.get("id");
				} else {
					name = (String) value;
				}
				need(file, dir, name, this.blockTags, this::blockExists, "block");
			}
		}
	}

	/** The blueprints and the structure templates (the rich villages' houses): a block a version lacks turns into air. */
	private void checkBlueprints(Path dir) throws IOException {
		List<Path> templates = new ArrayList<>(files(dir, "glob:data/*/fairtrade/blueprints/*.nbt"));
		templates.addAll(files(dir, "glob:data/*/structure/**.nbt"));
		for (Path file : templates) {
			Map<String, Nbt.Tag> root = Nbt.read(file);
			Set<String> reported = new HashSet<>();
			for (Nbt.Tag tag : root.get("palette").list().items()) {
				Map<String, Nbt.Tag> entry = tag.compound();
				String name = Nbt.blockName(entry);
				if (!blockExists(name)) {
					if (reported.add(name)) {
						problem(file, dir, "block " + name + " does not exist (it turns into air)");
					}
					continue;
				}
				Map<String, List<String>> allowed = this.blocks.get(name);
				if (allowed == null) {
					continue;
				}
				Nbt.properties(entry).forEach((property, value) -> {
					List<String> values = allowed.get(property);
					if (values == null) {
						if (reported.add(name + "[" + property + "]")) {
							problem(file, dir, "block " + name + " has no property " + property);
						}
					} else if (!values.contains(value) && reported.add(name + "[" + property + "=" + value + "]")) {
						problem(file, dir, "block " + name + ": " + property + "=" + value + " is not one of " + values);
					}
				});
			}
		}
	}

	private void need(Path file, Path dir, String name, Set<String> tags, java.util.function.Predicate<String> exists, String what) {
		if (name.startsWith("#")) {
			if (!tags.contains(name.substring(1))) {
				problem(file, dir, what + " tag " + name + " does not exist (it matches nothing)");
			}
		} else if (!exists.test(name)) {
			problem(file, dir, what + " " + name + " does not exist");
		}
	}

	private void problem(Path file, Path dir, String what) {
		this.problems.add(this.version + "  " + dir.relativize(file).toString().replace('\\', '/') + ": " + what);
	}

	private static List<Path> files(Path dir, String glob) throws IOException {
		var matcher = dir.getFileSystem().getPathMatcher(glob);
		try (Stream<Path> files = Files.walk(dir)) {
			return files.filter(Files::isRegularFile).filter(file -> matcher.matches(Path.of(dir.relativize(file).toString().replace('\\', '/')))).sorted().toList();
		}
	}

	private static List<String> names(Object value) {
		List<String> names = new ArrayList<>();
		if (value instanceof String string) {
			names.add(string);
		} else if (value instanceof List<?> list) {
			list.forEach(item -> {
				if (item instanceof String string) {
					names.add(string);
				}
			});
		}
		return names;
	}

	private static void walk(Object json, java.util.function.BiConsumer<String, Object> visitor) {
		if (json instanceof Map<?, ?> map) {
			map.forEach((key, value) -> {
				visitor.accept((String) key, value);
				walk(value, visitor);
			});
		} else if (json instanceof List<?> list) {
			list.forEach(item -> walk(item, visitor));
		}
	}

	/** Just enough JSON for the reports and the mod's data: objects, arrays, strings, numbers, booleans, null. */
	static final class Json {
		private final String text;
		private int at;

		private Json(String text) {
			this.text = text;
		}

		static Object parse(String text) {
			Json json = new Json(text);
			Object value = json.value();
			json.space();
			if (json.at != text.length()) {
				throw new IllegalArgumentException("Trailing text at " + json.at);
			}
			return value;
		}

		private Object value() {
			space();
			char c = this.text.charAt(this.at);
			switch (c) {
				case '{': {
					Map<String, Object> map = new LinkedHashMap<>();
					this.at++;
					space();
					if (peek('}')) {
						return map;
					}
					do {
						space();
						String key = string();
						space();
						expect(':');
						map.put(key, value());
						space();
					} while (peek(','));
					expect('}');
					return map;
				}
				case '[': {
					List<Object> list = new ArrayList<>();
					this.at++;
					space();
					if (peek(']')) {
						return list;
					}
					do {
						list.add(value());
						space();
					} while (peek(','));
					expect(']');
					return list;
				}
				case '"':
					return string();
				default:
					int start = this.at;
					while (this.at < this.text.length() && ",}] \t\r\n".indexOf(this.text.charAt(this.at)) < 0) {
						this.at++;
					}
					String word = this.text.substring(start, this.at);
					return switch (word) {
						case "true" -> Boolean.TRUE;
						case "false" -> Boolean.FALSE;
						case "null" -> null;
						default -> Double.valueOf(word);
					};
			}
		}

		private String string() {
			expect('"');
			StringBuilder out = new StringBuilder();
			while (true) {
				char c = this.text.charAt(this.at++);
				if (c == '"') {
					return out.toString();
				}
				if (c == '\\') {
					char e = this.text.charAt(this.at++);
					switch (e) {
						case 'n' -> out.append('\n');
						case 't' -> out.append('\t');
						case 'r' -> out.append('\r');
						case 'b' -> out.append('\b');
						case 'f' -> out.append('\f');
						case 'u' -> {
							out.append((char) Integer.parseInt(this.text.substring(this.at, this.at + 4), 16));
							this.at += 4;
						}
						default -> out.append(e);
					}
				} else {
					out.append(c);
				}
			}
		}

		private void space() {
			while (this.at < this.text.length() && Character.isWhitespace(this.text.charAt(this.at))) {
				this.at++;
			}
		}

		private boolean peek(char c) {
			if (this.at < this.text.length() && this.text.charAt(this.at) == c) {
				this.at++;
				return true;
			}
			return false;
		}

		private void expect(char c) {
			if (!peek(c)) {
				throw new IllegalArgumentException("Expected '" + c + "' at " + this.at);
			}
		}
	}
}
