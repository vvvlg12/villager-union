package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

/** The union tablet's chalk board without the screen: the week's history, the chalk, the chart and the timing. */
class ChalkboardTest {
	// ---- The history: a ring of seven days ---------------------------------------------------------------------------

	@Test
	void theHistoryKeepsTheLastSevenDays() {
		GrievanceHistory history = GrievanceHistory.EMPTY;
		for (int day = 1; day <= 10; day++) {
			history = history.record(day, day * 2);
		}

		assertEquals(10L, history.lastDay());
		assertEquals(List.of(8, 10, 12, 14, 16, 18, 20), history.oldestFirst());
		assertEquals(20, history.at(10L));
		assertEquals(8, history.at(4L));
		// Before the week: nothing; after the newest day: as it was.
		assertEquals(0, history.at(3L));
		assertEquals(20, history.at(12L));
	}

	@Test
	void daysMissedKeepTheLastPoints() {
		GrievanceHistory history = GrievanceHistory.EMPTY.record(5L, 9).record(8L, 3);
		assertEquals(List.of(0, 0, 0, 9, 9, 9, 3), history.oldestFirst());
		// A gap longer than the week fills it all.
		GrievanceHistory later = history.record(30L, 1);
		assertEquals(List.of(3, 3, 3, 3, 3, 3, 1), later.oldestFirst());
	}

	@Test
	void aDayKeptIsOverwrittenAnOlderOneLeftOut() {
		GrievanceHistory history = GrievanceHistory.EMPTY.record(5L, 9).record(6L, 4);
		assertEquals(List.of(0, 0, 0, 0, 0, 7, 4), history.record(5L, 7).oldestFirst());
		assertEquals(history, history.record(-3L, 50));
	}

	@Test
	void theWeekEndsWithTodaysPointsNow() {
		GrievanceHistory history = GrievanceHistory.EMPTY.record(10L, 6).record(11L, 5);
		assertEquals(List.of(0, 0, 0, 0, 6, 5, 12), history.week(12L, 12));
		assertEquals(List.of(0, 0, 0, 0, 0, 0, 0), GrievanceHistory.EMPTY.week(12L, 0));
	}

	@Test
	void theHistoryIsReadBackAsSaved() {
		GrievanceHistory history = GrievanceHistory.EMPTY.record(3L, 1).record(4L, 2).record(9L, 5);
		assertEquals(history, GrievanceHistory.of(history.lastDay(), history.oldestFirst()));
		// More than a week saved keeps the newest days.
		assertEquals(List.of(2, 3, 4, 5, 6, 7, 8), GrievanceHistory.of(20L, List.of(1, 2, 3, 4, 5, 6, 7, 8)).oldestFirst());
		assertEquals(GrievanceHistory.EMPTY, GrievanceHistory.of(-1L, List.of(4)));
		assertTrue(GrievanceHistory.EMPTY.allZero());
		assertFalse(history.allZero());
	}

	// ---- The chalk -------------------------------------------------------------------------------------------------

	@Test
	void theWobbleIsSmoothAndStaysTheSame() {
		double last = ChalkMath.wobble(42L, 0.0, ChalkMath.WOBBLE_PERIOD);
		for (double along = 0.25; along < 200.0; along += 0.25) {
			double now = ChalkMath.wobble(42L, along, ChalkMath.WOBBLE_PERIOD);
			assertTrue(Math.abs(now) <= 1.0, "out of range at " + along);
			// Smoothed: a quarter pixel on never jumps far.
			assertTrue(Math.abs(now - last) < 0.2, "a jump at " + along + ": " + last + " to " + now);
			last = now;
		}

		assertEquals(ChalkMath.wobble(7L, 33.3, 9.0), ChalkMath.wobble(7L, 33.3, 9.0));
		// At the knots it is the knot's own random offset.
		assertEquals(ChalkMath.noise(7L, 3L), ChalkMath.wobble(7L, 27.0, 9.0), 1.0E-12);
	}

