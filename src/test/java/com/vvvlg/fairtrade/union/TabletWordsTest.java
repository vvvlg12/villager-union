package com.vvvlg.fairtrade.union;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class TabletWordsTest {
	@Test
	void theVillagesMoodFollowsThePoints() {
		assertEquals(TabletWords.Mood.CALM, TabletWords.mood(0, 10, false, false, false));
		assertEquals(TabletWords.Mood.GRUMBLING_A_LITTLE, TabletWords.mood(3, 10, false, false, false));
		assertEquals(TabletWords.Mood.GRUMBLING, TabletWords.mood(4, 10, false, false, false));
		assertEquals(TabletWords.Mood.GRUMBLING, TabletWords.mood(7, 10, false, false, false));
		assertEquals(TabletWords.Mood.RALLY_SOON, TabletWords.mood(8, 10, false, false, false));
		// A rally planned, going on, a boycott: those say more than the points.
		assertEquals(TabletWords.Mood.RALLY_PLANNED, TabletWords.mood(2, 10, true, false, false));
		assertEquals(TabletWords.Mood.RALLYING, TabletWords.mood(12, 10, true, true, false));
		assertEquals(TabletWords.Mood.BOYCOTT, TabletWords.mood(12, 10, false, false, true));
	}

	@Test
	void whatIsLeftCountsOffences() {
		assertEquals(TabletWords.Left.NONE, TabletWords.left(10, 10, 3));
		assertEquals(TabletWords.Left.ONE, TabletWords.left(8, 10, 3));
		assertEquals(TabletWords.Left.FEW, TabletWords.left(3, 10, 3));
		assertEquals(TabletWords.Left.MANY, TabletWords.left(0, 10, 3));
		assertEquals(3, TabletWords.offencesLeft(3, 10, 3));
		assertEquals(0, TabletWords.offencesLeft(11, 10, 3));
		// Offences worth nothing count as one point each.
		assertEquals(10, TabletWords.offencesLeft(0, 10, 0));
	}

	@Test
	void theRallyIsNowTodayTomorrowOrInAFewDays() {
		assertEquals(TabletWords.When.NOT_PLANNED, TabletWords.when(false, false, 5L, 0L));
		assertEquals(TabletWords.When.NOW, TabletWords.when(true, true, 5L, 5L));
		assertEquals(TabletWords.When.TODAY, TabletWords.when(true, false, 5L, 5L));
		assertEquals(TabletWords.When.TOMORROW, TabletWords.when(true, false, 5L, 6L));
		assertEquals(TabletWords.When.FEW_DAYS, TabletWords.when(true, false, 5L, 8L));
	}

	@Test
	void tirednessInWords() {
		assertEquals(TabletWords.Tiredness.FRESH, TabletWords.tiredness(0.0, 60.0, 90.0, false));
		assertEquals(TabletWords.Tiredness.FRESH, TabletWords.tiredness(29.0, 60.0, 90.0, false));
		assertEquals(TabletWords.Tiredness.A_LITTLE_TIRED, TabletWords.tiredness(30.0, 60.0, 90.0, false));
		assertEquals(TabletWords.Tiredness.TIRED, TabletWords.tiredness(60.0, 60.0, 90.0, false));
		assertEquals(TabletWords.Tiredness.VERY_TIRED, TabletWords.tiredness(95.0, 60.0, 90.0, false));
		assertEquals(TabletWords.Tiredness.SICK, TabletWords.tiredness(0.0, 60.0, 90.0, true));
		assertEquals(50, TabletWords.fatiguePercent(45.0, 90.0));
		assertEquals(0, TabletWords.fatiguePercent(-5.0, 90.0));
	}

	@Test
	void boycottDays() {
		assertEquals(TabletWords.Days.TODAY, TabletWords.days(1L));
		assertEquals(TabletWords.Days.TOMORROW, TabletWords.days(2L));
		assertEquals(TabletWords.Days.FEW, TabletWords.days(4L));
	}
}
