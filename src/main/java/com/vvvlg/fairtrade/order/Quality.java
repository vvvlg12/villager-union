package com.vvvlg.fairtrade.order;

import net.minecraft.ChatFormatting;

/** How a special order came out. Better than the master's own offers whichever it is. */
public enum Quality {
	/** Three enchantments, each at least half way to its highest level; half as much durability again. */
	GOOD("good", ChatFormatting.GREEN, 3),
	/** Four enchantments, one at its highest level. */
	EXCELLENT("excellent", ChatFormatting.AQUA, 4),
	/** Five enchantments, all at their highest level; twice the durability. */
	MASTERWORK("masterwork", ChatFormatting.GOLD, 5);

	/** Chances of an excellent piece and a masterwork from a villager that was never tired or gloomy over the work. */
	public static final double EXCELLENT_CHANCE = 0.30;
	public static final double MASTERWORK_CHANCE = 0.10;

	private final String name;
	private final ChatFormatting color;
	private final int enchantments;

	Quality(String name, ChatFormatting color, int enchantments) {
		this.name = name;
		this.color = color;
		this.enchantments = enchantments;
	}

	public String getName() {
		return this.name;
	}

	public ChatFormatting color() {
		return this.color;
	}

	public int enchantments() {
		return this.enchantments;
	}

	/**
	 * How the order comes out for a roll in [0, 1). A villager tired or gloomy over the work ({@code strained} 0 to 1,
	 * see {@link OrderState#strained}) makes a masterwork less often, down to none, and an excellent one down to half
	 * as often. Each flaw (a step it had no station for) takes it down a step.
	 */
	public static Quality roll(double roll, double strained, int flaws) {
		double masterwork = MASTERWORK_CHANCE * (1.0 - strained);
		double excellent = EXCELLENT_CHANCE * (1.0 - strained / 2.0);
		Quality rolled = roll < masterwork ? MASTERWORK : roll < masterwork + excellent ? EXCELLENT : GOOD;
		return values()[Math.max(0, rolled.ordinal() - flaws)];
	}
}
