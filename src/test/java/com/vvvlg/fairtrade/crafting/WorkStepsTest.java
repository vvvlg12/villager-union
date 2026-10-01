package com.vvvlg.fairtrade.crafting;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A villager's round follows what it makes: a diamond isn't heated in the lava, gold isn't quenched, a chicken is cooked as a chicken. */
class WorkStepsTest {
	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void ironIsForgedAndQuenched() {
		List<WorkSteps.Step> steps = WorkSteps.of("weaponsmith", Items.IRON_SWORD);
		assertEquals(Items.IRON_INGOT, steps.getFirst().holds());
		assertTrue(uses(steps, WorkSteps.LAVA));
		assertTrue(uses(steps, WorkSteps.WATER));
		assertEquals(1, steps.stream().filter(WorkSteps.Step::makesResult).count());
	}

	@Test
	void aDiamondIsCutNotForged() {
		for (String profession : List.of("weaponsmith", "armorer", "toolsmith")) {
			Item diamondGear = profession.equals("armorer") ? Items.DIAMOND_CHESTPLATE : Items.DIAMOND_AXE;
			List<WorkSteps.Step> steps = WorkSteps.of(profession, diamondGear);
			assertEquals(Items.DIAMOND, steps.getFirst().holds(), profession);
			assertFalse(uses(steps, WorkSteps.LAVA), profession + " heats a diamond");
			assertFalse(uses(steps, WorkSteps.WATER), profession + " quenches a diamond");
			assertTrue(uses(steps, WorkSteps.GRINDSTONE), profession);
		}
	}

	@Test
	void goldIsNotQuenched() {
		List<WorkSteps.Step> steps = WorkSteps.of("armorer", Items.BELL);
		assertEquals(Items.GOLD_INGOT, steps.getFirst().holds());
		assertTrue(uses(steps, WorkSteps.LAVA));
		assertFalse(uses(steps, WorkSteps.WATER));
	}

	@Test
	void otherMaterialsOfTheSmiths() {
		List<WorkSteps.Step> stone = WorkSteps.of("toolsmith", Items.STONE_AXE);
		assertEquals(Items.COBBLESTONE, stone.getFirst().holds());
		assertFalse(uses(stone, WorkSteps.LAVA));
		assertEquals(Items.IRON_NUGGET, WorkSteps.of("armorer", Items.CHAINMAIL_HELMET).getFirst().holds());
		assertEquals(Items.OAK_PLANKS, WorkSteps.of("armorer", Items.SHIELD).getFirst().holds());
	}

	@Test
	void otherTradesStartFromWhatTheyMake() {
		assertEquals(Items.CHICKEN, WorkSteps.of("butcher", Items.COOKED_CHICKEN).getFirst().holds());
		assertEquals(Items.RABBIT, WorkSteps.of("butcher", Items.RABBIT_STEW).getFirst().holds());
		assertEquals(Items.PUMPKIN, WorkSteps.of("farmer", Items.PUMPKIN_PIE).getFirst().holds());
		assertFalse(uses(WorkSteps.of("farmer", Items.APPLE), WorkSteps.OVEN), "an apple is baked");
		assertEquals(Items.ANDESITE, WorkSteps.of("mason", Items.POLISHED_ANDESITE).getFirst().holds());
		assertEquals(Items.CLAY_BALL, WorkSteps.of("mason", Items.BRICK).getFirst().holds());
		assertEquals(Items.IRON_NUGGET, WorkSteps.of("librarian", Items.LANTERN).getFirst().holds());
		assertEquals(Items.BOOK, WorkSteps.of("librarian", Items.ENCHANTED_BOOK).getFirst().holds());
		assertFalse(uses(WorkSteps.of("cleric", Items.REDSTONE), WorkSteps.WATER), "redstone is brewed from water bottles");
		assertEquals(Items.GLASS_BOTTLE, WorkSteps.of("cleric", Items.EXPERIENCE_BOTTLE).getFirst().holds());
		assertEquals(Items.BUCKET, WorkSteps.of("fisherman", Items.COD_BUCKET).getFirst().holds());
		assertEquals(Items.SALMON, WorkSteps.of("fisherman", Items.COOKED_SALMON).get(1).holds());
		assertEquals(Items.GRAVEL, WorkSteps.of("fletcher", Items.FLINT).getFirst().holds());
		assertEquals(Items.IRON_INGOT, WorkSteps.of("shepherd", Items.SHEARS).getFirst().holds());
	}

	@Test
	void everyRoundMakesItsThing() {
		List<Item> goods = List.of(Items.IRON_SWORD, Items.DIAMOND_SWORD, Items.BELL, Items.STONE_PICKAXE, Items.SHIELD, Items.CHAINMAIL_BOOTS,
			Items.ENCHANTED_BOOK, Items.LANTERN, Items.MAP, Items.BANNER.pick(DyeColor.WHITE), Items.REDSTONE, Items.COOKED_COD, Items.COD_BUCKET, Items.COOKED_PORKCHOP,
			Items.BREAD, Items.APPLE, Items.ARROW, Items.FLINT, Items.LEATHER_CHESTPLATE, Items.BRICK, Items.WOOL.white(), Items.PAINTING);
		for (String profession : List.of("weaponsmith", "armorer", "toolsmith", "librarian", "cartographer", "cleric", "fisherman", "butcher", "farmer",
			"fletcher", "leatherworker", "mason", "shepherd", "modded")) {
			for (Item item : goods) {
				List<WorkSteps.Step> steps = WorkSteps.of(profession, item);
				assertFalse(steps.isEmpty(), profession + " has no round for " + item);
				assertEquals(1, steps.stream().filter(WorkSteps.Step::makesResult).count(), profession + " making " + item);
				assertTrue(steps.stream().mapToInt(WorkSteps.Step::share).sum() > 0, profession + " making " + item);
			}
		}
	}

	private static boolean uses(List<WorkSteps.Step> steps, Predicate<BlockState> station) {
		return steps.stream().anyMatch(step -> step.station() == station);
	}
}
