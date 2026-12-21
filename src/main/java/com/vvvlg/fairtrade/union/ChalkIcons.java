package com.vvvlg.fairtrade.union;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The union tablet's little signs as a hand would draw them in chalk: a few straight strokes on a 12 by 12 grid (0 to
 * 11 each way, y down), stroke after stroke. A sign for every profession of vanilla's, by the villager's head on the
 * Villagers page, and for every cause and line of the journal.
 */
public final class ChalkIcons {
	/** The grid's size: points go from 0 to {@code GRID - 1}. */
	public static final int GRID = 12;
	public static final int MIN_STROKES = 4;
	public static final int MAX_STROKES = 12;
	private static final String VANILLA = "minecraft:";

	/** One straight stroke of chalk, from the first point to the second. */
	public record Stroke(int x0, int y0, int x1, int y1) {
	}

	/** Strokes through the points one after another: x0, y0, x1, y1, x2, y2... */
	private static List<Stroke> path(int... points) {
		List<Stroke> strokes = new ArrayList<>();
		for (int i = 2; i + 1 < points.length; i += 2) {
			strokes.add(new Stroke(points[i - 2], points[i - 1], points[i], points[i + 1]));
		}

		return strokes;
	}

	/** Several paths, one after another. */
	private static List<Stroke> paths(int[]... paths) {
		List<Stroke> strokes = new ArrayList<>();
		for (int[] path : paths) {
			strokes.addAll(path(path));
		}

		return List.copyOf(strokes);
	}

	// ---- Professions: what each one works with ------------------------------------------------------------------------

	/**
	 * An ear of wheat: a narrow ear on its stem, its awns fanned out above, a leaf. (Grains along the stem looked like a
	 * fir, a straw hat like a boat.)
	 */
	public static final List<Stroke> FARMER = paths(new int[] {6, 11, 6, 7}, new int[] {6, 7, 5, 6, 5, 3, 6, 2, 7, 3, 7, 6, 6, 7},
		new int[] {5, 4, 7, 4}, new int[] {6, 2, 4, 0}, new int[] {6, 2, 6, 0}, new int[] {6, 2, 8, 0}, new int[] {6, 10, 8, 8});
	/** A fish, its tail to the right. */
	public static final List<Stroke> FISHERMAN = paths(new int[] {1, 6, 4, 3, 8, 4, 9, 6, 8, 8, 4, 9, 1, 6}, new int[] {9, 6, 11, 4, 11, 8, 9, 6});
	/** Shears: two blades crossing, a handle to each. */
	public static final List<Stroke> SHEPHERD = paths(new int[] {2, 1, 7, 7, 10, 10, 7, 11, 7, 7}, new int[] {10, 1, 5, 7, 2, 10, 5, 11, 5, 7});
	/** A bow, its string, an arrow on it. */
	public static final List<Stroke> FLETCHER = paths(new int[] {3, 1, 6, 2, 8, 4, 9, 6, 8, 8, 6, 10, 3, 11, 3, 1}, new int[] {1, 6, 10, 6},
		new int[] {8, 4, 10, 6, 8, 8});
	/** An open book. */
	public static final List<Stroke> LIBRARIAN = paths(new int[] {6, 3, 1, 2, 1, 10, 6, 11, 11, 10, 11, 2, 6, 3, 6, 11}, new int[] {2, 5, 5, 6},
		new int[] {7, 6, 10, 5});
	/** A map with a star on it. */
	public static final List<Stroke> CARTOGRAPHER = paths(new int[] {1, 2, 11, 2, 11, 10, 1, 10, 1, 2}, new int[] {6, 3, 8, 9, 3, 5, 9, 5, 4, 9, 6, 3});
	/** A potion: the neck, the round body, the line of what is in it. */
	public static final List<Stroke> CLERIC = paths(new int[] {4, 1, 8, 1}, new int[] {5, 1, 5, 4, 2, 7, 3, 11, 9, 11, 10, 7, 7, 4, 7, 1},
		new int[] {3, 8, 9, 8});
	/** A chestplate. */
	public static final List<Stroke> ARMORER = paths(new int[] {1, 1, 4, 1, 6, 3, 8, 1, 11, 1, 9, 5, 9, 11, 3, 11, 3, 5, 1, 1});
	/** A sword, point up and to the right. */
	public static final List<Stroke> WEAPONSMITH = paths(new int[] {4, 7, 10, 1, 11, 1, 11, 2, 5, 8}, new int[] {2, 6, 6, 10}, new int[] {4, 8, 1, 11});
	/** A pickaxe. */
	public static final List<Stroke> TOOLSMITH = paths(new int[] {1, 4, 3, 2, 6, 1, 9, 2, 11, 4}, new int[] {6, 2, 6, 11});
	/** A leg of ham, the bone with its knob sticking out. */
	public static final List<Stroke> BUTCHER = paths(new int[] {1, 4, 3, 1, 7, 1, 9, 3, 9, 6, 6, 8, 3, 8, 1, 6, 1, 4}, new int[] {7, 7, 10, 10},
		new int[] {9, 11, 11, 9});
	/** A boot. */
	public static final List<Stroke> LEATHERWORKER = paths(new int[] {3, 1, 7, 1, 7, 7, 11, 9, 11, 11, 3, 11, 3, 1}, new int[] {3, 4, 7, 4});
	/** Bricks in a wall. */
	public static final List<Stroke> MASON = paths(new int[] {1, 3, 11, 3, 11, 9, 1, 9, 1, 3}, new int[] {1, 6, 11, 6}, new int[] {6, 3, 6, 6},
		new int[] {3, 6, 3, 9}, new int[] {9, 6, 9, 9});
	/** A question mark: no work yet, or a profession the tablet doesn't know. */
	public static final List<Stroke> UNKNOWN = paths(new int[] {3, 3, 5, 1, 8, 1, 9, 3, 8, 5, 6, 6, 6, 8}, new int[] {6, 10, 6, 11});
	/** An empty circle: a nitwit has nothing to work with. */
	public static final List<Stroke> NITWIT = paths(new int[] {4, 1, 8, 1, 11, 4, 11, 8, 8, 11, 4, 11, 1, 8, 1, 4, 4, 1});

