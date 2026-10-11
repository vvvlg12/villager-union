package com.vvvlg.fairtrade.client.union;

/**
 * The little pictures the union tablet draws dot by dot: '#' is chalk, anything else the board. The signs of causes
 * and professions are strokes instead, see {@link com.vvvlg.fairtrade.union.ChalkIcons}.
 */
final class ChalkPictures {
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
}
