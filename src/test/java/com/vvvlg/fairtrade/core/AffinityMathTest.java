package com.vvvlg.fairtrade.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.core.AffinityMath.Band;
import com.vvvlg.fairtrade.core.AffinityMath.Bond;
import com.vvvlg.fairtrade.core.AffinityMath.Conditions;
import com.vvvlg.fairtrade.core.AffinityMath.Source;

import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

class AffinityMathTest {
	/**
	 * A trade 1, a tip 1.5, an order 8, half off the shop, 6 a day, 100 in all; friendly from 20, a friend from 50, close
	 * from 80; cooling by 1 a day after 5 quiet days; 6% off at the cap.
	 */
	private static final AffinityMath MATH = new AffinityMath(1.0, 1.5, 8.0, 0.5, 6.0, 100.0, 20.0, 50.0, 80.0, 5, 1.0, 6.0);

	@Test
	void aTradeAndATipWarmTheVillager() {
		Bond traded = MATH.gain(Bond.NONE, 10, Source.TRADE, Conditions.DECENT);
		assertEquals(1.0, traded.points());
		assertEquals(10, traded.day());
		Bond tipped = MATH.gain(traded, 10, Source.TIP, Conditions.DECENT);
		assertEquals(2.5, tipped.points());
		assertEquals(2.5, tipped.gainedOn(10));
	}

	@Test
	void aDayBringsOnlySoMuch() {
		Bond bond = Bond.NONE;
		for (int i = 0; i < 20; i++) {
			bond = MATH.gain(bond, 10, Source.TRADE, Conditions.DECENT);
		}

		assertEquals(6.0, bond.points());
		// The last gain of a day is cut to what the cap leaves.
		Bond almost = new Bond(5.5, 10, 5.5);
		assertEquals(6.0, MATH.gain(almost, 10, Source.TIP, Conditions.DECENT).points());
		// At the cap nothing changes, and the same bond comes back.
		assertSame(bond, MATH.gain(bond, 10, Source.TRADE, Conditions.DECENT));
	}

	@Test
	void aNewDayStartsTheDailyCapAgain() {
		Bond full = new Bond(6.0, 10, 6.0);
		Bond next = MATH.gain(full, 11, Source.TRADE, Conditions.DECENT);
		assertEquals(7.0, next.points());
		assertEquals(1.0, next.gainedOn(11));
		assertEquals(0.0, next.gainedOn(12));
	}

	@Test
	void aBondNeverPassesTheCap() {
		Bond high = new Bond(99.5, 3, 0.0);
		assertEquals(100.0, MATH.gain(high, 4, Source.TRADE, Conditions.DECENT).points());
		assertEquals(100.0, MATH.gain(high, 4, Source.ORDER, Conditions.DECENT).points());
		Bond top = new Bond(100.0, 3, 0.0);
		assertSame(top, MATH.gain(top, 4, Source.TIP, Conditions.DECENT));
	}

	@Test
	void aMistreatedVillagerWarmsToNobody() {
		for (Source source : Source.values()) {
			assertSame(Bond.NONE, MATH.gain(Bond.NONE, 10, source, Conditions.MISTREATED));
		}
	}

	@Test
	void awayFromItsShopItWarmsHalfAsFast() {
		assertEquals(0.5, MATH.gain(Bond.NONE, 10, Source.TRADE, Conditions.OFF_SHOP).points());
		assertEquals(0.75, MATH.gain(Bond.NONE, 10, Source.TIP, Conditions.OFF_SHOP).points());
	}

	@Test
	void anOrderIsNotHeldByTheDailyCap() {
		Bond full = new Bond(6.0, 10, 6.0);
		Bond ordered = MATH.gain(full, 10, Source.ORDER, Conditions.DECENT);
		assertEquals(14.0, ordered.points());
		// And it takes nothing from the day's room for trades.
		assertEquals(6.0, ordered.gainedOn(10));
		Bond fresh = MATH.gain(Bond.NONE, 10, Source.ORDER, Conditions.DECENT);
		assertEquals(8.0, fresh.points());
		assertEquals(9.0, MATH.gain(fresh, 10, Source.TRADE, Conditions.DECENT).points());
	}

	@Test
	void bandsFollowThePoints() {
		assertEquals(Band.STRANGER, MATH.band(0.0));
		assertEquals(Band.KNOWN, MATH.band(0.5));
		assertEquals(Band.KNOWN, MATH.band(19.9));
		assertEquals(Band.FRIENDLY, MATH.band(20.0));
		assertEquals(Band.FRIEND, MATH.band(50.0));
		assertEquals(Band.CLOSE, MATH.band(80.0));
		assertEquals(Band.CLOSE, MATH.band(100.0));
	}

	@Test
	void aBondOfNothingIsNotKept() {
		Map<String, Bond> bonds = AffinityMath.with(Map.of("a", new Bond(3.0, 1, 1.0)), "b", new Bond(2.0, 1, 2.0));
		assertEquals(2, bonds.size());
		bonds = AffinityMath.with(bonds, "a", Bond.NONE);
		assertFalse(bonds.containsKey("a"));
		assertTrue(bonds.containsKey("b"));
	}

	@Test
	void theWeakestBondMakesRoomForANewOne() {
		Map<Integer, Bond> bonds = new HashMap<>();
		for (int i = 0; i < AffinityMath.MAX_PLAYERS; i++) {
			bonds.put(i, new Bond(10.0 + i, 1, 0.0));
		}

		// The newcomer is the weakest of all, and still it is the old weakest that goes.
		Map<Integer, Bond> result = AffinityMath.with(bonds, 1000, new Bond(1.0, 2, 1.0));
		assertEquals(AffinityMath.MAX_PLAYERS, result.size());
		assertTrue(result.containsKey(1000));
		assertFalse(result.containsKey(0));
		assertTrue(result.containsKey(1));
	}