	private static final Map<String, List<Stroke>> PROFESSIONS = Map.ofEntries(
		Map.entry("armorer", ARMORER),
		Map.entry("butcher", BUTCHER),
		Map.entry("cartographer", CARTOGRAPHER),
		Map.entry("cleric", CLERIC),
		Map.entry("farmer", FARMER),
		Map.entry("fisherman", FISHERMAN),
		Map.entry("fletcher", FLETCHER),
		Map.entry("leatherworker", LEATHERWORKER),
		Map.entry("librarian", LIBRARIAN),
		Map.entry("mason", MASON),
		Map.entry("nitwit", NITWIT),
		Map.entry("shepherd", SHEPHERD),
		Map.entry("toolsmith", TOOLSMITH),
		Map.entry("weaponsmith", WEAPONSMITH),
		Map.entry("none", UNKNOWN)
	);

	// ---- Causes and the journal --------------------------------------------------------------------------------------

	/** A padlock: kept in a cell. */
	public static final List<Stroke> LOCK = paths(new int[] {3, 5, 3, 3, 5, 1, 7, 1, 9, 3, 9, 5}, new int[] {1, 5, 11, 5, 11, 11, 1, 11, 1, 5},
		new int[] {6, 7, 6, 9});
	/** A boat with a sail. */
	public static final List<Stroke> BOAT = paths(new int[] {1, 7, 11, 7, 9, 10, 3, 10, 1, 7}, new int[] {6, 7, 6, 1, 10, 5, 6, 5});
	/** A clock at too late an hour: overwork. */
	public static final List<Stroke> CLOCK = paths(new int[] {4, 1, 8, 1, 11, 4, 11, 8, 8, 11, 4, 11, 1, 8, 1, 4, 4, 1}, new int[] {6, 3, 6, 6, 9, 7});
	/** A grave's cross: a killing. */
	public static final List<Stroke> CROSS = paths(new int[] {6, 1, 6, 11}, new int[] {2, 4, 10, 4}, new int[] {1, 11, 11, 11}, new int[] {4, 11, 6, 9, 8, 11});
	/** A little figure: a child. */
	public static final List<Stroke> CHILD = paths(new int[] {5, 1, 7, 1, 7, 3, 5, 3, 5, 1}, new int[] {6, 3, 6, 8}, new int[] {3, 5, 9, 5},
		new int[] {4, 11, 6, 8, 8, 11});
	/** A fist: the fingers curled, the thumb across, the wrist. */
	public static final List<Stroke> FIST = paths(new int[] {2, 3, 10, 3, 10, 9, 2, 9, 2, 3}, new int[] {4, 3, 4, 6}, new int[] {6, 3, 6, 6},
		new int[] {8, 3, 8, 6}, new int[] {2, 7, 7, 7}, new int[] {4, 9, 4, 11}, new int[] {8, 9, 8, 11});
	/** A bed: a home wrecked. */
	public static final List<Stroke> BED = paths(new int[] {1, 2, 1, 11}, new int[] {1, 7, 11, 7, 11, 11}, new int[] {1, 5, 4, 5},
		new int[] {4, 4, 11, 4, 11, 7});
	/** An hourglass: from before the week the tablet shows. */
	public static final List<Stroke> HOURGLASS = paths(new int[] {2, 1, 10, 1, 2, 11, 10, 11, 2, 1});
	/** A crescent moon: a quiet night, the grudge fading. */
	/** A note: villagers woken by a singing fish. */
	public static final List<Stroke> NOTE = paths(new int[] {8, 9, 8, 1, 11, 3}, new int[] {8, 9, 6, 8, 4, 9, 4, 10, 6, 11, 8, 10, 8, 9});
	public static final List<Stroke> MOON =paths(new int[] {7, 1, 3, 3, 2, 6, 3, 9, 7, 11, 5, 8, 5, 4, 7, 1});
	/** A flag: a rally. */
	public static final List<Stroke> FLAG = paths(new int[] {2, 11, 2, 1, 10, 3, 2, 6}, new int[] {1, 11, 4, 11});
	/** A sheet with lines: the petition. */
	public static final List<Stroke> PAPER = paths(new int[] {2, 1, 8, 1, 10, 3, 10, 11, 2, 11, 2, 1}, new int[] {4, 5, 8, 5}, new int[] {4, 8, 8, 8});
	/** A circle crossed out: no trade. */
	public static final List<Stroke> BOYCOTT = paths(new int[] {4, 1, 8, 1, 11, 4, 11, 8, 8, 11, 4, 11, 1, 8, 1, 4, 4, 1}, new int[] {3, 3, 9, 9});
	/** A heart: forgiven. */
	public static final List<Stroke> HEART = paths(new int[] {6, 4, 4, 2, 2, 2, 1, 4, 2, 7, 6, 11, 10, 7, 11, 4, 10, 2, 8, 2, 6, 4});