	@Test
	void aStrokeIsALineMovedALittleWithItsEndsInPlace() {
		List<int[]> line = ChalkMath.line(0, 0, 10, 4);
		assertArrayEquals(new int[] {0, 0}, line.getFirst());
		assertArrayEquals(new int[] {10, 4}, line.getLast());
		assertEquals(11, line.size());
		List<int[]> stroke = ChalkMath.stroke(99L, 0, 0, 40, 0, 2.0);
		assertEquals(41, stroke.size());
		assertArrayEquals(new int[] {0, 0}, stroke.getFirst());
		assertArrayEquals(new int[] {40, 0}, stroke.getLast());
		boolean moved = false;
		for (int i = 0; i < stroke.size(); i++) {
			assertEquals(i, stroke.get(i)[0]);
			assertTrue(Math.abs(stroke.get(i)[1]) <= 2);
			moved |= stroke.get(i)[1] != 0;
		}

		assertTrue(moved, "a hand drawn line came out ruler straight");
		// The same seed, the same stroke: the picture doesn't shiver.
		List<int[]> again = ChalkMath.stroke(99L, 0, 0, 40, 0, 2.0);
		for (int i = 0; i < stroke.size(); i++) {
			assertArrayEquals(stroke.get(i), again.get(i));
		}
	}

	@Test
	void chalkCoversUnevenly() {
		int gaps = 0;
		int min = 0xFF;
		for (int i = 0; i < 2000; i++) {
			int alpha = ChalkMath.alpha(5L, i);
			if (alpha == 0) {
				gaps++;
			} else {
				assertTrue(alpha >= 0x90 && alpha <= 0xFF);
				min = Math.min(min, alpha);
			}
		}

		assertTrue(gaps > 50 && gaps < 300, "gaps: " + gaps);
		assertTrue(min < 0xA0, "the chalk is even");
		assertEquals(0x80FFFFFF, ChalkMath.argb(0xFFFFFF, 0x80));
	}

	@Test
	void wordsComeLetterByLetterAndDashesAlternate() {
		assertEquals(0, ChalkMath.shown(10, 0.0));
		assertEquals(1, ChalkMath.shown(10, 0.01));
		assertEquals(5, ChalkMath.shown(10, 0.5));
		assertEquals(10, ChalkMath.shown(10, 1.0));
		assertTrue(ChalkMath.dash(0, 3));
		assertTrue(ChalkMath.dash(2, 3));
		assertFalse(ChalkMath.dash(3, 3));
		assertTrue(ChalkMath.dash(6, 3));
	}

	@Test
	void notesAreWrappedAndCutToTheBoard() {
		// Six pixels a letter.
		java.util.function.ToIntFunction<String> measure = text -> text.length() * 6;
		assertEquals(List.of("one two", "three"), ChalkMath.wrap("one two three", 42, measure));
		assertEquals(List.of("one two three"), ChalkMath.wrap("  one   two three ", 100, measure));
		assertEquals(List.of("a", "longwo..", "b"), ChalkMath.wrap("a longwordhere b", 48, measure));
		assertEquals("abc", ChalkMath.fit("abc", 18, measure));
		assertEquals("ab..", ChalkMath.fit("abcdef", 24, measure));
		assertEquals("", ChalkMath.fit("abcdef", 6, measure));
		assertEquals(List.of(), ChalkMath.wrap("   ", 40, measure));
	}

	// ---- The chart ---------------------------------------------------------------------------------------------------

	@Test
	void theChartLeavesRoomOverTheRallyLine() {
		List<Integer> week = List.of(0, 2, 4, 6, 5, 3, 1);
		TabletChart chart = TabletChart.of(week, 4, 10, 20, 30, 120, 60);
		assertEquals(12, chart.scale());
		assertEquals(90, chart.y(0));
		assertEquals(40, chart.y(10));
		assertEquals(20, chart.x(0, 7));
		assertEquals(140, chart.x(6, 7));
		assertEquals(80, chart.x(3, 7));
		List<int[]> points = chart.points(week);
		assertArrayEquals(new int[] {40, 80}, points.get(1));
		// A day over the rally line raises the scale; a point never leaves the box.
		TabletChart high = TabletChart.of(List.of(0, 30), 4, 10, 0, 0, 100, 100);
		assertEquals(36, high.scale());
		assertEquals(0, high.y(1000));
	}

