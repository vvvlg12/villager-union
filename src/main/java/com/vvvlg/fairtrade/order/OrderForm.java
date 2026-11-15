package com.vvvlg.fairtrade.order;

/**
 * A special order's form, without the world. The master's trading screen opens it to be signed (the order is placed
 * once the customer signs at the bottom); the ticket the customer gets keeps the terms and the signature, and opens the
 * same form to read at any time; handed to the master once the order is ready, it opens again with a Received line to
 * sign, and only then is the order handed over. Collected, the ticket stays with the customer, stamped DONE.
 */
public final class OrderForm {
	/** The order number shows its last digits: enough to tell two tickets apart. */
	private static final int NUMBER_DIGITS = 10000;

	private OrderForm() {
	}

	/** Where the order is. */
	public enum Stage {
		/** Being drawn up: the master named its terms, not signed yet. */
		DRAFT("draft"),
		/** Signed and the deposit paid: the master works on it. */
		WAITING("waiting"),
		/** Made, waiting for the customer to bring the ticket. */
		READY("ready"),
		/** Signed for and collected: the ticket is stamped DONE. */
		DONE("done"),
		/** The order is no more: not collected in time, or the master is gone. */
		GONE("gone"),
		/** Cancelled by the customer, the work having stood still too long: the deposit came back. */
		CANCELLED("cancelled");

		private final String key;

		Stage(String key) {
			this.key = key;
		}

		public String key() {
			return this.key;
		}

		public static Stage byKey(String key) {
			for (Stage stage : values()) {
				if (stage.key.equals(key)) {
					return stage;
				}
			}

			return WAITING;
		}
	}

	/** What the form is opened for. */
	public enum Mode {
		/** To read: the ticket in the hand. */
		READ,
		/** To sign the order, from the master's trading screen. */
		SIGN_ORDER,
		/** To sign for the order, the ticket handed to the master. */
		SIGN_RECEIPT
	}

	/** How the form opens: from the trading screen to sign the order; a ready order's ticket handed to its master to sign for it; else to read. */
	public static Mode mode(Stage stage, boolean handedToMaster) {
		if (stage == Stage.DRAFT) {
			return Mode.SIGN_ORDER;
		}

		return stage == Stage.READY && handedToMaster ? Mode.SIGN_RECEIPT : Mode.READ;
	}

	/** Whether the customer signs on the form now: the order's line while drawing it up, the Received line when collecting. */
	public static boolean signing(Stage stage, Mode mode) {
		return stage == Stage.DRAFT && mode == Mode.SIGN_ORDER || stage == Stage.READY && mode == Mode.SIGN_RECEIPT;
	}

	/** The stage once the customer has signed: placed, or collected. Signing anything else changes nothing. */
	public static Stage signed(Stage stage) {
		return switch (stage) {
			case DRAFT -> Stage.WAITING;
			case READY -> Stage.DONE;
			default -> stage;
		};
	}

	/** Whether the form has the Received line: being signed for now, or signed for. */
	public static boolean showsReceipt(Stage stage, Mode mode) {
		return stage == Stage.DONE || mode == Mode.SIGN_RECEIPT;
	}

	/** Whether the form wears the DONE stamp. */
	public static boolean stamped(Stage stage) {
		return stage == Stage.DONE;
	}

	/** Whether the customer may refuse at the top right: only an order not placed yet. */
	public static boolean refusable(Stage stage, Mode mode) {
		return stage == Stage.DRAFT && mode == Mode.SIGN_ORDER;
	}

	/**
	 * The stage of a ticket's order, its master at hand: collected (the ticket says so), gone (the master has no such
	 * order), ready or still in the works.
	 */
	public static Stage ofOrder(boolean collected, boolean exists, boolean ready) {
		if (collected) {
			return Stage.DONE;
		}

		if (!exists) {
			return Stage.GONE;
		}

		return ready ? Stage.READY : Stage.WAITING;
	}

	/** The stage of a ticket's order as the ticket last heard, its master out of reach (far away, not loaded). */
	public static Stage ofTicket(boolean collected, boolean ready) {
		return collected ? Stage.DONE : ready ? Stage.READY : Stage.WAITING;
	}

	/** Whole work days left of the work (ticks of it left, ticks of work in a day): at least one till it is done. */
	public static int daysLeft(int ticksLeft, int workDay) {
		return ticksLeft <= 0 ? 0 : Math.max(1, (int) Math.ceil(ticksLeft / (double) Math.max(1, workDay)));
	}

	/**
	 * Days left as the ticket reckons them, the master out of reach: the days of work promised less the days gone since
	 * the order, at least one (it can't know the work is done).
	 */
	public static int estimatedDaysLeft(int days, long orderedDay, long today) {
		return Math.max(1, days - (int) Math.clamp(today - orderedDay, 0L, (long) Integer.MAX_VALUE));
	}

	/** Whether the order can be handed over: ready, signed for, and the rest of the price in the customer's pocket. */
	public static boolean collects(Stage stage, boolean signed, boolean paid) {
		return stage == Stage.READY && signed && paid;
	}

	/** The order's number as the form and ticket show it: its last four digits. */
	public static String number(int id) {
		return String.format("%04d", Math.floorMod(id, NUMBER_DIGITS));
	}
}
