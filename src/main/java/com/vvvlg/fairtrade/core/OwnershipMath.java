package com.vvvlg.fairtrade.core;

/**
 * Who may take a free village bell (save its laws while nobody keeps them) and who may break one: a village cannot be
 * taken, its trust has to be earned. A bell with no grown-up villagers is no village yet: whoever sets its laws keeps
 * them at once (the founder of a village built from nothing).
 */
public final class OwnershipMath {
	private OwnershipMath() {
	}

	/** In single player: as before (OFF), a lower step (EASY), or the server's rule (FULL). */
	public enum Solo {
		OFF,
		EASY,
		FULL
	}

	/** What stands between a player and a free bell. */
	public enum Verdict {
		ALLOWED,
		/** The village does not know the player well enough. */
		NEEDS_TRUST,
		/** The elder has to be by the bell to hand it over. */
		NEEDS_ELDER
	}

	/**
	 * The rule for one case.
	 *
	 * @param enabled        ownership.enabled: off, the old rule (anyone)
	 * @param solo           the world is single player (not published)
	 * @param soloMode       ownership.solo
	 * @param step           the step a bell with villagers asks for
	 * @param trustMin       and the trust it asks for at that step (0 for none)
	 * @param soloStep       the step EASY asks for
	 */
	public record Rule(boolean enabled, boolean solo, Solo soloMode, TrustMath.Step step, double trustMin, TrustMath.Step soloStep) {
		/** What single player asks for: nothing (OFF), the solo step (EASY), or the server's rule (FULL). */
		private boolean free() {
			return !this.enabled || this.solo && this.soloMode == Solo.OFF;
		}

		private boolean easy() {
			return this.solo && this.soloMode == Solo.EASY;
		}
	}

	/**
	 * Whether the player may take this free bell.
	 *
	 * @param adults      the grown-up villagers of the bell: none, it is no village yet
	 * @param step        the player's step with its village
	 * @param trust       the player's trust there
	 * @param hasElder    the village has an elder
	 * @param elderNear   that elder is by the bell
	 */
	public static Verdict claim(Rule rule, int adults, TrustMath.Step step, double trust, boolean hasElder, boolean elderNear) {
		if (rule.free() || adults <= 0) {
			return Verdict.ALLOWED;
		}

		if (rule.easy()) {
			return step.ordinal() >= rule.soloStep().ordinal() ? Verdict.ALLOWED : Verdict.NEEDS_TRUST;
		}

		if (step.ordinal() < rule.step().ordinal() || trust < rule.trustMin()) {
			return Verdict.NEEDS_TRUST;
		}

		// With no elder there is nobody to hand it over, and nobody to wait for.
		return !hasElder || elderNear ? Verdict.ALLOWED : Verdict.NEEDS_ELDER;
	}

	/**
	 * Whether the player may break a free bell of a village (or the block it hangs on): with the bell protection on,
	 * only from the step asked (the solo step in EASY, anyone in OFF).
	 *
	 * @param protect  ownership.protect_village_bells
	 */
	public static boolean mayBreak(Rule rule, boolean protect, int adults, TrustMath.Step step) {
		if (!protect || rule.free() || adults <= 0) {
			return true;
		}

		return step.ordinal() >= (rule.easy() ? rule.soloStep() : rule.step()).ordinal();
	}
}
