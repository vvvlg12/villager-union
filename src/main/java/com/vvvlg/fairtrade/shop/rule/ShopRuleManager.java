package com.vvvlg.fairtrade.shop.rule;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.vvvlg.fairtrade.FairTrade;
import com.vvvlg.fairtrade.ledger.LedgerCatalog;
import com.vvvlg.fairtrade.shop.ShopRegistry;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.Holder;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * Loads shop rules from data/&lt;namespace&gt;/fairtrade/shop_rules/&lt;path&gt;.json on every datapack (re)load.
 * The file id equals the profession id: data/minecraft/fairtrade/shop_rules/librarian.json is the rule for
 * minecraft:librarian. Professions without a file use fairtrade:_default.
 */
public final class ShopRuleManager extends SimplePreparableReloadListener<Map<Identifier, ShopRule>> {
	public static final ShopRuleManager INSTANCE = new ShopRuleManager();
	public static final Identifier DEFAULT_RULE = FairTrade.id("_default");
	private static final Identifier BUILTIN_FALLBACK = FairTrade.id("builtin_fallback");
	private static final FileToIdConverter LISTER = FileToIdConverter.json(FairTrade.MOD_ID + "/shop_rules");

	private volatile Map<Identifier, ShopRule> rules = Map.of();

	private ShopRuleManager() {
	}

	@Override
	protected Map<Identifier, ShopRule> prepare(ResourceManager manager, ProfilerFiller profiler) {
		Map<Identifier, ShopRule> loaded = new HashMap<>();
		for (Map.Entry<Identifier, Resource> entry : LISTER.listMatchingResources(manager).entrySet()) {
			Identifier id = LISTER.fileToId(entry.getKey());
			try (Reader reader = entry.getValue().openAsReader()) {
				JsonElement json = JsonParser.parseReader(reader);
				ShopRule.CODEC.parse(JsonOps.INSTANCE, json)
					.resultOrPartial(error -> FairTrade.LOGGER.error("Invalid shop rule {} ({}): {}", id, entry.getKey(), error))
					.ifPresent(rule -> loaded.put(id, rule));
			} catch (Exception e) {
				FairTrade.LOGGER.error("Failed to read shop rule {} ({})", id, entry.getKey(), e);
			}
		}

		return loaded;
	}

	@Override
	protected void apply(Map<Identifier, ShopRule> loaded, ResourceManager manager, ProfilerFiller profiler) {
		this.rules = Map.copyOf(loaded);
		ShopRegistry.INSTANCE.clear();
		LedgerCatalog.invalidate();
		FairTrade.LOGGER.info("Loaded {} shop rules", loaded.size());
		if (!loaded.containsKey(DEFAULT_RULE)) {
			FairTrade.LOGGER.warn("No {} shop rule found, professions without a rule will use the built-in fallback", DEFAULT_RULE);
		}
	}

	public Resolved ruleFor(Identifier professionId) {
		ShopRule rule = this.rules.get(professionId);
		if (rule != null) {
			return new Resolved(professionId, rule);
		}

		rule = this.rules.get(DEFAULT_RULE);
		return rule != null ? new Resolved(DEFAULT_RULE, rule) : new Resolved(BUILTIN_FALLBACK, ShopRule.FALLBACK);
	}

	public int size() {
		return this.rules.size();
	}

	public static Identifier professionId(Holder<VillagerProfession> profession) {
		return profession.unwrapKey().map(ResourceKey::identifier).orElse(Identifier.withDefaultNamespace("none"));
	}

	/** A rule together with the id of the file it came from. */
	public record Resolved(Identifier id, ShopRule rule) {
	}
}
