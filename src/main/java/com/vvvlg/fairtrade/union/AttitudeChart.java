package com.vvvlg.fairtrade.union;

import java.util.ArrayList;
import java.util.List;

/**
 * The union tablet's "attitude of the village" chart laid out, without the screen. Up is how the village feels about
 * the player: the rally threshold less the points it holds against them, so 0 is where a rally is planned and lower is
 * worse. Across, the two weeks of the journal, a day apart. Each entry of the journal is a point, joined to the one
 * before; a segment going down (worse) is drawn in red, up (better) in green. The line starts where the two weeks start,
 * runs level to the first entry (nothing happened before it), and from the last one level on to now.
 */
public final class AttitudeChart {
	/** The trend compares now with this many days back. */
	public static final int TREND_DAYS = 3;
	/** Room left under the lowest point and the rally line: a share of the range. */
	private static final double FOOTROOM = 0.15;

	private AttitudeChart() {
	}

	/** Which way things went: a segment of the line, or the trend. */
	public enum Change {
		BETTER("better"),
		WORSE("worse"),
		LEVEL("level");

		private final String key;

		Change(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}

		/** From one attitude to the next. */
		public static Change of(int from, int to) {
			return to > from ? BETTER : to < from ? WORSE : LEVEL;
		}
	}

	/**
	 * A point of the line.
	 *
	 * @param entry  the journal entry it is (its index), or -1 where the line starts, just before the first entry, or now
	 */
	public record Point(int x, int y, int attitude, int entry) {
		public boolean event() {
			return this.entry >= 0;
		}
	}

	/**
	 * The chart laid out in its box.
	 *
	 * @param low     the attitude at the bottom edge
	 * @param high    the attitude at the top edge: no grievance
	 * @param start   the game time at the left edge: the start of the first day of the two weeks
	 * @param end     the game time at the right edge: the end of today
	 * @param points  the line, left to right
	 */
	public record Layout(int left, int top, int width, int height, int low, int high, long start, long end, List<Point> points) {
		/** Where a game time is across; never outside the box. */
		public int x(long time) {
			double share = Math.clamp((time - this.start) / (double) Math.max(1L, this.end - this.start), 0.0, 1.0);
			return this.left + (int) Math.round(share * this.width);
		}

		/** Where an attitude is up; never outside the box. */
		public int y(int attitude) {
			double share = Math.clamp((attitude - this.low) / (double) Math.max(1, this.high - this.low), 0.0, 1.0);
			return this.top + this.height - (int) Math.round(share * this.height);
		}

		/** Where the start of a day is across. */
		public int dayX(long day) {
			return this.x(day * UnionJournal.DAY_TICKS);
		}

		public int bottom() {
			return this.top + this.height;
		}

		public int right() {
			return this.left + this.width;
		}

		/** The changes between the points, one for each segment, left to right. */
		public List<Change> segments() {
			List<Change> changes = new ArrayList<>();
			for (int i = 1; i < this.points.size(); i++) {
				changes.add(Change.of(this.points.get(i - 1).attitude(), this.points.get(i).attitude()));
			}

			return changes;
		}

		/** The point of the entry, if it is on the chart. */
		public int pointOf(int entry) {
			for (int i = 0; i < this.points.size(); i++) {
				if (this.points.get(i).entry() == entry) {
					return i;
				}
			}

			return -1;
		}
	}

	/**
	 * Which way an entry of the journal went: by the points it cost or forgave; for one that changed none, by what it
	 * was (a rally starting is worse, a petition signed better).
	 */
	public static Change of(UnionJournal.Entry entry) {
		if (entry.delta() != 0) {
			return entry.delta() > 0 ? Change.WORSE : Change.BETTER;
		}

		return switch (entry.kind()) {
			case RALLY_STARTED, RALLY_IGNORED, PROMISE_BROKEN, PETITION_REFUSED, BOYCOTT_STARTED -> Change.WORSE;
			case RALLY_MET, RALLY_FREED, RALLY_PAID, PROMISE_KEPT, PETITION_SIGNED, BOYCOTT_ENDED, FORGIVEN -> Change.BETTER;
			default -> Change.LEVEL;
		};
	}

	/**
	 * The marks on the vertical axis, as attitudes: the rally line (0), no grievance (the top), the grumbling line and
	 * the lowest point if it is under the rally line; each far enough from the others to read (lineHeight pixels),
	 * the first ones first. Lowest first.
	 */
	public static List<Integer> ticks(Layout chart, int murmur, int rally, int lineHeight) {
		int lowest = 0;
		for (Point point : chart.points()) {
			lowest = Math.min(lowest, point.attitude());
		}

		List<Integer> wanted = new ArrayList<>(List.of(0, chart.high(), attitude(rally, murmur)));
		if (lowest < 0) {
			wanted.add(lowest);
		}

		List<Integer> ticks = new ArrayList<>();
		for (int value : wanted) {
			if (value >= chart.low() && value <= chart.high() && ticks.stream().noneMatch(other -> Math.abs(chart.y(other) - chart.y(value)) < lineHeight)) {
				ticks.add(value);
			}
		}

		ticks.sort(Integer::compare);
		return ticks;
	}

