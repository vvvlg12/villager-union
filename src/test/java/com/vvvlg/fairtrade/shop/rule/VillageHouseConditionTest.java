package com.vvvlg.fairtrade.shop.rule;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** The tier a rich village's house was built as, read from its template's name the way each game version gives it. */
class VillageHouseConditionTest {
	@Test
	void readsTheTierFromTheTemplatePath() {
		assertEquals(1, VillageHouseCondition.builtAs("village/plains/houses/plains_armorer_tier1"));
		assertEquals(2, VillageHouseCondition.builtAs("village/snowy/houses/snowy_cleric_tier2"));
	}

	@Test
	void readsTheTierFromAnOlderVersionsPieceName() {
		// 1.21.1 has no getter for the template: the piece's name is all there is.
		assertEquals(1, VillageHouseCondition.builtAs("Single[Left[fairtrade:village/plains/houses/plains_armorer_tier1]]"));
		assertEquals(2, VillageHouseCondition.builtAs("Single[Left[fairtrade:village/taiga/houses/taiga_mason_tier2]]"));
	}

	@Test
	void otherHousesHaveNone() {
		assertEquals(0, VillageHouseCondition.builtAs("village/plains/houses/plains_small_house_1"));
		assertEquals(0, VillageHouseCondition.builtAs("Single[Left[minecraft:village/plains/houses/plains_weaponsmith_1]]"));
		assertEquals(0, VillageHouseCondition.builtAs("village/plains/streets/corner_tier1"));
		assertEquals(0, VillageHouseCondition.builtAs("village/plains/houses/plains_armorer_tier10"));
	}
}
