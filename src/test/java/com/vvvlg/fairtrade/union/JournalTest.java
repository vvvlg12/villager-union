package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

/**
 * The union tablet's detail page without the screen: the journal (counting the same thing together, two weeks, 64
 * entries), the attitude chart (points, colours of the segments, trend, the point under the mouse, the bubble), the
 * tally kept for survival, and how the journal's lines are written and laid out.
 */
class JournalTest {
	private static final String LIBRARIAN = "minecraft:librarian";

	private static UnionJournal.Entry entry(long day, int tick, UnionJournal.Kind kind, String who, int delta, int after) {
		return UnionJournal.Entry.of(day, tick, kind, who, delta, after);
	}

	// ---- The journal --------------------------------------------------------------------------------------------------

	@Test
	void theSameThingInARowTheSameDayIsCountedTogether() {
		UnionJournal journal = UnionJournal.EMPTY
			.add(entry(5, 100, UnionJournal.Kind.CELLS, LIBRARIAN, 3, 3))
			.add(entry(5, 900, UnionJournal.Kind.CELLS, LIBRARIAN, 3, 6))
			.add(entry(5, 1200, UnionJournal.Kind.CELLS, LIBRARIAN, 3, 9));
		assertEquals(1, journal.entries().size());
		UnionJournal.Entry counted = journal.last();
		assertEquals(3, counted.count());
		assertEquals(9, counted.delta());
		assertEquals(9, counted.after());
		assertEquals(0, counted.before());
		// The last time is kept.
		assertEquals(1200, counted.tick());

		// Another villager, another day, or something else between: apart.
		journal = journal.add(entry(5, 1300, UnionJournal.Kind.CELLS, "minecraft:mason", 3, 12));
		journal = journal.add(entry(5, 1400, UnionJournal.Kind.CELLS, LIBRARIAN, 3, 15));
		journal = journal.add(entry(6, 0, UnionJournal.Kind.CELLS, LIBRARIAN, 3, 18));
		assertEquals(4, journal.entries().size());
		assertEquals(1, journal.last().count());
	}

	@Test
	void theJournalKeepsTwoWeeksAndTheNewestEntries() {
		UnionJournal journal = UnionJournal.EMPTY;
		for (int day = 1; day <= 20; day++) {
			journal = journal.add(entry(day, 0, UnionJournal.Kind.DECAY, "", -1, 20 - day));
		}

		UnionJournal kept = journal.since(20);
		assertEquals(UnionJournal.DAYS, kept.entries().size());
		assertEquals(7L, kept.entries().getFirst().day());
		assertEquals(7L, UnionJournal.firstDay(20));
		// Nothing older: the same journal.
		assertTrue(kept.since(20) == kept);

		journal = UnionJournal.EMPTY;
		for (int i = 0; i < 100; i++) {
			journal = journal.add(entry(3, i, i % 2 == 0 ? UnionJournal.Kind.HIT : UnionJournal.Kind.CELLS, "", 1, i + 1));
		}

		assertEquals(UnionJournal.MAX_ENTRIES, journal.entries().size());
		assertEquals(100, journal.last().after());
		assertEquals(100 - UnionJournal.MAX_ENTRIES + 1, journal.entries().getFirst().after());
	}

	@Test
	void anEntryKeepsToTheDay() {
		UnionJournal.Entry entry = new UnionJournal.Entry(4, 30000, UnionJournal.Kind.HIT, "", 0, 1, -3);
		assertEquals(UnionJournal.DAY_TICKS - 1, entry.tick());
		assertEquals(1, entry.count());
		assertEquals(0, entry.after());
		assertEquals(4L * UnionJournal.DAY_TICKS + UnionJournal.DAY_TICKS - 1, entry.time());
		assertTrue(UnionJournal.Kind.HIT.offence());
		assertFalse(UnionJournal.Kind.DECAY.offence());
		for (UnionState.Cause cause : UnionState.Cause.values()) {
			assertTrue(UnionJournal.Kind.of(cause).offence(), cause.toString());
		}
	}

