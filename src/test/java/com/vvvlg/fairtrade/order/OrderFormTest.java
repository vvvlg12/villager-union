package com.vvvlg.fairtrade.order;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.vvvlg.fairtrade.order.OrderForm.Mode;
import com.vvvlg.fairtrade.order.OrderForm.Stage;

import org.junit.jupiter.api.Test;

class OrderFormTest {
	@Test
	void theFormGoesFromDraftToDone() {
		// Drawn up on the trading screen: signed, it is placed.
		assertEquals(Mode.SIGN_ORDER, OrderForm.mode(Stage.DRAFT, false));
		assertTrue(OrderForm.signing(Stage.DRAFT, Mode.SIGN_ORDER));
		assertEquals(Stage.WAITING, OrderForm.signed(Stage.DRAFT));
		// The ticket in the hand: only to read, whatever the stage.
		for (Stage stage : new Stage[] {Stage.WAITING, Stage.READY, Stage.DONE, Stage.GONE}) {
			assertEquals(Mode.READ, OrderForm.mode(stage, false));
			assertFalse(OrderForm.signing(stage, Mode.READ));
		}

		// Handed to the master while in the works, it is still only to read; ready, there is the Received line to sign.
		assertEquals(Mode.READ, OrderForm.mode(Stage.WAITING, true));
		assertEquals(Mode.SIGN_RECEIPT, OrderForm.mode(Stage.READY, true));
		assertTrue(OrderForm.signing(Stage.READY, Mode.SIGN_RECEIPT));
		assertEquals(Stage.DONE, OrderForm.signed(Stage.READY));
		// Collected: nothing more to sign, and signing changes nothing.
		assertEquals(Mode.READ, OrderForm.mode(Stage.DONE, true));
		assertFalse(OrderForm.signing(Stage.DONE, Mode.SIGN_RECEIPT));
		assertEquals(Stage.DONE, OrderForm.signed(Stage.DONE));
		assertEquals(Stage.WAITING, OrderForm.signed(Stage.WAITING));
	}

	@Test
	void theReceivedLineAndTheStamp() {
		assertFalse(OrderForm.showsReceipt(Stage.DRAFT, Mode.SIGN_ORDER));
		assertFalse(OrderForm.showsReceipt(Stage.READY, Mode.READ));
		assertTrue(OrderForm.showsReceipt(Stage.READY, Mode.SIGN_RECEIPT));
		assertTrue(OrderForm.showsReceipt(Stage.DONE, Mode.READ));
		assertTrue(OrderForm.stamped(Stage.DONE));
		assertFalse(OrderForm.stamped(Stage.READY));
		// Refused only while drawn up: a placed order stands.
		assertTrue(OrderForm.refusable(Stage.DRAFT, Mode.SIGN_ORDER));
		assertFalse(OrderForm.refusable(Stage.READY, Mode.SIGN_RECEIPT));
		assertFalse(OrderForm.refusable(Stage.WAITING, Mode.READ));
	}

	@Test
	void noSignatureNoCollection() {
		assertTrue(OrderForm.collects(Stage.READY, true, true));
		assertFalse(OrderForm.collects(Stage.READY, false, true));
		assertFalse(OrderForm.collects(Stage.READY, true, false));
		assertFalse(OrderForm.collects(Stage.WAITING, true, true));
		assertFalse(OrderForm.collects(Stage.DONE, true, true));
	}

	@Test
	void theTicketsStageFromTheMasterOrFromItself() {
		assertEquals(Stage.DONE, OrderForm.ofOrder(true, false, false));
		assertEquals(Stage.GONE, OrderForm.ofOrder(false, false, false));
		assertEquals(Stage.WAITING, OrderForm.ofOrder(false, true, false));
		assertEquals(Stage.READY, OrderForm.ofOrder(false, true, true));
		// The master far away: as the ticket last heard.
		assertEquals(Stage.WAITING, OrderForm.ofTicket(false, false));
		assertEquals(Stage.READY, OrderForm.ofTicket(false, true));
		assertEquals(Stage.DONE, OrderForm.ofTicket(true, false));
		for (Stage stage : Stage.values()) {
			assertEquals(stage, Stage.byKey(stage.key()));
		}

		// An old ticket without a stage reads as in the works.
		assertEquals(Stage.WAITING, Stage.byKey(""));
	}

	@Test
	void daysLeft() {
		assertEquals(0, OrderForm.daysLeft(0, 7000));
		assertEquals(1, OrderForm.daysLeft(1, 7000));
		assertEquals(1, OrderForm.daysLeft(7000, 7000));
		assertEquals(2, OrderForm.daysLeft(7001, 7000));
		// Reckoned by the ticket: the days promised less the days gone, never done by its reckoning.
		assertEquals(3, OrderForm.estimatedDaysLeft(3, 10, 10));
		assertEquals(2, OrderForm.estimatedDaysLeft(3, 10, 11));
		assertEquals(1, OrderForm.estimatedDaysLeft(3, 10, 40));
		// A clock turned back doesn't add days.
		assertEquals(3, OrderForm.estimatedDaysLeft(3, 10, 5));
	}

	@Test
	void theNumberShowsItsLastDigits() {
		assertEquals("0042", OrderForm.number(42));
		assertEquals("4567", OrderForm.number(1234567));
		assertEquals("0000", OrderForm.number(0));
		assertEquals(4, OrderForm.number(-17).length());
	}
}