	/** A golden apple for repeated cures. */
	private static final List<Stroke> APPLE = paths(new int[] {6, 4, 3, 3, 1, 5, 3, 11, 6, 10, 9, 11, 11, 5, 9, 3, 6, 4},
		new int[] {6, 4, 6, 2, 8, 1});

	/** The causes' signs, in {@link UnionState.Cause} order, then "from before". */
	public static final List<List<Stroke>> CAUSES = List.of(LOCK, BOAT, CLOCK, CROSS, CHILD, FIST, BED, APPLE, NOTE, HOURGLASS);

	private ChalkIcons() {
	}

	/**
	 * The sign of a villager's profession, as the union's journal writes it ("minecraft:librarian", "" for none): the
	 * question mark for one the tablet doesn't know (another mod's).
	 */
	public static List<Stroke> profession(String profession) {
		String path = profession.isEmpty() ? "none" : profession.startsWith(VANILLA) ? profession.substring(VANILLA.length()) : null;
		List<Stroke> icon = path != null ? PROFESSIONS.get(path) : null;
		return icon != null ? icon : UNKNOWN;
	}

	/** Vanilla's professions that have a sign of their own ("none" included). */
	public static List<String> professions() {
		return PROFESSIONS.keySet().stream().sorted().toList();
	}

	/** The sign by a line of the journal. */
	public static List<Stroke> of(UnionJournal.Kind kind) {
		return switch (kind) {
			case CELLS -> LOCK;
			case BOATS -> BOAT;
			case OVERWORK -> CLOCK;
			case KILLING -> CROSS;
			case CHILDREN -> CHILD;
			case HIT -> FIST;
			case HOMES -> BED;
			case CURE -> APPLE;
			case NOISE -> NOTE;
			case DECAY -> MOON;
			case RALLY_STARTED, RALLY_MET, RALLY_FREED, RALLY_PAID, RALLY_IGNORED -> FLAG;
			case PROMISE_KEPT, PROMISE_BROKEN, PETITION_HANDED, PETITION_SIGNED, PETITION_REFUSED -> PAPER;
			case BOYCOTT_STARTED, BOYCOTT_ENDED -> BOYCOTT;
			case FORGIVEN -> HEART;
		};
	}

	/** A point of the grid on a sign drawn this many pixels across: 0 at 0, 11 at {@code size - 1}. */
	public static int scale(int point, int size) {
		return (int) Math.round(point * (size - 1) / (double) (GRID - 1));
	}
}
