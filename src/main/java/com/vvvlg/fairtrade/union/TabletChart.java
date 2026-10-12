package com.vvvlg.fairtrade.union;

import java.util.ArrayList;
import java.util.List;

/**
 * The union tablet's chart laid out, without the screen: a week of points as a line over a box, with the levels from
 * which the villagers grumble and rally. The scale leaves room over the rally line, or over the highest day if that is
 * higher, so the lines never touch the top.
 *
 * @param left    the box's left edge (the vertical axis)
 * @param top     its top edge
 * @param width   its width: the first day is at left, today at left + width
 * @param height  its height: 0 points at top + height
 * @param scale   the points at the top edge
 */
public record TabletChart(int left, int top, int width, int height, int scale) {
	/** Room left over the highest line: a fifth more. */
	private static final double HEADROOM = 1.2;

	/** Lays the chart out in the box for these days (oldest first) and the two levels. */
	public static TabletChart of(List<Integer> days, int murmur, int rally, int left, int top, int width, int height) {
		int highest = Math.max(1, Math.max(rally, murmur));
		for (int points : days) {
			highest = Math.max(highest, points);
		}

		return new TabletChart(left, top, Math.max(1, width), Math.max(1, height), Math.max(1, (int) Math.ceil(highest * HEADROOM)));
	}

	/** Where the day at the index (of count) is across. */
	public int x(int index, int count) {
		return count <= 1 ? this.left + this.width : this.left + (int) Math.round(index * (double) this.width / (count - 1));
	}

	/** Where the points are up: 0 on the bottom edge, the scale on the top one; never outside the box. */
	public int y(int points) {
		double share = Math.clamp(points / (double) this.scale, 0.0, 1.0);
		return this.top + this.height - (int) Math.round(share * this.height);
	}

	public int bottom() {
		return this.top + this.height;
	}

	/** The days' points as the chart's points, oldest first: {x, y} each. */
	public List<int[]> points(List<Integer> days) {
		List<int[]> points = new ArrayList<>(days.size());
		for (int i = 0; i < days.size(); i++) {
			points.add(new int[] {this.x(i, days.size()), this.y(days.get(i))});
		}

		return points;
	}

	/**
	 * The numbers on the vertical axis (creative): 0, the two levels and the highest day if it is over them, each
	 * once and far enough from the others to read (lineHeight pixels), the higher ones first to give way.
	 */
	public List<Integer> ticks(List<Integer> days, int murmur, int rally, int lineHeight) {
		int highest = 0;
		for (int points : days) {
			highest = Math.max(highest, points);
		}

		List<Integer> wanted = new ArrayList<>(List.of(0, rally, murmur));
		if (highest > rally) {
			wanted.add(1, highest);
		}

		List<Integer> ticks = new ArrayList<>();
		for (int value : wanted) {
			boolean clear = value >= 0 && value <= this.scale && ticks.stream().noneMatch(other -> Math.abs(this.y(other) - this.y(value)) < lineHeight);
			if (clear) {
				ticks.add(value);
			}
		}

		ticks.sort(Integer::compare);
		return ticks;
	}
}
