import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Gives the containers of the rich-village houses (structure .nbt files) their loot: every chest and barrel with
 * nothing in it gets the vanilla loot table of a house of its village and trade, so the game fills it when a player
 * first opens it. A container the builder filled by hand, or one that already names a table, is left as it is.
 * Nothing else in a file is touched: only the "nbt" of those blocks.
 *
 * <pre>
 * java tools/HouseLoot.java report &lt;folder&gt;     what containers the houses have and what is in them
 * java tools/HouseLoot.java apply &lt;folder&gt;      write the loot tables
 * </pre>
 *
 * The folder is searched for files named {@code <biome>_<profession>_tier<N>.nbt}. Launched next to Nbt.java.
 */
public final class HouseLoot {
	/** Vanilla village chests by trade; the rest get the house chest of their biome. All exist from 1.21.1 to 26.3. */
	private static final Map<String, String> BY_PROFESSION = Map.ofEntries(
		Map.entry("armorer", "minecraft:chests/village/village_armorer"),
		Map.entry("butcher", "minecraft:chests/village/village_butcher"),
		Map.entry("cartographer", "minecraft:chests/village/village_cartographer"),
		Map.entry("cleric", "minecraft:chests/village/village_temple"),
		Map.entry("fisherman", "minecraft:chests/village/village_fisher"),
		Map.entry("fletcher", "minecraft:chests/village/village_fletcher"),
		Map.entry("leatherworker", "minecraft:chests/village/village_tannery"),
		Map.entry("mason", "minecraft:chests/village/village_mason"),
		Map.entry("shepherd", "minecraft:chests/village/village_shepherd"),
		Map.entry("toolsmith", "minecraft:chests/village/village_toolsmith"),
		Map.entry("weaponsmith", "minecraft:chests/village/village_weaponsmith")
	);

	private static final List<String> BIOMES = List.of("desert", "plains", "savanna", "snowy", "taiga");

	private HouseLoot() {
	}

	public static void main(String[] args) throws IOException {
		if (args.length != 2 || !(args[0].equals("report") || args[0].equals("apply"))) {
			System.err.println("Usage: java tools/HouseLoot.java report|apply <folder>");
			System.exit(2);
		}

		boolean apply = args[0].equals("apply");
		List<Path> files;
		try (Stream<Path> walk = Files.walk(Path.of(args[1]))) {
			files = walk.filter(path -> path.getFileName().toString().matches("[a-z]+_[a-z]+_tier\\d\\.nbt")).sorted().toList();
		}

		Map<String, Integer> totals = new TreeMap<>();
		int changed = 0;
		for (Path file : files) {
			Map<String, Nbt.Tag> root = Nbt.read(file);
			String table = table(file.getFileName().toString());
			List<String> lines = new ArrayList<>();
			boolean dirty = false;
			List<Nbt.Tag> palette = root.get("palette").list().items();
			for (Nbt.Tag blockTag : root.get("blocks").list().items()) {
				Map<String, Nbt.Tag> block = blockTag.compound();
				String name = Nbt.blockName(palette.get((Integer) block.get("state").value()).compound());
				if (name.equals("minecraft:jigsaw") && block.get("nbt") != null && block.get("nbt").compound().get("final_state") != null) {
					// A connector turns into its final state, a block with no data: a container there comes out empty.
					String finalState = block.get("nbt").compound().get("final_state").string();
					String becomes = finalState.contains("[") ? finalState.substring(0, finalState.indexOf('[')) : finalState;
					if (isContainer(becomes)) {
						String kind = becomes.substring(becomes.indexOf(':') + 1);
						lines.add(kind + ": STAYS EMPTY (a connector block stands in its place)");
						totals.merge(kind + " stays empty: a connector block stands in its place", 1, Integer::sum);
					}
				}

				if (!isContainer(name)) {
					continue;
				}

				// A block saved with no data of its own (the game then makes an empty one) gets it here, when needed.
				Nbt.Tag data = block.get("nbt");
				Map<String, Nbt.Tag> nbt = data != null ? data.compound() : new java.util.LinkedHashMap<>(Map.of("id", Nbt.Tag.of(name)));
				if (data == null && apply && (takesLoot(name) && table != null || burns(name))) {
					block.put("nbt", new Nbt.Tag(Nbt.COMPOUND, nbt));
				}

				boolean filled = nbt.containsKey("Items") && !nbt.get("Items").list().items().isEmpty();
				boolean named = nbt.containsKey("LootTable");
				String what = named ? "table " + nbt.get("LootTable").string() : filled ? "items by hand" : "empty";
				if (takesLoot(name) && !filled && !named && table != null) {
					what = "empty -> " + table;
					if (apply) {
						nbt.put("LootTable", Nbt.Tag.of(table));
						dirty = true;
					}
				}

				String kind = name.substring(name.indexOf(':') + 1);
				if (burns(name) && !filled) {
					// Furnaces take no loot table in any version: a little fuel, and food in the ones that cook it.
					List<Nbt.Tag> items = furnaceItems(file.getFileName().toString(), kind, lines.size());
					what = "empty -> " + describe(items);
					if (apply) {
						nbt.put("Items", new Nbt.Tag(Nbt.LIST, new Nbt.ListTag(Nbt.COMPOUND, items)));
						dirty = true;
					}
				}

				lines.add(kind + ": " + what);
				totals.merge(kind + " " + (what.startsWith("empty ->") ? (burns(name) ? "empty, gets fuel" : "empty, gets a table")
					: what.startsWith("table") ? "has a table" : what), 1, Integer::sum);
			}

			if (!lines.isEmpty()) {
				System.out.println(file.getFileName() + "  " + String.join("; ", lines));
			}

			if (dirty) {
				Nbt.write(file, root);
				changed++;
			}
		}

		System.out.println();
		totals.forEach((what, count) -> System.out.println(count + "  " + what));
		System.out.println(files.size() + " houses" + (apply ? ", " + changed + " written" : ""));
	}

