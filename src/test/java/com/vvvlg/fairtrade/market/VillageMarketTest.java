package com.vvvlg.fairtrade.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.config.FairTradeConfig;

import java.util.List;
import java.util.Map;

import net.minecraft.resources.Identifier;

import org.junit.jupiter.api.Test;

class VillageMarketTest {
	private static final Identifier STICK = Identifier.withDefaultNamespace("stick");
	private static final Identifier WHEAT = Identifier.withDefaultNamespace("wheat");
	private static final Identifier PAPER = Identifier.withDefaultNamespace("paper");
	private static final FairTradeConfig.Market CONFIG = new FairTradeConfig.Market();

	@Test
	void aNewWarehouseStartsAtTheUsualPrice() {
		// Six villagers use two trades' worth a day: 64 sticks; two days of it to start with.
		VillageMarket market = Markets.newDay(null, 10L, new Markets.Census(6, Map.of(STICK, 32)), 1L, CONFIG);
		assertEquals(10L, market.day());
		assertEquals(6, market.villagers());
		assertEquals(new VillageMarket.Good(128, 32), market.goods().get(STICK));
		assertEquals(List.of(STICK), market.needs());
	}

	@Test
	void theVillageUsesItsGoods() {
		VillageMarket yesterday = new VillageMarket(10L, 6, Map.of(STICK, new VillageMarket.Good(200, 32)), List.of(), 7L);
		VillageMarket today = Markets.newDay(yesterday, 11L, new Markets.Census(6, Map.of(STICK, 32)), 1L, CONFIG);
		assertEquals(136, today.goods().get(STICK).stock());
		assertEquals(7L, today.emeraldsPaid());
		// Four days away: it runs out.
		assertEquals(0, Markets.newDay(yesterday, 14L, new Markets.Census(6, Map.of(STICK, 32)), 1L, CONFIG).goods().get(STICK).stock());
		// The clock set back uses nothing up.
		assertEquals(200, Markets.newDay(yesterday, 9L, new Markets.Census(6, Map.of(STICK, 32)), 1L, CONFIG).goods().get(STICK).stock());
	}

	@Test
	void goodsNobodyBuysGoOnceUsedUp() {
		VillageMarket yesterday = new VillageMarket(10L, 3, Map.of(
			STICK, new VillageMarket.Good(20, 32),
			WHEAT, new VillageMarket.Good(100, 20)
		), List.of(), 0L);
		VillageMarket today = Markets.newDay(yesterday, 11L, new Markets.Census(3, Map.of(PAPER, 24)), 1L, CONFIG);
		assertFalse(today.goods().containsKey(STICK));
		assertEquals(80, today.goods().get(WHEAT).stock());
		assertEquals(48, today.goods().get(PAPER).stock());
		// Only what somebody buys today can be needed.
		assertEquals(List.of(PAPER), today.needs());
	}

	@Test
	void theNeedsAreWhatRunsOutFirst() {
		VillageMarket yesterday = new VillageMarket(10L, 3, Map.of(
			STICK, new VillageMarket.Good(32 * 4, 32),
			WHEAT, new VillageMarket.Good(20, 20),
			PAPER, new VillageMarket.Good(24 * 3, 24)
		), List.of(), 0L);
		Markets.Census census = new Markets.Census(3, Map.of(STICK, 32, WHEAT, 20, PAPER, 24));
		VillageMarket today = Markets.newDay(yesterday, 11L, census, 5L, CONFIG);
		assertEquals(List.of(WHEAT, PAPER), today.needs());
		assertTrue(today.needs(WHEAT));
	}

	@Test
	void savedAndLoaded() {
		VillageMarket market = new VillageMarket(42L, 9, Map.of(STICK, new VillageMarket.Good(77, 32)), List.of(STICK), 12L);
		var json = VillageMarket.CODEC.encodeStart(JsonOps.INSTANCE, market).getOrThrow();
		assertEquals(market, VillageMarket.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
		assertEquals(1, json.getAsJsonObject().get("format").getAsInt());
	}
}