	// ---- The chart ----------------------------------------------------------------------------------------------------

	/** Two weeks to day 20: an offence on day 10, another the same day, the grudge fading, forgiven on day 18. */
	private static List<UnionJournal.Entry> twoWeeks() {
		return List.of(
			entry(10, 6000, UnionJournal.Kind.CELLS, LIBRARIAN, 3, 3),
			entry(10, 12000, UnionJournal.Kind.HIT, LIBRARIAN, 1, 4),
			entry(11, 0, UnionJournal.Kind.DECAY, "", -1, 3),
			entry(12, 0, UnionJournal.Kind.DECAY, "", -1, 2),
			entry(18, 3000, UnionJournal.Kind.FORGIVEN, "", -2, 0));
	}

	@Test
	void eachEntryIsAPointJoinedToTheOneBefore() {
		AttitudeChart.Layout chart = AttitudeChart.layout(twoWeeks(), 0, 10, 20L, 12000, 0, 0, 280, 100);
		List<AttitudeChart.Point> points = chart.points();
		// Where the two weeks start, just before the first entry, the five entries, now.
		assertEquals(8, points.size());
		assertFalse(points.getFirst().event());
		assertFalse(points.getLast().event());
		assertEquals(0, points.getFirst().x());
		assertEquals(10, points.getFirst().attitude());
		// Level until the first entry, straight above it: no slope over the days nothing happened.
		assertFalse(points.get(1).event());
		assertEquals(10, points.get(1).attitude());
		assertEquals(points.get(2).x(), points.get(1).x());
		assertEquals(List.of(7, 6, 7, 8, 10), points.subList(2, 7).stream().map(AttitudeChart.Point::attitude).toList());
		// Left to right by time, a day apart.
		for (int i = 1; i < points.size(); i++) {
			assertTrue(points.get(i).x() >= points.get(i - 1).x());
		}

		assertEquals(chart.dayX(11) - chart.dayX(10), chart.dayX(12) - chart.dayX(11), 1);
		assertEquals(280, chart.dayX(21));
		// Lower is worse: the rally line (0) is above the bottom, no grievance at the top.
		assertEquals(0, chart.y(10));
		assertTrue(chart.y(0) < chart.bottom());
		assertEquals(4, chart.pointOf(2));
	}

	@Test
	void segmentsDownAreWorseUpBetter() {
		AttitudeChart.Layout chart = AttitudeChart.layout(twoWeeks(), 0, 10, 20L, 12000, 0, 0, 280, 100);
		assertEquals(List.of(AttitudeChart.Change.LEVEL, AttitudeChart.Change.WORSE, AttitudeChart.Change.WORSE, AttitudeChart.Change.BETTER,
			AttitudeChart.Change.BETTER, AttitudeChart.Change.BETTER, AttitudeChart.Change.LEVEL), chart.segments());
	}

	@Test
	void aGrudgeOverTheThresholdGoesBelowTheRallyLine() {
		List<UnionJournal.Entry> entries = List.of(entry(19, 100, UnionJournal.Kind.KILLING, "", 15, 15));
		AttitudeChart.Layout chart = AttitudeChart.layout(entries, 15, 10, 20L, 0, 0, 0, 280, 100);
		assertEquals(-5, chart.points().get(2).attitude());
		assertTrue(chart.low() < -5);
		assertTrue(chart.y(-5) < chart.bottom() && chart.y(-5) > chart.y(0));
	}

