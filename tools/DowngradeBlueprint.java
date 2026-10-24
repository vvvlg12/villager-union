import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes a structure .nbt for an older game version: the data version it is stamped with, palette entries in the
 * older "Name"/"Properties" form and blocks the older game doesn't have swapped for ones it does. An older game reads a
 * newer file as it is (it has no data fixer going back), and turns every block it doesn't know into air. Run from the
 * project root:
 *   java tools/DowngradeBlueprint.java <in.nbt> <out.nbt> <data version> [swap...]
 * A swap is `old=new` (the properties kept as they are, e.g. minecraft:iron_chain=minecraft:chain) or
 * `old=new[kept,properties;name=value,...]` (only the listed properties kept, the given ones set, e.g.
 * minecraft:oak_shelf=minecraft:lectern[facing,powered;has_book=false]). A swapped block loses its block entity data.
 * Data versions: 1.21.1 is 3955.
 */
public class DowngradeBlueprint {
	public static void main(String[] args) throws Exception {
		if (args.length < 3) {
			System.err.println("Usage: java tools/DowngradeBlueprint.java <in.nbt> <out.nbt> <data version> [old=new[kept;name=value]...]");
			System.exit(2);
		}
		Map<String, Swap> swaps = new LinkedHashMap<>();
		for (int i = 3; i < args.length; i++) {
			Swap swap = Swap.parse(args[i]);
			swaps.put(swap.from(), swap);
		}

		Map<String, Nbt.Tag> root = Nbt.read(Path.of(args[0]));
		root.put("DataVersion", Nbt.Tag.of(Integer.parseInt(args[2])));

		List<Nbt.Tag> palette = root.get("palette").list().items();
		Set<Integer> swapped = new HashSet<>();
		for (int i = 0; i < palette.size(); i++) {
			Map<String, Nbt.Tag> entry = palette.get(i).compound();
			String name = Nbt.blockName(entry);
			Map<String, String> properties = Nbt.properties(entry);
			Swap swap = swaps.get(name);
			if (swap != null) {
				name = swap.to();
				properties = swap.apply(properties);
				swapped.add(i);
				System.out.println("  " + swap.from() + " -> " + swap.to() + " " + properties);
			}
			Map<String, Nbt.Tag> rewritten = new LinkedHashMap<>();
			rewritten.put("Name", Nbt.Tag.of(name));
			if (!properties.isEmpty()) {
				Map<String, Nbt.Tag> props = new LinkedHashMap<>();
				properties.forEach((key, value) -> props.put(key, Nbt.Tag.of(value)));
				rewritten.put("Properties", new Nbt.Tag(Nbt.COMPOUND, props));
			}
			palette.set(i, new Nbt.Tag(Nbt.COMPOUND, rewritten));
		}

		int dropped = 0;
		for (Nbt.Tag block : root.get("blocks").list().items()) {
			Map<String, Nbt.Tag> compound = block.compound();
			if (swapped.contains((Integer) compound.get("state").value()) && compound.remove("nbt") != null) {
				dropped++;
			}
		}

		Path out = Path.of(args[1]);
		if (out.getParent() != null) {
			Files.createDirectories(out.getParent());
		}
		Nbt.write(out, root);
		System.out.println(args[0] + " -> " + out + " (data version " + args[2] + ", " + swapped.size() + " palette entries swapped, "
			+ dropped + " block entities dropped)");
	}

	/** @param kept  the properties kept, null to keep all */
	record Swap(String from, String to, Set<String> kept, Map<String, String> set) {
		static Swap parse(String text) {
			int equals = text.indexOf('=');
			String from = text.substring(0, equals);
			String to = text.substring(equals + 1);
			Set<String> kept = null;
			Map<String, String> set = new LinkedHashMap<>();
			int bracket = to.indexOf('[');
			if (bracket >= 0) {
				String inside = to.substring(bracket + 1, to.length() - 1);
				to = to.substring(0, bracket);
				String[] parts = inside.split(";", -1);
				kept = new HashSet<>();
				for (String name : parts[0].split(",")) {
					if (!name.isBlank()) {
						kept.add(name.trim());
					}
				}
				if (parts.length > 1) {
					for (String pair : parts[1].split(",")) {
						if (!pair.isBlank()) {
							String[] keyValue = pair.split("=", 2);
							set.put(keyValue[0].trim(), keyValue[1].trim());
						}
					}
				}
			}
			return new Swap(from, to, kept, set);
		}

		Map<String, String> apply(Map<String, String> properties) {
			Map<String, String> result = new LinkedHashMap<>();
			properties.forEach((key, value) -> {
				if (this.kept == null || this.kept.contains(key)) {
					result.put(key, value);
				}
			});
			result.putAll(this.set);
			return result;
		}
	}
}