	@Test
	void aBondIsSavedWithItsFormatAndReadBack() {
		Bond bond = new Bond(12.5, 40, 3.0);
		JsonElement json = Bond.CODEC.encodeStart(JsonOps.INSTANCE, bond).getOrThrow();
		assertEquals(DataFormat.VERSION, json.getAsJsonObject().get("format").getAsInt());
		assertEquals(bond, Bond.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		// Data with nothing in it reads as no bond at all.
		assertEquals(Bond.NONE, Bond.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow());
		// A bond that cooled keeps the best it had and the day it is counted from.
		Bond cooled = new Bond(50.0, 40, 3.0, 90.0, 47);
		assertEquals(cooled, Bond.CODEC.parse(JsonOps.INSTANCE, Bond.CODEC.encodeStart(JsonOps.INSTANCE, cooled).getOrThrow()).getOrThrow());
		// One saved before cooling existed: the best it had is what it has, counted from its last gain.
		JsonObject old = new JsonObject();
		old.addProperty("points", 30.0);
		old.addProperty("day", 12);
		old.addProperty("today", 2.0);
		assertEquals(new Bond(30.0, 12, 2.0, 30.0, 12), Bond.CODEC.parse(JsonOps.INSTANCE, old).getOrThrow());
	}

	@Test
	void aBondLeftAloneCools() {
		Bond bond = new Bond(30.0, 10, 1.0);
		// Five quiet days change nothing.
		assertSame(bond, MATH.cooled(bond, 10));
		assertSame(bond, MATH.cooled(bond, 15));
		// From the sixth on, a point a day.
		assertEquals(29.0, MATH.cooled(bond, 16).points());
		assertEquals(25.0, MATH.cooled(bond, 20).points());
		// Working it out twice the same day, or in two steps, gives the same.
		Bond once = MATH.cooled(bond, 18);
		assertSame(once, MATH.cooled(once, 18));
		assertEquals(MATH.cooled(bond, 25).points(), MATH.cooled(once, 25).points());
		// The best it ever was is remembered.
		assertEquals(30.0, MATH.cooled(bond, 25).peak());
	}

	@Test
	void aBondNeverCoolsBelowItsFloor() {
		// A close friend stays a friend, a friend stays friendly, a friendly one keeps half, a known face is forgotten.
		assertEquals(50.0, MATH.cooled(new Bond(85.0, 0, 0.0), 1000).points());
		assertEquals(20.0, MATH.cooled(new Bond(60.0, 0, 0.0), 1000).points());
		assertEquals(10.0, MATH.cooled(new Bond(25.0, 0, 0.0), 1000).points());
		assertEquals(0.0, MATH.cooled(new Bond(8.0, 0, 0.0), 1000).points());
		// The floor follows the best the bond had, not what is left of it.
		Bond fallen = MATH.cooled(new Bond(85.0, 0, 0.0), 30);
		assertEquals(60.0, fallen.points());
		assertEquals(50.0, MATH.cooled(fallen, 1000).points());
		// One already below its floor (set by hand) is left as it is.
		Bond low = new Bond(5.0, 0, 0.0, 85.0, 0);
		assertSame(low, MATH.cooled(low, 1000));
	}

	@Test
	void aGainStartsFromWhatIsLeftAndStopsTheCooling() {
		Bond bond = new Bond(30.0, 10, 1.0);
		Bond traded = MATH.gain(bond, 20, Source.TRADE, Conditions.DECENT);
		assertEquals(26.0, traded.points());
		assertEquals(30.0, traded.peak());
		assertEquals(20, traded.last());
		assertSame(traded, MATH.cooled(traded, 25));
		// An order counts as a gain for cooling though not for the daily cap.
		Bond ordered = MATH.gain(bond, 20, Source.ORDER, Conditions.DECENT);
		assertEquals(33.0, ordered.points());
		assertEquals(33.0, ordered.peak());
		assertEquals(20, ordered.last());
		assertEquals(10, ordered.day());
		// A mistreated villager's bond is not touched, and cools on.
		assertSame(bond, MATH.gain(bond, 20, Source.TRADE, Conditions.MISTREATED));
	}

	@Test
	void coolingCanBeSwitchedOffAndAnUndatedBondDoesNotCool() {
		AffinityMath never = new AffinityMath(1.0, 1.5, 8.0, 0.5, 6.0, 100.0, 20.0, 50.0, 80.0, 5, 0.0, 6.0);
		Bond bond = new Bond(30.0, 10, 1.0);
		assertSame(bond, never.cooled(bond, 1000));
		Bond undated = new Bond(30.0, -1, 0.0);
		assertSame(undated, MATH.cooled(undated, 1000));
	}

	@Test
	void theDiscountGrowsWithTheBond() {
		assertEquals(0.0, MATH.discount(0.0));
		assertEquals(0.03, MATH.discount(50.0), 1e-12);
		assertEquals(0.06, MATH.discount(100.0), 1e-12);
		assertEquals(0.06, MATH.discount(500.0), 1e-12);
		assertEquals(30, MATH.discountTenths(50.0));
		assertEquals(24, MATH.discountTenths(40.0));
		assertEquals("-3%", AffinityMath.discountText(30));
		assertEquals("-2.4%", AffinityMath.discountText(24));
		assertEquals("-0.6%", AffinityMath.discountText(6));
	}
}
