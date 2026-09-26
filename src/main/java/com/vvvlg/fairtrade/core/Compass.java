package com.vvvlg.fairtrade.core;

/** Eight-point compass direction from one position to another, in Minecraft axes (north is -Z, east is +X). */
public enum Compass {
	NORTH("n"),
	NORTH_EAST("ne"),
	EAST("e"),
	SOUTH_EAST("se"),
	SOUTH("s"),
	SOUTH_WEST("sw"),
	WEST("w"),
	NORTH_WEST("nw");

	private final String key;

	Compass(String key) {
		this.key = key;
	}

	/** Short name for translation keys: n, ne, e, ... */
	public String key() {
		return this.key;
	}

	/**
	 * @param dx target x minus origin x
	 * @param dz target z minus origin z
	 */
	public static Compass of(double dx, double dz) {
		// Clockwise angle from north: north (-Z) is 0 degrees, east (+X) is 90.
		double degrees = Math.toDegrees(Math.atan2(dx, -dz));
		int sector = (int) Math.floorMod(Math.round(degrees / 45.0), 8L);
		return values()[sector];
	}
}
