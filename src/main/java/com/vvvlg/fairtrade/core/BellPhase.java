package com.vvvlg.fairtrade.core;

/**
 * What a bell tells a comparator: the phase of its village's day. 1 free time, 2 work, 3 the gathering at the bell,
 * 4 sleep, 5 a day off (all of it), 6 a market day's working hours.
 */
public final class BellPhase {
	public static final int FREE_TIME = 1;
	public static final int WORK = 2;
	public static final int GATHERING = 3;
	public static final int SLEEP = 4;
	public static final int DAY_OFF = 5;
	public static final int MARKET = 6;

	private BellPhase() {
	}

	public static int signal(WorkSchedule.Slot slot, VillageCalendar.DayType day) {
		if (day == VillageCalendar.DayType.DAY_OFF) {
			return DAY_OFF;
		}

		return switch (slot) {
			case IDLE -> FREE_TIME;
			case WORK -> day == VillageCalendar.DayType.MARKET ? MARKET : WORK;
			case MEET -> GATHERING;
			case REST -> SLEEP;
		};
	}
}
