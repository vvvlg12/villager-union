import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Gives house structures saved as blueprints (no jigsaw blocks) the two jigsaws a village house has, so a village can
 * put them up: the entrance its street attaches to and the spot its villager is placed on. Run from the project root:
 *   java tools/AddVillageJigsaws.java <in dir> <out dir>
 * The biome is the file name's first word (plains_armorer_tier2.nbt: plains): the entrance takes that biome's streets
 * (minecraft:village/<biome>/streets, as vanilla houses do), the villager fairtrade:village/<biome>/villagers.
 * - Entrance: from each door (its lower half) a walk out along the door's axis, at feet and head height, through what
 *   a villager walks through (air, plants, snow, open gates...). The shortest walk that leaves the box wins. On the box
 *   edge at its end, the jigsaw stands right above the ground there (the topmost solid block below the door), facing
 *   out, keeping what was in its cell (air left out): a street's jigsaw stands one above its path, so the house's
 *   ground comes out level with the path.
 *   A house with an open front (no door leads out) gets it where its dirt path leads out instead.
 * - Villager: a floor cell inside (a roof within six blocks above) next to the workstation, two cells free above it;
 *   the jigsaw takes the floor block's place, facing up, as vanilla's do.
 * - First the sides of the box with nothing built on them (air, grass, flowers) are cut off: a street gives a house
 *   only the room left in its own 16 by 16 piece, so a strip of grass round a house keeps it out of most villages.
 * - The air at the ground and below (a stick selection takes a ring of it round a house on flat ground) is left out,
 *   so the house keeps the terrain round it instead of cutting a trench.
 * Prints a line per house; a house without a found entrance or villager spot is marked "CHECK" and written without
 * that jigsaw. The format (26.3's "id" or older "Name" palette entries) is kept: convert with ConvertBlueprints after.
 */
public class AddVillageJigsaws {
	/** Workstations by block, for the villager's spot. */
	static final Set<String> WORKSTATIONS = Set.of("blast_furnace", "smoker", "cartography_table", "brewing_stand", "composter", "barrel",
		"fletching_table", "cauldron", "water_cauldron", "lava_cauldron", "powder_snow_cauldron", "lectern", "stonecutter", "loom",
		"smithing_table", "grindstone");
	static final String[][] SIDES = {{"west", "-1", "0"}, {"east", "1", "0"}, {"north", "0", "-1"}, {"south", "0", "1"}};

	public static void main(String[] args) throws Exception {
		if (args.length < 2) {
			System.err.println("Usage: java tools/AddVillageJigsaws.java <in dir> <out dir>");
			System.exit(2);
		}

		Path out = Path.of(args[1]);
		Files.createDirectories(out);
		Set<Path> files = new TreeSet<>();
		try (DirectoryStream<Path> list = Files.newDirectoryStream(Path.of(args[0]), "*.nbt")) {
			list.forEach(files::add);
		}

		int checks = 0;
		for (Path file : files) {
			String name = file.getFileName().toString();
			Map<String, Nbt.Tag> root = Nbt.read(file);
			String cropped = crop(root);
			House house = new House(root);
			String biome = name.substring(0, name.indexOf('_'));
			StringBuilder line = new StringBuilder(String.format("%-34s %2dx%2dx%2d%s", name, house.sx, house.sy, house.sz, cropped));

			int[] spot = house.villagerSpot();
			int[] entrance = house.entrance();
			if (entrance == null) {
				line.append("  entrance CHECK (no door with a free way out)");
				checks++;
			} else {
				String ground = house.name(entrance[0], entrance[4], entrance[2]);
				int voided = house.voidAirUpTo(entrance[4]);
				line.append(String.format("  %d air at the ground left out", voided));
				house.setJigsaw(entrance, SIDES[entrance[3]][0] + "_up", "minecraft:building_entrance", "minecraft:building_entrance",
					"minecraft:village/" + biome + "/streets", "aligned");
				if (name.endsWith("_tier2.nbt")) {
					int[] showcase = house.showcaseSpot(entrance);
					if (showcase == null) {
						line.append("  no room for a showcase");
					} else {
						String trade = name.substring(name.indexOf('_') + 1, name.lastIndexOf("_tier2"));
						house.setBlock(showcase, "fairtrade:showcase", Map.of("facing", SIDES[entrance[3]][0], "trade", trade));
						line.append(String.format("  showcase at %d,%d,%d", showcase[0], showcase[1], showcase[2]));
					}
				}
				line.append(String.format("  entrance %s at %d,%d,%d (ground y%d, walk %d, on %s)", SIDES[entrance[3]][0], entrance[0], entrance[1],
					entrance[2], entrance[4], entrance[5], ground == null ? "nothing" : ground.replace("minecraft:", "")));
			}

			if (spot == null) {
				line.append("  villager CHECK (no free floor by the workstation)");
				checks++;
			} else {
				house.setJigsaw(spot, "up_north", "minecraft:bottom", "minecraft:bottom", "fairtrade:village/" + biome + "/villagers", "rollable");
				line.append(String.format("  villager at %d,%d,%d", spot[0], spot[1], spot[2]));
			}

			Nbt.write(out.resolve(name), house.root);
			System.out.println(line);
		}

		System.out.println(files.size() + " houses, " + checks + " CHECK");
	}

	/** What may stand on a side cut off the box: nothing built, only air and the plants growing round the house. */
	static boolean loose(String name) {
		String block = name.replace("minecraft:", "");
		return block.equals("air") || block.equals("short_grass") || block.equals("tall_grass") || block.equals("fern") || block.equals("large_fern")
			|| block.equals("bush") || block.equals("dead_bush") || block.equals("dandelion") || block.equals("poppy") || block.endsWith("_tulip")
			|| block.equals("cornflower") || block.equals("oxeye_daisy") || block.equals("azure_bluet") || block.equals("allium");
	}

	/**
	 * Cuts off the sides of the box (west, east, north, south) that hold nothing built: a stick selection takes a strip of
	 * grass round a house, and a village street gives a house only so much room (inside its own 16 by 16 piece), so a
	 * smaller box fits in more places. The blocks and entities move with the cut. " (was AxBxC)" when anything was cut.
	 */
	static String crop(Map<String, Nbt.Tag> root) {
		List<Nbt.Tag> size = root.get("size").list().items();
		int[] max = {(Integer) size.get(0).value() - 1, 0, (Integer) size.get(2).value() - 1};
		int[] min = {0, 0, 0};
		List<Nbt.Tag> palette = root.get("palette").list().items();
		List<Nbt.Tag> blocks = root.get("blocks").list().items();
		boolean cut = true;
		while (cut) {
			cut = false;
			for (int axis : new int[] {0, 2}) {
				for (boolean low : new boolean[] {true, false}) {
					if (max[axis] - min[axis] < 4) {
						continue;
					}

					int at = low ? min[axis] : max[axis];
					boolean empty = blocks.stream().allMatch(block -> {
						int c = (Integer) block.compound().get("pos").list().items().get(axis).value();
						return c != at || loose(Nbt.blockName(palette.get((Integer) block.compound().get("state").value()).compound()));
					});
					if (empty) {
						if (low) {
							min[axis]++;
						} else {
							max[axis]--;
						}

						cut = true;
					}
				}
			}
		}

		int oldX = (Integer) size.get(0).value();
		int oldZ = (Integer) size.get(2).value();
		int newX = max[0] - min[0] + 1;
		int newZ = max[2] - min[2] + 1;
		if (newX == oldX && newZ == oldZ) {
			return "";
		}

		blocks.removeIf(block -> {
			List<Nbt.Tag> pos = block.compound().get("pos").list().items();
			int x = (Integer) pos.get(0).value(), z = (Integer) pos.get(2).value();
			return x < min[0] || x > max[0] || z < min[2] || z > max[2];
		});
		for (Nbt.Tag block : blocks) {
			List<Nbt.Tag> pos = block.compound().get("pos").list().items();
			pos.set(0, Nbt.Tag.of((Integer) pos.get(0).value() - min[0]));
			pos.set(2, Nbt.Tag.of((Integer) pos.get(2).value() - min[2]));
		}

		if (root.get("entities") != null) {
			root.get("entities").list().items().removeIf(entity -> {
				List<Nbt.Tag> pos = entity.compound().get("blockPos").list().items();
				int x = (Integer) pos.get(0).value(), z = (Integer) pos.get(2).value();
				return x < min[0] || x > max[0] || z < min[2] || z > max[2];
			});
			for (Nbt.Tag entity : root.get("entities").list().items()) {
				List<Nbt.Tag> blockPos = entity.compound().get("blockPos").list().items();
				blockPos.set(0, Nbt.Tag.of((Integer) blockPos.get(0).value() - min[0]));
				blockPos.set(2, Nbt.Tag.of((Integer) blockPos.get(2).value() - min[2]));
				List<Nbt.Tag> pos = entity.compound().get("pos").list().items();
				pos.set(0, new Nbt.Tag(Nbt.DOUBLE, (Double) pos.get(0).value() - min[0]));
				pos.set(2, new Nbt.Tag(Nbt.DOUBLE, (Double) pos.get(2).value() - min[2]));
			}
		}

		size.set(0, Nbt.Tag.of(newX));
		size.set(2, Nbt.Tag.of(newZ));
		return String.format(" (was %dx%d)", oldX, oldZ);
	}

	static final class House {
		final Map<String, Nbt.Tag> root;
		final int sx, sy, sz;
		final boolean newFormat;
		final List<Nbt.Tag> palette;
		final Map<Long, Map<String, Nbt.Tag>> blocks = new LinkedHashMap<>();

		House(Map<String, Nbt.Tag> root) {
			this.root = root;
			List<Nbt.Tag> size = root.get("size").list().items();
			this.sx = (Integer) size.get(0).value();
			this.sy = (Integer) size.get(1).value();
			this.sz = (Integer) size.get(2).value();
			this.palette = root.get("palette").list().items();
			this.newFormat = !this.palette.isEmpty() && this.palette.getFirst().compound().containsKey("id");
			for (Nbt.Tag block : root.get("blocks").list().items()) {
				List<Nbt.Tag> pos = block.compound().get("pos").list().items();
				this.blocks.put(key((Integer) pos.get(0).value(), (Integer) pos.get(1).value(), (Integer) pos.get(2).value()), block.compound());
			}
		}

		static long key(int x, int y, int z) {
			return ((long) x << 40) | ((long) y << 20) | z;
		}

		boolean inside(int x, int y, int z) {
			return x >= 0 && y >= 0 && z >= 0 && x < this.sx && y < this.sy && z < this.sz;
		}

		Map<String, Nbt.Tag> state(int x, int y, int z) {
			Map<String, Nbt.Tag> block = this.blocks.get(key(x, y, z));
			return block == null ? null : this.palette.get((Integer) block.get("state").value()).compound();
		}

		/** The block's name, null for a cell the blueprint leaves out. */
		String name(int x, int y, int z) {
			Map<String, Nbt.Tag> state = this.state(x, y, z);
			return state == null ? null : Nbt.blockName(state);
		}

		/** What a villager walks through. */
		boolean passable(int x, int y, int z) {
			String name = this.name(x, y, z);
			if (name == null) {
				return true;
			}

			String block = name.replace("minecraft:", "");
			if (block.endsWith("fence_gate")) {
				return true;
			}

			return block.equals("air") || block.endsWith("_door") || block.equals("snow") || block.endsWith("carpet") || block.endsWith("grass") && !block.equals("grass_block")
				|| block.contains("fern") || block.endsWith("flower") || block.endsWith("_tulip") || block.equals("dandelion") || block.equals("poppy")
				|| block.equals("bush") || block.endsWith("torch") || block.endsWith("button") || block.endsWith("pressure_plate")
				|| block.endsWith("_sign") || block.endsWith("_banner") || block.equals("rail") || block.equals("dead_bush") || block.endsWith("sapling")
				|| block.equals("sugar_cane");
		}

		boolean solid(int x, int y, int z) {
			return !this.passable(x, y, z) && !this.name(x, y, z).endsWith("air");
		}

		/**
		 * {x, y, z, side, ground y, walk length} of the best entrance, or null: from a door to the street; a house with an
		 * open front (no door to the street) from the path that leads in.
		 */
		int[] entrance() {
			int[] best = null;
			for (boolean doors : new boolean[] {true, false}) {
				for (Map.Entry<Long, Map<String, Nbt.Tag>> entry : this.blocks.entrySet()) {
					Map<String, Nbt.Tag> state = this.palette.get((Integer) entry.getValue().get("state").value()).compound();
					Map<String, String> properties = Nbt.properties(state);
					String name = Nbt.blockName(state);
					long k = entry.getKey();
					int x = (int) (k >> 40), y = (int) ((k >> 20) & 0xFFFFF), z = (int) (k & 0xFFFFF);
					if (doors && name.endsWith("_door") && "lower".equals(properties.get("half"))) {
						String facing = properties.getOrDefault("facing", "north");
						boolean alongX = facing.equals("east") || facing.equals("west");
						for (int side = 0; side < 4; side++) {
							if ((Integer.parseInt(SIDES[side][1]) != 0) == alongX) {
								best = better(best, this.walk(x, y, z, side));
							}
						}
					} else if (!doors && name.equals("minecraft:dirt_path")) {
						for (int side = 0; side < 4; side++) {
							best = better(best, this.walk(x, y + 1, z, side));
						}
					}
				}

				if (best != null) {
					return best;
				}
			}

			return null;
		}

		static int[] better(int[] best, int[] candidate) {
			return candidate != null && (best == null || candidate[5] < best[5]) ? candidate : best;
		}

		/** A walk from a cell out of the box at feet and head height; the entrance at its end, or null if blocked. */
		int[] walk(int x, int feet, int z, int side) {
			int dx = Integer.parseInt(SIDES[side][1]), dz = Integer.parseInt(SIDES[side][2]);
			int steps = 0;
			int cx = x, cz = z;
			while (this.inside(cx + dx, feet, cz + dz)) {
				cx += dx;
				cz += dz;
				steps++;
				if (!this.passable(cx, feet, cz) || !this.passable(cx, feet + 1, cz)) {
					return null;
				}
			}

			// A door on the edge itself (its side cut off, nothing in front of it): the street meets it right there.
			// The ground at the edge: the topmost solid block below the feet.
			int gy = Math.max(0, feet - 1);
			for (int yy = feet - 1; yy >= 0; yy--) {
				if (this.solid(cx, yy, cz)) {
					gy = yy;
					break;
				}
			}

			// The jigsaw goes right above that ground: a street's jigsaw stands one above its path, so the house's ground
			// comes out level with the path (a jigsaw in the ground itself lifts the house a block above the street).
			return new int[] {cx, gy + 1, cz, side, gy, steps};
		}

		/** A floor cell next to the workstation, inside the house, two cells free above, or null. */
		int[] villagerSpot() {
			List<int[]> stations = new ArrayList<>();
			for (Map.Entry<Long, Map<String, Nbt.Tag>> entry : this.blocks.entrySet()) {
				String name = Nbt.blockName(this.palette.get((Integer) entry.getValue().get("state").value()).compound()).replace("minecraft:", "");
				if (WORKSTATIONS.contains(name)) {
					long k = entry.getKey();
					stations.add(new int[] {(int) (k >> 40), (int) ((k >> 20) & 0xFFFFF), (int) (k & 0xFFFFF)});
				}
			}

			int[] best = null;
			int bestDistance = Integer.MAX_VALUE;
			for (int[] station : stations) {
				for (int x = station[0] - 3; x <= station[0] + 3; x++) {
					for (int z = station[2] - 3; z <= station[2] + 3; z++) {
						for (int y = Math.max(1, station[1] - 1); y <= station[1] + 1; y++) {
							if (!this.inside(x, y - 1, z) || !this.inside(x, y + 1, z) || !this.solid(x, y - 1, z)
								|| !"minecraft:air".equals(this.name(x, y, z)) || !"minecraft:air".equals(this.name(x, y + 1, z)) || !this.roofed(x, y + 2, z)) {
								continue;
							}

							int distance = Math.abs(x - station[0]) + Math.abs(z - station[2]) + Math.abs(y - station[1]);
							if (distance < bestDistance) {
								bestDistance = distance;
								best = new int[] {x, y - 1, z};
							}
						}
					}
				}
			}

			return best;
		}

		/**
		 * Leaves out the air at the ground and below (the ring of air a stick selection takes round a house on flat
		 * ground): placed, it would cut a trench into the terrain round the house. How many cells.
		 */
		int voidAirUpTo(int ground) {
			int before = this.blocks.size();
			this.blocks.values().removeIf(block -> {
				int y = (Integer) block.get("pos").list().items().get(1).value();
				return y <= ground && Nbt.blockName(this.palette.get((Integer) block.get("state").value()).compound()).equals("minecraft:air");
			});
			this.root.get("blocks").list().items().removeIf(tag -> !this.blocks.containsValue(tag.compound()));
			return before - this.blocks.size();
		}

		boolean roofed(int x, int from, int z) {
			for (int y = from; y < Math.min(this.sy, from + 6); y++) {
				if (this.solid(x, y, z)) {
					return true;
				}
			}

			return false;
		}

		/**
		 * A place for the shop's showcase by the entrance: on the box edge beside it, a step or two along the front, with
		 * ground under it and room above it, so it stands outside facing the street. Null if the front has none.
		 */
		int[] showcaseSpot(int[] entrance) {
			int side = entrance[3];
			int dx = Integer.parseInt(SIDES[side][1]), dz = Integer.parseInt(SIDES[side][2]);
			int px = dz != 0 ? 1 : 0;
			int pz = px == 0 ? 1 : 0;
			// On the edge first; then a row or two in from it, only under the open sky (the yard, not inside the house).
			for (int depth = 0; depth <= 2; depth++) {
				for (int k : new int[] {1, -1, 2, -2, 3, -3}) {
					int x = entrance[0] - dx * depth + px * k, y = entrance[1], z = entrance[2] - dz * depth + pz * k;
					if (this.inside(x, y, z) && this.inside(x, y + 1, z) && y > 0 && this.free(x, y, z) && this.free(x, y + 1, z)
						&& this.solid(x, y - 1, z) && (depth == 0 || !this.roofed(x, y + 2, z))) {
						return new int[] {x, y, z};
					}
				}
			}

			return null;
		}

		/** Nothing built there: left out, air or a plant. */
		boolean free(int x, int y, int z) {
			String name = this.name(x, y, z);
			return name == null || name.equals("minecraft:air") || AddVillageJigsaws.loose(name);
		}

		/** Puts a block at the cell, replacing what is there. */
		void setBlock(int[] at, String name, Map<String, String> properties) {
			Map<String, Nbt.Tag> props = new LinkedHashMap<>();
			properties.forEach((key, value) -> props.put(key, Nbt.Tag.of(value)));
			Map<String, Nbt.Tag> state = new LinkedHashMap<>();
			state.put(this.newFormat ? "id" : "Name", Nbt.Tag.of(name));
			state.put(this.newFormat ? "properties" : "Properties", new Nbt.Tag(Nbt.COMPOUND, props));
			int index = this.palette.size();
			this.palette.add(new Nbt.Tag(Nbt.COMPOUND, state));
			Map<String, Nbt.Tag> block = this.blocks.get(key(at[0], at[1], at[2]));
			if (block == null) {
				block = new LinkedHashMap<>();
				List<Nbt.Tag> pos = new ArrayList<>(List.of(Nbt.Tag.of(at[0]), Nbt.Tag.of(at[1]), Nbt.Tag.of(at[2])));
				block.put("pos", new Nbt.Tag(Nbt.LIST, new Nbt.ListTag(Nbt.INT, pos)));
				this.root.get("blocks").list().items().add(new Nbt.Tag(Nbt.COMPOUND, block));
				this.blocks.put(key(at[0], at[1], at[2]), block);
			}

			block.put("state", Nbt.Tag.of(index));
			block.remove("nbt");
		}

		/** Puts a jigsaw at the cell, the block there (if any) its final state. */
		void setJigsaw(int[] at, String orientation, String name, String target, String pool, String joint) {
			Map<String, Nbt.Tag> old = this.state(at[0], at[1], at[2]);
			// Nothing there (a left out cell) or air: structure void, which the game places as nothing.
			String finalState = old == null || Nbt.blockName(old).equals("minecraft:air") ? "minecraft:structure_void" : stateString(old);
			Map<String, Nbt.Tag> props = new LinkedHashMap<>();
			props.put("orientation", Nbt.Tag.of(orientation));
			Map<String, Nbt.Tag> jigsaw = new LinkedHashMap<>();
			jigsaw.put(this.newFormat ? "id" : "Name", Nbt.Tag.of("minecraft:jigsaw"));
			jigsaw.put(this.newFormat ? "properties" : "Properties", new Nbt.Tag(Nbt.COMPOUND, props));
			int index = this.palette.size();
			this.palette.add(new Nbt.Tag(Nbt.COMPOUND, jigsaw));

			Map<String, Nbt.Tag> data = new LinkedHashMap<>();
			data.put("joint", Nbt.Tag.of(joint));
			data.put("final_state", Nbt.Tag.of(finalState));
			data.put("name", Nbt.Tag.of(name));
			data.put("pool", Nbt.Tag.of(pool));
			data.put("id", Nbt.Tag.of("minecraft:jigsaw"));
			data.put("target", Nbt.Tag.of(target));
			Map<String, Nbt.Tag> block = this.blocks.get(key(at[0], at[1], at[2]));
			if (block == null) {
				block = new LinkedHashMap<>();
				List<Nbt.Tag> pos = new ArrayList<>(List.of(Nbt.Tag.of(at[0]), Nbt.Tag.of(at[1]), Nbt.Tag.of(at[2])));
				block.put("pos", new Nbt.Tag(Nbt.LIST, new Nbt.ListTag(Nbt.INT, pos)));
				this.root.get("blocks").list().items().add(new Nbt.Tag(Nbt.COMPOUND, block));
				this.blocks.put(key(at[0], at[1], at[2]), block);
			}

			block.put("state", Nbt.Tag.of(index));
			block.put("nbt", new Nbt.Tag(Nbt.COMPOUND, data));
		}

		static String stateString(Map<String, Nbt.Tag> state) {
			Map<String, String> properties = Nbt.properties(state);
			if (properties.isEmpty()) {
				return Nbt.blockName(state);
			}

			List<String> pairs = new ArrayList<>();
			properties.forEach((key, value) -> pairs.add(key + "=" + value));
			return Nbt.blockName(state) + "[" + String.join(",", pairs) + "]";
		}
	}
}
