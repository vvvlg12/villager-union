package com.vvvlg.fairtrade.config;

import com.vvvlg.fairtrade.core.CombineMode;
import com.vvvlg.fairtrade.core.PricingSettings;
import com.vvvlg.fairtrade.core.VehicleBehavior;

/**
 * Contents of config/fairtrade.json. Field names are written in snake_case by {@link ConfigManager}.
 * Missing fields keep the defaults below, so older files keep working after updates.
 */
public final class FairTradeConfig {
	public boolean enabled = true;
	public boolean debugLogging = false;
	/** Language of server-side texts shown to players who don't have the mod installed. */
	public String serverLanguage = "en_us";
	public Pricing pricing = new Pricing();
	public Detection detection = new Detection();
	public Commands commands = new Commands();

	public static final class Pricing {
		public CombineMode combineMode = CombineMode.MAX;
		public double multiplyCap = 3.0;
		public VehicleBehavior inVehicleBehavior = VehicleBehavior.REFUSE;
		public Multipliers multipliers = new Multipliers();
		public TierBonus tierBonus = new TierBonus();
		public boolean affectWanderingTrader = false;
	}

	public static final class Multipliers {
		public double inVehicle = 3.0;
		public double confined = 2.0;
		public double noShop = 1.5;
		public double offHours = 1.5;
		public double away = 1.25;
	}

	public static final class TierBonus {
		public double tier1 = 1.0;
		public double tier2 = 0.95;
		public double tier3 = 0.9;
	}

	public static final class Detection {
		/** Max distance from the villager to its job site to count as "at the shop". */
		public double atShopRadius = 4.0;
		/** Fewer reachable standing cells than this means the villager is confined. */
		public int minFreeArea = 6;
		/** Upper bound of cells the confinement flood fill may examine. */
		public int floodFillLimit = 64;
		public int cacheTtlSeconds = 30;
	}

	public static final class Commands {
		public boolean inspectForEveryone = true;
	}

	public PricingSettings pricingSettings() {
		Multipliers m = this.pricing.multipliers;
		TierBonus t = this.pricing.tierBonus;
		return new PricingSettings(
			m.inVehicle, m.confined, m.noShop, m.offHours, m.away,
			t.tier1, t.tier2, t.tier3,
			this.pricing.combineMode, this.pricing.multiplyCap, this.pricing.inVehicleBehavior
		);
	}

	/** Replaces nulls and out-of-range values with safe ones. */
	void sanitize() {
		if (this.serverLanguage == null || this.serverLanguage.isBlank()) {
			this.serverLanguage = "en_us";
		}

		if (this.pricing == null) {
			this.pricing = new Pricing();
		}

		if (this.detection == null) {
			this.detection = new Detection();
		}

		if (this.commands == null) {
			this.commands = new Commands();
		}

		Pricing p = this.pricing;
		if (p.combineMode == null) {
			p.combineMode = CombineMode.MAX;
		}

		if (p.inVehicleBehavior == null) {
			p.inVehicleBehavior = VehicleBehavior.REFUSE;
		}

		if (p.multipliers == null) {
			p.multipliers = new Multipliers();
		}

		if (p.tierBonus == null) {
			p.tierBonus = new TierBonus();
		}

		p.multiplyCap = clamp(p.multiplyCap, 1.0, 64.0);
		Multipliers m = p.multipliers;
		m.inVehicle = clamp(m.inVehicle, 0.01, 64.0);
		m.confined = clamp(m.confined, 0.01, 64.0);
		m.noShop = clamp(m.noShop, 0.01, 64.0);
		m.offHours = clamp(m.offHours, 0.01, 64.0);
		m.away = clamp(m.away, 0.01, 64.0);
		TierBonus t = p.tierBonus;
		t.tier1 = clamp(t.tier1, 0.01, 64.0);
		t.tier2 = clamp(t.tier2, 0.01, 64.0);
		t.tier3 = clamp(t.tier3, 0.01, 64.0);

		Detection d = this.detection;
		d.atShopRadius = clamp(d.atShopRadius, 1.0, 32.0);
		d.minFreeArea = Math.clamp(d.minFreeArea, 1, 64);
		d.floodFillLimit = Math.clamp(d.floodFillLimit, d.minFreeArea, 512);
		d.cacheTtlSeconds = Math.clamp(d.cacheTtlSeconds, 0, 3600);
	}

	private static double clamp(double value, double min, double max) {
		return Double.isFinite(value) ? Math.clamp(value, min, max) : min;
	}
}
