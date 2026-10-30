package com.vvvlg.fairtrade.content;

import java.util.Locale;

import net.minecraft.util.StringRepresentable;

/** The look of a showcase: the trade of the shop it stands at, or a plain counter without one. */
public enum ShowcaseTrade implements StringRepresentable {
	NONE,
	ARMORER,
	BUTCHER,
	CARTOGRAPHER,
	CLERIC,
	FARMER,
	FISHERMAN,
	FLETCHER,
	LEATHERWORKER,
	LIBRARIAN,
	MASON,
	SHEPHERD,
	TOOLSMITH,
	WEAPONSMITH;

	private final String name = this.name().toLowerCase(Locale.ROOT);

	@Override
	public String getSerializedName() {
		return this.name;
	}

	/** The look for a profession's id path (minecraft:librarian: "librarian"); a trade of another mod: the plain one. */
	public static ShowcaseTrade of(String profession) {
		for (ShowcaseTrade trade : values()) {
			if (trade.name.equals(profession)) {
				return trade;
			}
		}

		return NONE;
	}

	/**
	 * Height of the surface the goods stand on, in sixteenths of a block: the counter's top, or the shelf inside a
	 * glass case.
	 */
	public int surface() {
		return switch (this) {
			case LIBRARIAN, CLERIC -> 8;
			case BUTCHER -> 13;
			case FISHERMAN -> 12;
			case FARMER -> 10;
			case ARMORER, TOOLSMITH, WEAPONSMITH -> 11;
			default -> 14;
		};
	}
}
