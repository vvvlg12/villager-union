package com.vvvlg.fairtrade.shop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.ProjectFiles;
import com.vvvlg.fairtrade.shop.rule.BlockCountCondition;
import com.vvvlg.fairtrade.shop.rule.EnclosureCondition;
import com.vvvlg.fairtrade.shop.rule.FloorCondition;
import com.vvvlg.fairtrade.shop.rule.ShopCondition;
import com.vvvlg.fairtrade.shop.rule.ShopRule;
import com.vvvlg.fairtrade.shop.rule.VarietyCondition;
import com.vvvlg.fairtrade.shop.rule.WorkstationCondition;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Parses the shipped rule files with the real codec, against the real block registry. */
class DefaultRulesTest {
	private static final Path DATA = ProjectFiles.of("src/main/resources/data");

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	private static Map<Identifier, ShopRule> loadAll() throws IOException {
		Map<Identifier, ShopRule> rules = new HashMap<>();
		try (Stream<Path> namespaces = Files.list(DATA)) {
			for (Path namespace : namespaces.toList()) {
				Path dir = namespace.resolve("fairtrade/shop_rules");
				if (!Files.isDirectory(dir)) {
					continue;
				}

				try (Stream<Path> files = Files.list(dir)) {
					for (Path file : files.toList()) {
						String name = file.getFileName().toString().replace(".json", "");
						Identifier id = Identifier.fromNamespaceAndPath(namespace.getFileName().toString(), name);
						DataResult<ShopRule> result = ShopRule.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)));
						assertTrue(result.isSuccess(), () -> id + ": " + result.error().orElseThrow().message());
						rules.put(id, result.getOrThrow());
					}
				}
			}
		}

		return rules;
	}

	@Test
	void everyVanillaProfessionHasARule() throws IOException {
		Map<Identifier, ShopRule> rules = loadAll();
		assertTrue(rules.containsKey(Identifier.fromNamespaceAndPath("fairtrade", "_default")));
		BuiltInRegistries.VILLAGER_PROFESSION.listElements()
			.filter(p -> !p.is(VillagerProfession.NONE) && !p.is(VillagerProfession.NITWIT))
			.forEach(p -> assertTrue(rules.containsKey(p.key().identifier()), "no shop rule for " + p.key().identifier()));
	}

	@Test
	void rulesAreSaneAndReachable() throws IOException {
		for (Map.Entry<Identifier, ShopRule> entry : loadAll().entrySet()) {
			ShopRule rule = entry.getValue();
			String id = entry.getKey().toString();
			assertTrue(rule.required().contains(WorkstationCondition.INSTANCE), id + " must require the workstation");
			assertTrue(rule.thresholds().tier2() <= rule.thresholds().tier3(), id + " thresholds out of order");
			assertTrue(rule.maxPoints() >= rule.thresholds().tier3(), id + " tier 3 unreachable: " + rule.maxPoints() + " points");
			assertTrue(rule.maxTier2Points() >= rule.thresholds().tier2(), id + " tier 2 unreachable: " + rule.maxTier2Points() + " points count for it");
			assertTrue(rule.scanRadius() <= BlockCountCondition.MAX_RADIUS, id + " scans too far");
		}
	}

	/**
	 * Stall, shop, store: every vanilla profession's store needs its signature items (a condition that is a must for
	 * tier 3) and a proper building (walls, floor...), and a store with all its musts can still miss a few points.
	 */
	@Test
	void everyStoreNeedsItsSignatureAndABuilding() throws IOException {
		for (Map.Entry<Identifier, ShopRule> entry : loadAll().entrySet()) {
			ShopRule rule = entry.getValue();
			String id = entry.getKey().toString();
			List<String> types = rule.scored().stream().map(scored -> scored.condition().type()).toList();
			for (String building : List.of(FloorCondition.TYPE, VarietyCondition.TYPE, EnclosureCondition.TYPE)) {
				assertTrue(types.contains(building), id + " has no " + building + " condition");
			}

			assertTrue(rule.maxPoints() - rule.thresholds().tier3() >= 2, id + " leaves no slack for a store: " + rule.maxPoints() + " points, needs " + rule.thresholds().tier3());
			boolean signature = rule.scored().stream().anyMatch(scored -> scored.requiredFor() == 3);
			assertEquals(!entry.getKey().getPath().equals("_default"), signature, id + ": only modded professions (the _default rule) have no signature items");
		}
	}

	@Test
	void everyBlockIdExists() throws IOException {
		for (Map.Entry<Identifier, ShopRule> entry : loadAll().entrySet()) {
			List<ShopCondition> conditions = Stream.concat(
				entry.getValue().required().stream(),
				entry.getValue().scored().stream().map(ShopRule.ScoredCondition::condition)
			).toList();
			for (ShopCondition condition : conditions) {
				if (condition instanceof BlockCountCondition count) {
					for (String block : count.blocks().entries()) {
						if (!block.startsWith("#")) {
							assertTrue(BuiltInRegistries.BLOCK.containsKey(Identifier.parse(block)), entry.getKey() + " mentions unknown block " + block);
						}
					}
				}
			}
		}
	}

	@Test
	void conditionsRoundTrip() throws IOException {
		for (Map.Entry<Identifier, ShopRule> entry : loadAll().entrySet()) {
			ShopRule rule = entry.getValue();
			var json = ShopRule.CODEC.encodeStart(JsonOps.INSTANCE, rule).getOrThrow();
			ShopRule again = ShopRule.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
			assertEquals(rule.required().size(), again.required().size());
			assertEquals(rule.scored().size(), again.scored().size());
			assertEquals(rule.maxPoints(), again.maxPoints());
			assertFalse(again.scored().isEmpty() && !rule.scored().isEmpty());
		}
	}
}