	/** Blocks that keep items. */
	private static boolean isContainer(String block) {
		return takesLoot(block) || block.endsWith("furnace") || block.endsWith(":smoker") || block.endsWith(":hopper") || block.endsWith(":dropper")
			|| block.endsWith(":dispenser") || block.endsWith("shulker_box");
	}

	/** Blocks whose block entity fills itself from a "LootTable" (furnaces and smokers do not). */
	private static boolean takesLoot(String block) {
		return block.equals("minecraft:chest") || block.equals("minecraft:trapped_chest") || block.equals("minecraft:barrel");
	}

	private static boolean burns(String block) {
		return block.equals("minecraft:furnace") || block.equals("minecraft:smoker") || block.equals("minecraft:blast_furnace");
	}

	/**
	 * What an empty furnace of a house holds: one to four coal or charcoal in the fuel slot, and in a smoker or a
	 * farmer's furnace one to three pieces of cooked food in the result slot. Always the same for the same house and
	 * furnace (worked out from the file name), so running the tool again changes nothing.
	 */
	private static List<Nbt.Tag> furnaceItems(String fileName, String kind, int index) {
		int hash = Math.floorMod((fileName + "#" + kind + index).hashCode(), 997);
		String trade = fileName.split("_").length > 1 ? fileName.split("_")[1] : "";
		List<Nbt.Tag> items = new ArrayList<>();
		items.add(stack(1, hash % 3 == 0 ? "minecraft:charcoal" : "minecraft:coal", 1 + hash % 4));
		String food = kind.equals("smoker") ? (trade.equals("fisherman") ? "minecraft:cooked_cod" : hash % 2 == 0 ? "minecraft:cooked_porkchop" : "minecraft:cooked_beef")
			: kind.equals("furnace") && trade.equals("farmer") ? "minecraft:baked_potato" : null;
		if (food != null) {
			items.add(stack(2, food, 1 + hash / 4 % 3));
		}

		return items;
	}

	/** An item of a container: slot, id and count, as every version from 1.21.1 reads it. */
	private static Nbt.Tag stack(int slot, String id, int count) {
		Map<String, Nbt.Tag> item = new java.util.LinkedHashMap<>();
		item.put("Slot", new Nbt.Tag(Nbt.BYTE, (byte) slot));
		item.put("id", Nbt.Tag.of(id));
		item.put("count", Nbt.Tag.of(count));
		return new Nbt.Tag(Nbt.COMPOUND, item);
	}

	private static String describe(List<Nbt.Tag> items) {
		List<String> parts = new ArrayList<>();
		for (Nbt.Tag item : items) {
			parts.add(item.compound().get("count").value() + " " + item.compound().get("id").string().substring("minecraft:".length()));
		}

		return String.join(" + ", parts);
	}

	/** The loot table for a house file like plains_armorer_tier2.nbt; null if the name says nothing. */
	private static String table(String fileName) {
		String[] parts = fileName.split("_");
		if (parts.length < 3 || !BIOMES.contains(parts[0])) {
			return null;
		}

		return BY_PROFESSION.getOrDefault(parts[1], "minecraft:chests/village/village_" + parts[0] + "_house");
	}
}
