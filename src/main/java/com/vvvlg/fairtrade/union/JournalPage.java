package com.vvvlg.fairtrade.union;

import java.util.ArrayList;
import java.util.List;

/**
 * The union tablet's journal under the chart, laid out as lines: by day, the newest day first, each day's heading
 * ("Day 12") and then its entries, the newest first.
 */
public final class JournalPage {
	private JournalPage() {
	}

	/**
	 * A line of the page.
	 *
	 * @param day    the day it is under
	 * @param entry  the journal entry it shows (its index), or -1 for the day's heading
	 */
	public record Line(long day, int entry) {
		public boolean heading() {
			return this.entry < 0;
		}
	}

	/** The lines for the journal (oldest first). */
	public static List<Line> lines(List<UnionJournal.Entry> entries) {
		List<Line> lines = new ArrayList<>();
		long day = Long.MIN_VALUE;
		for (int i = entries.size() - 1; i >= 0; i--) {
			UnionJournal.Entry entry = entries.get(i);
			if (entry.day() != day) {
				day = entry.day();
				lines.add(new Line(day, -1));
			}

			lines.add(new Line(day, i));
		}

		return lines;
	}

	/** How far the page can scroll, in lines, with this many on show. */
	public static int maxScroll(List<Line> lines, int visible) {
		return Math.max(0, lines.size() - Math.max(1, visible));
	}

	/** The line of the entry, or -1: to scroll it into sight. */
	public static int lineOf(List<Line> lines, int entry) {
		for (int i = 0; i < lines.size(); i++) {
			if (lines.get(i).entry() == entry) {
				return i;
			}
		}

		return -1;
	}
}