	@Test
	void theAxisNumbersDontCrowd() {
		List<Integer> week = List.of(0, 1, 2, 3, 4, 5, 6);
		TabletChart chart = TabletChart.of(week, 4, 10, 0, 0, 100, 120);
		assertEquals(List.of(0, 4, 10), chart.ticks(week, 4, 10, 9));
		// The highest day over the rally line gets its number; one too close to another doesn't.
		List<Integer> high = List.of(0, 0, 0, 0, 0, 0, 20);
		assertEquals(List.of(0, 4, 10, 20), TabletChart.of(high, 4, 10, 0, 0, 100, 120).ticks(high, 4, 10, 9));
		assertEquals(List.of(0, 10), TabletChart.of(week, 9, 10, 0, 0, 100, 60).ticks(week, 9, 10, 9));
	}

	// ---- The timing ----------------------------------------------------------------------------------------------

	@Test
	void theBoardSlidesInEasingOut() {
		assertEquals(200, ChalkSchedule.slideOffset(0.0, 200));
		assertEquals(0, ChalkSchedule.slideOffset(ChalkSchedule.SLIDE_MS, 200));
		assertEquals(0, ChalkSchedule.slideOffset(5000.0, 200));
		// Most of the way in the first half: it slows down at the end.
		assertTrue(ChalkSchedule.slideOffset(ChalkSchedule.SLIDE_MS / 2, 200) < 50);
		assertEquals(0.0, ChalkSchedule.drawTime(100.0));
		assertEquals(200.0, ChalkSchedule.drawTime(ChalkSchedule.SLIDE_MS + 200.0));
	}

	@Test
	void marksAreDrawnOneAfterAnotherByLength() {
		ChalkSchedule schedule = new ChalkSchedule(List.of(100, 50, 50));
		assertEquals(0.0, schedule.progress(0, 0.0));
		assertEquals(0.5, schedule.progress(0, ChalkSchedule.DRAW_MS * 0.25), 1.0E-9);
		assertEquals(1.0, schedule.progress(0, ChalkSchedule.DRAW_MS * 0.5), 1.0E-9);
		assertEquals(0.0, schedule.progress(1, ChalkSchedule.DRAW_MS * 0.5), 1.0E-9);
		assertEquals(0.5, schedule.progress(2, ChalkSchedule.DRAW_MS * 0.875), 1.0E-9);
		assertEquals(1.0, schedule.progress(2, ChalkSchedule.DRAW_MS));
		assertTrue(ChalkSchedule.drawn(ChalkSchedule.DRAW_MS));
		assertFalse(ChalkSchedule.drawn(ChalkSchedule.DRAW_MS - 1.0));
	}

	@Test
	void theScratchIsHeardNowAndThen() {
		assertTrue(ChalkSchedule.soundDue(Double.NEGATIVE_INFINITY, 10.0));
		assertFalse(ChalkSchedule.soundDue(10.0, 100.0));
		assertTrue(ChalkSchedule.soundDue(10.0, 10.0 + ChalkSchedule.SOUND_MS));
		// Not before the drawing, nor after it.
		assertFalse(ChalkSchedule.soundDue(Double.NEGATIVE_INFINITY, 0.0));
		assertFalse(ChalkSchedule.soundDue(Double.NEGATIVE_INFINITY, ChalkSchedule.DRAW_MS));
	}

	@Test
	void theGrumblingLineIsAThirdOfTheWay() {
		assertEquals(4, TabletWords.murmurAt(10));
		assertEquals(1, TabletWords.murmurAt(1));
		assertEquals(TabletWords.Mood.GRUMBLING, TabletWords.mood(TabletWords.murmurAt(10), 10, false, false, false));
		assertEquals(TabletWords.Mood.GRUMBLING_A_LITTLE, TabletWords.mood(TabletWords.murmurAt(10) - 1, 10, false, false, false));
		assertEquals(TabletWords.Amount.A_LOT, TabletWords.amount(5, 10));
		assertEquals(TabletWords.Amount.A_LITTLE, TabletWords.amount(4, 10));
	}
}