	@Test
	void theTrendLooksThreeDaysBack() {
		// Forgiven two days ago: better.
		assertEquals(AttitudeChart.Change.BETTER, AttitudeChart.trend(twoWeeks(), 0, 20L, 3000));
		// Long after: level.
		assertEquals(AttitudeChart.Change.LEVEL, AttitudeChart.trend(twoWeeks(), 0, 25L, 0));
		// An offence today after a quiet while: worse.
		assertEquals(AttitudeChart.Change.WORSE, AttitudeChart.trend(List.of(entry(20, 1000, UnionJournal.Kind.HIT, LIBRARIAN, 1, 1)), 1, 20L, 2000));
		// Over the three days, an offence today doesn't undo what was forgiven before: still better.
		List<UnionJournal.Entry> today = new ArrayList<>(twoWeeks());
		today.add(entry(20, 1000, UnionJournal.Kind.HIT, LIBRARIAN, 1, 1));
		assertEquals(AttitudeChart.Change.BETTER, AttitudeChart.trend(today, 1, 20L, 2000));
		assertEquals(AttitudeChart.Change.LEVEL, AttitudeChart.trend(List.of(), 0, 20L, 0));
		assertEquals(4, AttitudeChart.pointsAt(twoWeeks(), 10L * UnionJournal.DAY_TICKS + 13000, 0));
		assertEquals(0, AttitudeChart.pointsAt(twoWeeks(), 0L, 0));
	}

	@Test
	void theMouseFindsTheNearestEventPoint() {
		AttitudeChart.Layout chart = AttitudeChart.layout(twoWeeks(), 0, 10, 20L, 12000, 0, 0, 280, 100);
		AttitudeChart.Point hit = chart.points().get(4);
		assertEquals(4, AttitudeChart.pointAt(chart.points(), hit.x() + 1, hit.y() - 1, 4.0));
		assertEquals(-1, AttitudeChart.pointAt(chart.points(), hit.x() + 30, hit.y() + 30, 4.0));
		// The start of the line is no event.
		AttitudeChart.Point start = chart.points().getFirst();
		assertEquals(-1, AttitudeChart.pointAt(chart.points(), start.x(), start.y(), 2.0));
	}

	@Test
	void theBubbleStaysOnTheBoard() {
		AttitudeChart.Bubble bubble = AttitudeChart.bubble(100, 80, 60, 20, 0, 0, 300, 200);
		assertTrue(bubble.above());
		assertEquals(52, bubble.y());
		assertEquals(104, bubble.x());
		// By the right edge: to the left.
		AttitudeChart.Bubble left = AttitudeChart.bubble(280, 80, 60, 20, 0, 0, 300, 200);
		assertTrue(left.x() + left.width() <= 280);
		// By the top: below.
		AttitudeChart.Bubble below = AttitudeChart.bubble(100, 10, 60, 20, 0, 0, 300, 200);
		assertFalse(below.above());
		assertTrue(below.y() > 10);
		assertEquals(below.y(), below.baseY());
		// The tail leaves the bubble over the point.
		assertTrue(bubble.baseX() >= bubble.x() && bubble.baseX() < bubble.x() + bubble.width());
	}

	@Test
	void entriesGoOneWayOrTheOther() {
		assertEquals(AttitudeChart.Change.WORSE, AttitudeChart.of(entry(1, 0, UnionJournal.Kind.HIT, "", 1, 1)));
		assertEquals(AttitudeChart.Change.BETTER, AttitudeChart.of(entry(1, 0, UnionJournal.Kind.DECAY, "", -1, 0)));
		assertEquals(AttitudeChart.Change.WORSE, AttitudeChart.of(entry(1, 0, UnionJournal.Kind.RALLY_STARTED, "", 0, 9)));
		assertEquals(AttitudeChart.Change.BETTER, AttitudeChart.of(entry(1, 0, UnionJournal.Kind.PETITION_SIGNED, "", 0, 9)));
		assertEquals(AttitudeChart.Change.LEVEL, AttitudeChart.of(entry(1, 0, UnionJournal.Kind.PETITION_HANDED, "", 0, 9)));
	}

	@Test
	void theAxisMarksDontCrowd() {
		AttitudeChart.Layout chart = AttitudeChart.layout(twoWeeks(), 0, 10, 20L, 12000, 0, 0, 280, 100);
		// The rally line, the grumbling line (10 - 4), no grievance.
		assertEquals(List.of(0, 6, 10), AttitudeChart.ticks(chart, 4, 10, 9));
		// Under the rally line: its lowest point too.
		AttitudeChart.Layout worse = AttitudeChart.layout(List.of(entry(19, 100, UnionJournal.Kind.KILLING, "", 30, 30)), 30, 10, 20L, 0, 0, 0, 280,
			100);
		assertEquals(List.of(-20, 0, 6, 10), AttitudeChart.ticks(worse, 4, 10, 9));
		// Too near to read: the first ones stay.
		assertEquals(List.of(0, 10), AttitudeChart.ticks(chart, 9, 10, 9));
	}

