package com.vvvlg.fairtrade.client.union;

import com.vvvlg.fairtrade.union.UnionJournal;

/** The little pictures the union tablet draws in chalk: '#' is chalk, anything else the board. */
final class ChalkPictures {
	private static final String[] LOCK = {"  ###  ", " #   # ", " #   # ", "#######", "### ###", "### ###", "#######"};
	private static final String[] BOAT = {"   #   ", "   ##  ", "   ### ", "   #   ", "#######", " ##### ", "  ###  "};
	private static final String[] CLOCK = {"  ###  ", " #   # ", "#  #  #", "#  ## #", "#     #", " #   # ", "  ###  "};
	private static final String[] CROSS = {"   #   ", "   #   ", " ##### ", "   #   ", "   #   ", "   #   ", "   #   "};
	private static final String[] CHILD = {"  ###  ", "  ###  ", "   #   ", " ##### ", "   #   ", "  # #  ", " #   # "};
	private static final String[] FIST = {" ####  ", "#######", "#######", "###### ", " ##### ", " ##### ", "  ###  "};
	/** A bed: a home wrecked. */
	private static final String[] BED = {"       ", "#      ", "#  ### ", "#######", "#######", "#     #", "#     #"};
	private static final String[] HOURGLASS = {"#######", " #   # ", "  # #  ", "   #   ", "  # #  ", " #   # ", "#######"};
	/** A crescent moon: a quiet night, the grudge fading. */
	private static final String[] MOON = {"  ###  ", " ##    ", "##     ", "##     ", "##     ", " ##    ", "  ###  "};
	private static final String[] FLAG = {"#####  ", "#######", "#####  ", "#      ", "#      ", "#      ", "#      "};
	private static final String[] PAPER = {"###### ", "#    # ", "# ## # ", "#    # ", "# ## # ", "#    # ", "###### "};
	/** A circle crossed out: no trade. */
	private static final String[] BOYCOTT = {"  ###  ", " #  ## ", "#  # ##", "# # # #", "## #  #", " ##  # ", "  ###  "};
	private static final String[] HEART = {" ## ## ", "#######", "#######", "#######", " ##### ", "  ###  ", "   #   "};

	/** The causes' pictures, in {@link com.vvvlg.fairtrade.union.UnionState.Cause} order, then "from before". */
	static final String[][] CAUSES = {LOCK, BOAT, CLOCK, CROSS, CHILD, FIST, BED, HOURGLASS};

	/** A villager's head, its nose long: 11 by 11. A child's, smaller. */
	static final String[] HEAD = {
		" ######### ", " #       # ", " #       # ", " # ##### # ", " # #   # # ", " #   #   # ", " #  # #  # ", " #  # #  # ",
		" #### #### ", "    # #    ", "    ###    "
	};
	static final String[] CHILD_HEAD = {" ####### ", " #     # ", " # ### # ", " #  #  # ", " # # # # ", " ### ### ", "   ###   "};
	static final String[] DOT = {"###", "###", "###"};
	static final String[] BULLET = {"##", "##"};
	static final String[] UP = {"  #  ", " ### ", "#####"};
	static final String[] DOWN = {"#####", " ### ", "  #  "};

	private ChalkPictures() {
	}

	/** The picture by a line of the journal. */
	static String[] of(UnionJournal.Kind kind) {
		return switch (kind) {
			case CELLS -> LOCK;
			case BOATS -> BOAT;
			case OVERWORK -> CLOCK;
			case KILLING -> CROSS;
			case CHILDREN -> CHILD;
			case HIT -> FIST;
			case HOMES -> BED;
			case DECAY -> MOON;
			case RALLY_STARTED, RALLY_MET, RALLY_FREED, RALLY_PAID, RALLY_IGNORED -> FLAG;
			case PROMISE_KEPT, PROMISE_BROKEN, PETITION_HANDED, PETITION_SIGNED, PETITION_REFUSED -> PAPER;
			case BOYCOTT_STARTED, BOYCOTT_ENDED -> BOYCOTT;
			case FORGIVEN -> HEART;
		};
	}
}