	/** How the village feels about the player: the threshold less the points, 0 where a rally is planned. */
	public static int attitude(int rally, int points) {
		return rally - points;
	}

	/**
	 * Lays the journal (oldest first) out in the box: the two weeks up to today, now being a time of day of today, and the
	 * points held against the player now.
	 */
	public static Layout layout(List<UnionJournal.Entry> entries, int points, int rally, long today, int tick, int left, int top, int width,
		int height) {
		long start = UnionJournal.firstDay(today) * UnionJournal.DAY_TICKS;
		long end = (today + 1) * UnionJournal.DAY_TICKS;
		long now = today * UnionJournal.DAY_TICKS + Math.clamp(tick, 0, UnionJournal.DAY_TICKS - 1);

		List<int[]> line = new ArrayList<>();
		int before = attitude(rally, entries.isEmpty() ? points : entries.getFirst().before());
		line.add(new int[] {0, before, -1});
		if (!entries.isEmpty()) {
			// Level up to the first entry: a slope from the left edge would draw days of change that never were.
			line.add(new int[] {3, before, -1});
		}

		for (int i = 0; i < entries.size(); i++) {
			line.add(new int[] {1, attitude(rally, entries.get(i).after()), i});
		}

		line.add(new int[] {2, attitude(rally, points), -1});

		int high = Math.max(rally, 1);
		int lowest = 0;
		for (int[] point : line) {
			lowest = Math.min(lowest, point[1]);
			high = Math.max(high, point[1]);
		}

		int low = lowest - Math.max(1, (int) Math.ceil((high - lowest) * FOOTROOM));
		Layout box = new Layout(left, top, Math.max(1, width), Math.max(1, height), low, high, start, end, List.of());
		List<Point> placed = new ArrayList<>();
		for (int[] point : line) {
			long time = switch (point[0]) {
				case 0 -> start;
				case 2 -> Math.max(now, entries.isEmpty() ? start : entries.getLast().time());
				case 3 -> entries.getFirst().time();
				default -> entries.get(point[2]).time();
			};
			placed.add(new Point(box.x(time), box.y(point[1]), point[1], point[2]));
		}

		return new Layout(box.left(), box.top(), box.width(), box.height(), low, high, start, end, List.copyOf(placed));
	}

	/** The points held against the player at a game time, by the journal; before it, the first entry's before. */
	public static int pointsAt(List<UnionJournal.Entry> entries, long time, int now) {
		if (entries.isEmpty()) {
			return now;
		}

		int points = entries.getFirst().before();
		for (UnionJournal.Entry entry : entries) {
			if (entry.time() > time) {
				break;
			}

			points = entry.after();
		}

		return points;
	}

	/** Which way things have gone over the last {@link #TREND_DAYS} days: fewer points held against the player is better. */
	public static Change trend(List<UnionJournal.Entry> entries, int points, long today, int tick) {
		long now = today * UnionJournal.DAY_TICKS + tick;
		int then = pointsAt(entries, now - (long) TREND_DAYS * UnionJournal.DAY_TICKS, points);
		return Change.of(-then, -points);
	}

	/**
	 * The event point nearest the mouse within the radius, or -1: its index among the points. The start and now are not
	 * events; of two as near, the newer.
	 */
	public static int pointAt(List<Point> points, double mouseX, double mouseY, double radius) {
		int found = -1;
		double nearest = radius * radius;
		for (int i = 0; i < points.size(); i++) {
			Point point = points.get(i);
			double dx = point.x() + 0.5 - mouseX;
			double dy = point.y() + 0.5 - mouseY;
			double distance = dx * dx + dy * dy;
			if (point.event() && distance <= nearest) {
				found = i;
				nearest = distance;
			}
		}

		return found;
	}

	/**
	 * A speech bubble by a point.
	 *
	 * @param tipX  where its tail points: the point
	 * @param baseX where the tail leaves the bubble, on its edge nearest the point
	 */
	public record Bubble(int x, int y, int width, int height, int tipX, int tipY, int baseX, int baseY) {
		public boolean above() {
			return this.baseY == this.y + this.height;
		}
	}

	/**
	 * Where a bubble of the size goes by the point: above and to the right of it, or to the left if the right edge is in
	 * the way, or below if the top is; never outside the bounds if it fits in them.
	 */
	public static Bubble bubble(int pointX, int pointY, int width, int height, int left, int top, int right, int bottom) {
		int gap = 8;
		int x = pointX + 4;
		if (x + width > right) {
			x = pointX - 4 - width;
		}

		x = Math.max(left, Math.min(x, right - width));
		int y = pointY - gap - height;
		boolean above = y >= top;
		if (!above) {
			y = Math.min(pointY + gap, bottom - height);
		}

		int baseX = Math.clamp(pointX, x + 4, Math.max(x + 4, x + width - 5));
		int baseY = above ? y + height : y;
		return new Bubble(x, y, width, height, pointX, pointY + (above ? -2 : 2), baseX, baseY);
	}
}