	// ---- The tally ----------------------------------------------------------------------------------------------------

	@Test
	void aTallyIsSticksInFivesTheFifthAcross() {
		assertTrue(ChalkTally.strokes(0, 0, 0, 7).isEmpty());
		assertEquals(3, ChalkTally.strokes(3, 0, 0, 7).size());
		List<int[]> five = ChalkTally.strokes(5, 0, 0, 7);
		assertEquals(5, five.size());
		int[] across = five.getLast();
		assertTrue(across[0] < 0 && across[2] > 6 && across[1] > across[3]);
		assertEquals(7, ChalkTally.strokes(7, 0, 0, 7).size());
		assertEquals(5, ChalkTally.width(3));
		assertEquals(8, ChalkTally.width(5));
		assertEquals(14, ChalkTally.width(7));
		assertEquals(0, ChalkTally.width(0));
		// At most thirty: six groups of four sticks and one across.
		assertEquals(30, ChalkTally.strokes(100, 0, 0, 7).size());
		assertTrue(ChalkTally.more(31));
		assertFalse(ChalkTally.more(30));
	}

	// ---- The lines ----------------------------------------------------------------------------------------------------

	@Test
	void theJournalIsReadByDayNewestFirst() {
		List<JournalPage.Line> lines = JournalPage.lines(twoWeeks());
		assertEquals(List.of(new JournalPage.Line(18, -1), new JournalPage.Line(18, 4), new JournalPage.Line(12, -1), new JournalPage.Line(12, 3),
			new JournalPage.Line(11, -1), new JournalPage.Line(11, 2), new JournalPage.Line(10, -1), new JournalPage.Line(10, 1),
			new JournalPage.Line(10, 0)), lines);
		assertEquals(0, JournalPage.maxScroll(lines, 20));
		assertEquals(5, JournalPage.maxScroll(lines, 4));
		assertEquals(8, JournalPage.lineOf(lines, 0));
		assertEquals(-1, JournalPage.lineOf(lines, 9));
		assertTrue(JournalPage.lines(List.of()).isEmpty());
	}

	@Test
	void linesNameTheVillagerInTheRightForm() {
		assertEquals("fairtrade.journal.cells", JournalWords.key(UnionJournal.Kind.CELLS));
		assertEquals(JournalWords.Form.WITH, JournalWords.form(UnionJournal.Kind.BOATS));
		assertEquals(JournalWords.Form.WHOM, JournalWords.form(UnionJournal.Kind.HIT));
		assertEquals(JournalWords.Form.NONE, JournalWords.form(UnionJournal.Kind.RALLY_PAID));
		assertEquals("fairtrade.journal.who.librarian.with", JournalWords.whoKey(LIBRARIAN, JournalWords.Form.WITH));
		assertEquals("fairtrade.journal.who.child.whom", JournalWords.whoKey(UnionJournal.Entry.CHILD, JournalWords.Form.WHOM));
		assertEquals("fairtrade.journal.who.none.whom", JournalWords.whoKey("", JournalWords.Form.WHOM));
		assertNull(JournalWords.whoKey("mymod:potter", JournalWords.Form.WITH));
		assertNull(JournalWords.whoKey(LIBRARIAN, JournalWords.Form.NONE));
		assertEquals("fairtrade.journal.who.other.with", JournalWords.otherKey(JournalWords.Form.WITH));
		assertEquals("entity.mymod.villager.potter", JournalWords.professionKey("mymod:potter"));
		assertEquals(" ×3", JournalWords.times(3));
		assertEquals("", JournalWords.times(1));
		assertEquals("+3", JournalWords.signed(3));
		assertEquals("-1", JournalWords.signed(-1));
	}
}
